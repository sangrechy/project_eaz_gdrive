package com.eaz.gdrive.drive

import com.eaz.gdrive.config.AccessConfig
import com.eaz.gdrive.config.AccessTarget
import com.eaz.gdrive.config.AccessVisibility
import com.eaz.gdrive.config.ConflictStrategy
import com.eaz.gdrive.config.StorageConfig
import com.eaz.gdrive.config.StoragePathResolver
import com.eaz.gdrive.data.UploadRecord
import com.eaz.gdrive.media.PreparedUpload
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns a prepared file into a Drive upload: resolves the target path from the XML config,
 * finds or creates the folders (cached between uploads), picks a free file name,
 * and applies any configured Drive access permissions.
 */
class UploadService(private val client: GoogleDriveClient) {

    private val folderIds = ConcurrentHashMap<String, String>()
    private val sharedFolders = ConcurrentHashMap.newKeySet<String>()

    fun clearCache() {
        folderIds.clear()
        sharedFolders.clear()
    }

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
        folderIds.clear()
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
        val (folderId, freshlyCreated) = ensureFolders(token, planned.folderSegments)

        // A folder we just created is empty, so there is nothing to compare names against.
        val existing = if (freshlyCreated) emptyList() else client.listFiles(token, folderId)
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
            folderId = folderId,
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
            folderId = folderId,
            userEmail = userEmail,
            onStatus = onStatus
        )

        return UploadRecord(
            id = result.fileId,
            name = result.fileName,
            folderPath = target.folderPath,
            mediaType = item.mediaType,
            link = result.webViewLink,
            uploadedAtMillis = System.currentTimeMillis(),
            isShared = shared
        )
    }

    private suspend fun applyAccess(
        token: String,
        access: AccessConfig,
        fileId: String,
        folderId: String,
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
        if (access.target == AccessTarget.FOLDER || access.target == AccessTarget.BOTH) {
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
        if (access.target == AccessTarget.FILE || access.target == AccessTarget.BOTH) {
            client.setPermission(token, fileId, access.visibility.xmlValue, access.role.xmlValue, domain)
        }
        return true
    }

    private suspend fun ensureFolders(token: String, segments: List<String>): Pair<String, Boolean> {
        var parentId = "root"
        var created = false
        val path = StringBuilder()
        for (segment in segments) {
            if (path.isNotEmpty()) path.append('/')
            path.append(segment)
            val key = path.toString()

            val cached = folderIds[key]
            parentId = when {
                cached != null -> cached
                else -> {
                    // Once a parent was created, its children cannot exist yet.
                    val found = if (created) null else client.findFolder(token, parentId, segment)
                    found ?: client.createFolder(token, parentId, segment).also { created = true }
                }
            }
            folderIds[key] = parentId
        }
        return parentId to created
    }
}
