package com.eaz.gdrive.drive

import com.eaz.gdrive.config.AccessConfig
import com.eaz.gdrive.config.AccessTarget
import com.eaz.gdrive.config.AccessVisibility
import com.eaz.gdrive.config.ConflictStrategy
import com.eaz.gdrive.config.LinkTarget
import com.eaz.gdrive.config.MediaType
import com.eaz.gdrive.config.StorageConfig
import com.eaz.gdrive.config.StoragePathResolver
import com.eaz.gdrive.data.UploadRecord
import com.eaz.gdrive.media.PreparedUpload
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns a prepared file into a Drive upload: resolves the target path from the XML config,
 * finds or creates the folders (cached between uploads), picks a free file name,
 * applies configured Drive permissions, and returns the requested link (file, folder, or root).
 */
class UploadService(private val client: GoogleDriveClient) {

    private val folderRefs = ConcurrentHashMap<String, DriveFolderRef>()
    private val sharedFolders = ConcurrentHashMap.newKeySet<String>()

    fun clearCache() {
        folderRefs.clear()
        sharedFolders.clear()
    }

    suspend fun findRootFolder(token: String, config: StorageConfig): Pair<String, DriveFolderRef?> {
        val rootName = StoragePathResolver.resolve(
            config = config,
            mediaType = MediaType.PHOTO,
            timestamp = LocalDateTime.now()
        ).folderSegments.first()
        val ref = folderRefs[rootName] ?: client.findFolder(token, "root", rootName)?.also {
            folderRefs[rootName] = it
        }
        return rootName to ref
    }

    suspend fun listFolderContents(token: String, folderId: String): List<DriveBrowseEntry> =
        client.listFolderContents(token, folderId)

    suspend fun upload(
        token: String,
        item: PreparedUpload,
        config: StorageConfig,
        manualName: String? = null,
        userEmail: String? = null,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): UploadRecord = try {
        attempt(token, item, config, manualName, userEmail, onStatus, onProgress)
    } catch (e: DriveNotFoundException) {
        // A cached folder was deleted in Drive. Forget the cache and try once more.
        folderRefs.clear()
        sharedFolders.clear()
        attempt(token, item, config, manualName, userEmail, onStatus, onProgress)
    }

    private suspend fun attempt(
        token: String,
        item: PreparedUpload,
        config: StorageConfig,
        manualName: String?,
        userEmail: String?,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): UploadRecord {
        val planned = StoragePathResolver.resolve(
            config = config,
            mediaType = item.mediaType,
            timestamp = item.capturedAt,
            manualName = manualName
        )

        onStatus("Preparing folder")
        val resolved = ensureFolders(token, planned.folderSegments)

        // A folder we just created is empty, so there is nothing to compare names against.
        val existing = if (resolved.freshlyCreated) emptyList() else client.listFiles(token, resolved.target.id)
        val target = StoragePathResolver.resolve(
            config = config,
            mediaType = item.mediaType,
            timestamp = item.capturedAt,
            existingFileNames = existing.mapTo(HashSet()) { it.name },
            manualName = manualName
        )
        val overwriteId = if (config.conflictStrategy == ConflictStrategy.OVERWRITE) {
            existing.firstOrNull { it.name.equals(target.fileName, ignoreCase = true) }?.id
        } else null

        onStatus("Uploading ${target.fileName}")
        val result = client.uploadFile(
            token = token,
            folderId = resolved.target.id,
            fileName = target.fileName,
            mimeType = item.mediaType.mimeType,
            file = item.file,
            overwriteFileId = overwriteId,
            onProgress = onProgress
        )

        val shared = applyAccess(
            token = token,
            access = config.access,
            fileId = result.fileId,
            folderId = resolved.target.id,
            rootFolderId = resolved.root.id,
            userEmail = userEmail,
            onStatus = onStatus
        )

        val returnedLink = when (config.linkTarget) {
            LinkTarget.FILE -> result.webViewLink
            LinkTarget.FOLDER -> resolved.target.webViewLink
            LinkTarget.ROOT -> resolved.root.webViewLink
        }

        return UploadRecord(
            id = result.fileId,
            name = result.fileName,
            folderPath = target.folderPath,
            mediaType = item.mediaType,
            link = returnedLink,
            uploadedAtMillis = System.currentTimeMillis(),
            isShared = shared,
            linkTarget = config.linkTarget
        )
    }

    private suspend fun applyAccess(
        token: String,
        access: AccessConfig,
        fileId: String,
        folderId: String,
        rootFolderId: String,
        userEmail: String?,
        onStatus: (String) -> Unit
    ): Boolean {
        if (access.visibility == AccessVisibility.PRIVATE) return false

        val domain = if (access.visibility == AccessVisibility.DOMAIN) {
            access.domain ?: userEmail?.substringAfter('@', "")?.takeIf { it.isNotBlank() }
                ?: throw DriveApiException(
                    "Domain sharing requires a domain attribute in <access> (e.g. domain=\"example.edu\")."
                )
        } else null

        onStatus("Setting sharing permissions")
        if (access.target == AccessTarget.ROOT) {
            shareFolderOnce(token, rootFolderId, access, domain)
        }
        if (access.target == AccessTarget.FOLDER || access.target == AccessTarget.BOTH) {
            shareFolderOnce(token, folderId, access, domain)
        }
        if (access.target == AccessTarget.FILE || access.target == AccessTarget.BOTH) {
            client.setPermission(token, fileId, access.visibility.xmlValue, access.role.xmlValue, domain)
        }
        return true
    }

    private suspend fun shareFolderOnce(
        token: String,
        folderId: String,
        access: AccessConfig,
        domain: String?
    ) {
        val cacheKey = "$folderId|${access.visibility.xmlValue}|${access.role.xmlValue}|$domain"
        if (sharedFolders.add(cacheKey)) {
            try {
                client.setPermission(token, folderId, access.visibility.xmlValue, access.role.xmlValue, domain)
            } catch (e: Exception) {
                sharedFolders.remove(cacheKey)
                throw e
            }
        }
    }

    private data class ResolvedFolders(
        val root: DriveFolderRef,
        val target: DriveFolderRef,
        val freshlyCreated: Boolean
    )

    private suspend fun ensureFolders(token: String, segments: List<String>): ResolvedFolders {
        var parentId = "root"
        var rootRef: DriveFolderRef? = null
        var currentRef: DriveFolderRef? = null
        var created = false
        val path = StringBuilder()

        for (segment in segments) {
            if (path.isNotEmpty()) path.append('/')
            path.append(segment)
            val key = path.toString()

            val cached = folderRefs[key]
            val ref = when {
                cached != null -> cached
                else -> {
                    // Once a parent was created, its children cannot exist yet.
                    val found = if (created) null else client.findFolder(token, parentId, segment)
                    found ?: client.createFolder(token, parentId, segment).also { created = true }
                }
            }
            folderRefs[key] = ref
            if (rootRef == null) rootRef = ref
            currentRef = ref
            parentId = ref.id
        }
        return ResolvedFolders(
            root = requireNotNull(rootRef),
            target = requireNotNull(currentRef),
            freshlyCreated = created
        )
    }
}
