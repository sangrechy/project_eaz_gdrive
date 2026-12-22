package com.eaz.gatedrive.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class DriveUnauthorizedException(message: String) : IOException(message)

data class DriveFileEntry(
    val id: String,
    val name: String
)

data class DriveUploadResult(
    val fileId: String,
    val fileName: String,
    val folderPath: String,
    val webViewLink: String?
)

class GoogleDriveClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
) {

    suspend fun ensureFolderHierarchy(
        accessToken: String,
        folderSegments: List<String>,
        onProgress: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        var parentId = "root"
        val currentPath = mutableListOf<String>()

        for (segment in folderSegments) {
            currentPath.add(segment)
            onProgress("Checking folder ${currentPath.joinToString("/")}...")
            val existingId = findFolderId(accessToken, parentId, segment)
            parentId = if (existingId != null) {
                existingId
            } else {
                onProgress("Creating folder ${currentPath.joinToString("/")}...")
                createFolder(accessToken, parentId, segment)
            }
        }
        parentId
    }

    suspend fun listFilesInFolder(
        accessToken: String,
        folderId: String
    ): List<DriveFileEntry> = withContext(Dispatchers.IO) {
        val query = "'${escapeQuery(folderId)}' in parents and trashed = false"
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "1000")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val body = executeForJson(request)
        val files = body.optJSONArray("files") ?: JSONArray()
        buildList(files.length()) {
            for (i in 0 until files.length()) {
                val item = files.getJSONObject(i)
                add(
                    DriveFileEntry(
                        id = item.getString("id"),
                        name = item.getString("name")
                    )
                )
            }
        }
    }

    suspend fun uploadFile(
        accessToken: String,
        folderId: String,
        folderPath: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        overwriteFileId: String? = null
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        val metadata = JSONObject().apply {
            put("name", fileName)
            if (overwriteFileId == null) {
                put("parents", JSONArray().put(folderId))
            }
        }

        val multipartBody = MultipartBody.Builder()
            .setType(MULTIPART_RELATED)
            .addPart(metadata.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addPart(bytes.toRequestBody(mimeType.toMediaType()))
            .build()

        val uploadUrl = if (overwriteFileId != null) {
            "$DRIVE_UPLOAD_URL/$overwriteFileId?uploadType=multipart&fields=id,name,webViewLink"
        } else {
            "$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id,name,webViewLink"
        }

        val requestBuilder = Request.Builder()
            .url(uploadUrl)
            .header("Authorization", "Bearer $accessToken")

        val request = if (overwriteFileId != null) {
            requestBuilder.patch(multipartBody).build()
        } else {
            requestBuilder.post(multipartBody).build()
        }

        val responseJson = executeForJson(request)
        DriveUploadResult(
            fileId = responseJson.getString("id"),
            fileName = responseJson.optString("name", fileName),
            folderPath = folderPath,
            webViewLink = responseJson.optString("webViewLink").takeIf { it.isNotBlank() }
        )
    }

    private fun findFolderId(accessToken: String, parentId: String, folderName: String): String? {
        val query = "mimeType = '$FOLDER_MIME_TYPE' and name = '${escapeQuery(folderName)}' " +
            "and '${escapeQuery(parentId)}' in parents and trashed = false"
        val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "1")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val json = executeForJson(request)
        val files = json.optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    private fun createFolder(accessToken: String, parentId: String, folderName: String): String {
        val metadata = JSONObject().apply {
            put("name", folderName)
            put("mimeType", FOLDER_MIME_TYPE)
            put("parents", JSONArray().put(parentId))
        }

        val request = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val json = executeForJson(request)
        return json.getString("id")
    }

    private fun executeForJson(request: Request): JSONObject {
        httpClient.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (response.code == 401) {
                throw DriveUnauthorizedException("Google Drive session expired. Please reconnect.")
            }
            if (!response.isSuccessful) {
                val apiError = try {
                    JSONObject(responseText)
                        .optJSONObject("error")
                        ?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                } catch (_: Exception) {
                    null
                }
                throw IOException(apiError ?: "Google Drive API error (HTTP ${response.code}).")
            }
            return if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
        }
    }

    private fun escapeQuery(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    companion object {
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val MULTIPART_RELATED = "multipart/related".toMediaType()
    }
}
