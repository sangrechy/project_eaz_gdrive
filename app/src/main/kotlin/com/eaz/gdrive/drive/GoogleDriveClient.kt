package com.eaz.gdrive.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.Buffer
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

open class DriveApiException(message: String) : IOException(message)
class DriveUnauthorizedException : DriveApiException("Your Google session expired. Please sign in again.")
class DriveNotFoundException : DriveApiException("A Drive folder or file could not be found.")

data class DriveFileEntry(val id: String, val name: String)

data class DriveUploadResult(val fileId: String, val fileName: String, val webViewLink: String?)

class GoogleDriveClient(
    private val http: OkHttpClient = defaultHttpClient
) {

    suspend fun findFolder(token: String, parentId: String, name: String): String? =
        withContext(Dispatchers.IO) {
            val query = "mimeType = '$FOLDER_MIME' and name = '${escape(name)}' " +
                "and '${escape(parentId)}' in parents and trashed = false"
            val url = FILES_URL.toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "files(id)")
                .addQueryParameter("orderBy", "createdTime")
                .addQueryParameter("pageSize", "1")
                .build()
            val json = JSONObject(execute(authorized(token).url(url).get().build()))
            json.optJSONArray("files")?.takeIf { it.length() > 0 }?.getJSONObject(0)?.getString("id")
        }

    suspend fun createFolder(token: String, parentId: String, name: String): String =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("name", name)
                .put("mimeType", FOLDER_MIME)
                .put("parents", JSONArray().put(parentId))
            val request = authorized(token)
                .url("$FILES_URL?fields=id")
                .post(body.toString().toRequestBody(JSON))
                .build()
            JSONObject(execute(request)).getString("id")
        }

    suspend fun listFiles(token: String, folderId: String): List<DriveFileEntry> =
        withContext(Dispatchers.IO) {
            val result = ArrayList<DriveFileEntry>()
            var pageToken: String? = null
            do {
                val url = FILES_URL.toHttpUrl().newBuilder()
                    .addQueryParameter("q", "'${escape(folderId)}' in parents and trashed = false")
                    .addQueryParameter("fields", "nextPageToken,files(id,name)")
                    .addQueryParameter("pageSize", "1000")
                    .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                    .build()
                val json = JSONObject(execute(authorized(token).url(url).get().build()))
                val files = json.optJSONArray("files") ?: JSONArray()
                for (i in 0 until files.length()) {
                    val item = files.getJSONObject(i)
                    result += DriveFileEntry(item.getString("id"), item.getString("name"))
                }
                pageToken = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
            } while (pageToken != null)
            result
        }

    /**
     * Resumable upload streamed from disk, so large PDFs never sit in memory.
     * [onProgress] receives a fraction between 0 and 1.
     */
    suspend fun uploadFile(
        token: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        file: File,
        overwriteFileId: String?,
        onProgress: (Float) -> Unit
    ): DriveUploadResult = withContext(Dispatchers.IO) {
        val metadata = JSONObject().put("name", fileName)
        if (overwriteFileId == null) metadata.put("parents", JSONArray().put(folderId))

        val fields = "id,name,webViewLink"
        val initUrl = if (overwriteFileId == null) {
            "$UPLOAD_URL?uploadType=resumable&fields=$fields"
        } else {
            "$UPLOAD_URL/$overwriteFileId?uploadType=resumable&fields=$fields"
        }
        val initBody = metadata.toString().toRequestBody(JSON)
        val initBuilder = authorized(token)
            .url(initUrl)
            .header("X-Upload-Content-Type", mimeType)
            .header("X-Upload-Content-Length", file.length().toString())
        val initRequest = if (overwriteFileId == null) initBuilder.post(initBody) else initBuilder.patch(initBody)

        val sessionUrl = http.newCall(initRequest.build()).await().use { response ->
            if (!response.isSuccessful) throw toException(response.code, response.body?.string().orEmpty())
            response.header("Location") ?: throw DriveApiException("Google Drive did not start the upload.")
        }

        val upload = authorized(token)
            .url(sessionUrl)
            .put(ProgressFileBody(file, mimeType.toMediaType(), onProgress))
            .build()
        val json = JSONObject(execute(upload))
        DriveUploadResult(
            fileId = json.getString("id"),
            fileName = json.optString("name", fileName),
            webViewLink = json.optString("webViewLink").takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Grants Drive access (`anyone` or `domain`) on a file or folder.
     */
    suspend fun setPermission(
        token: String,
        fileId: String,
        type: String,
        role: String,
        domain: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("type", type)
            .put("role", role)
        if (!domain.isNullOrBlank()) {
            body.put("domain", domain)
        }
        val request = authorized(token)
            .url("$FILES_URL/$fileId/permissions?fields=id")
            .post(body.toString().toRequestBody(JSON))
            .build()
        execute(request)
    }

    private fun authorized(token: String): Request.Builder =
        Request.Builder().header("Authorization", "Bearer $token")

    private suspend fun execute(request: Request): String =
        http.newCall(request).await().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw toException(response.code, text)
            text
        }

    private fun toException(code: Int, body: String): DriveApiException {
        val apiMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return when (code) {
            401 -> DriveUnauthorizedException()
            404 -> DriveNotFoundException()
            429, 500, 502, 503, 504 -> DriveApiException("Google Drive is busy right now. Try again in a moment.")
            else -> DriveApiException(apiMessage ?: "Google Drive returned an error (HTTP $code).")
        }
    }

    private fun escape(value: String): String = value.replace("\\", "\\\\").replace("'", "\\'")

    private class ProgressFileBody(
        private val file: File,
        private val type: okhttp3.MediaType,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType() = type
        override fun contentLength() = file.length()

        override fun writeTo(sink: BufferedSink) {
            val total = file.length().coerceAtLeast(1L)
            var written = 0L
            var lastPercent = -1
            file.source().use { source ->
                val buffer = Buffer()
                while (true) {
                    val read = source.read(buffer, CHUNK)
                    if (read == -1L) break
                    sink.write(buffer, read)
                    written += read
                    val percent = (written * 100 / total).toInt()
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent / 100f)
                    }
                }
            }
        }

        private companion object {
            const val CHUNK = 64L * 1024
        }
    }

    private companion object {
        const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        val JSON = "application/json; charset=utf-8".toMediaType()

        val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}

/** Suspends until the response arrives and cancels the network call if the coroutine is cancelled. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, _, _ -> response.close() }
        }
    })
}
