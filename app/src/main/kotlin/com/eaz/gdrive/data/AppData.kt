package com.eaz.gdrive.data

import android.content.Context
import androidx.core.content.edit
import com.eaz.gdrive.config.CameraOutputFormat
import com.eaz.gdrive.config.LinkTarget
import com.eaz.gdrive.config.MediaType
import com.eaz.gdrive.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("eaz_gdrive_prefs", Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = prefs.getString(KEY_THEME, null)
            ?.let { saved -> ThemeMode.entries.firstOrNull { it.name == saved } }
            ?: ThemeMode.SYSTEM
        set(value) = prefs.edit { putString(KEY_THEME, value.name) }

    var cameraFormat: CameraOutputFormat
        get() = prefs.getString(KEY_CAMERA, null)
            ?.let { saved -> CameraOutputFormat.entries.firstOrNull { it.name == saved } }
            ?: CameraOutputFormat.JPG
        set(value) = prefs.edit { putString(KEY_CAMERA, value.name) }

    /** True once the user has signed in, so the session can be restored silently on launch. */
    var wasSignedIn: Boolean
        get() = prefs.getBoolean(KEY_SIGNED_IN, false)
        set(value) = prefs.edit { putBoolean(KEY_SIGNED_IN, value) }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_CAMERA = "camera_format"
        const val KEY_SIGNED_IN = "was_signed_in"
    }
}

data class UploadRecord(
    val id: String,
    val name: String,
    val folderPath: String,
    val mediaType: MediaType,
    val link: String?,
    val uploadedAtMillis: Long,
    val isShared: Boolean = false,
    val linkTarget: LinkTarget = LinkTarget.FILE
)

class RecentUploadsStore(context: Context) {
    private val prefs = context.getSharedPreferences("eaz_gdrive_recent", Context.MODE_PRIVATE)

    fun load(): List<UploadRecord> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        List(array.length()) { index ->
            val o = array.getJSONObject(index)
            UploadRecord(
                id = o.getString("id"),
                name = o.getString("name"),
                folderPath = o.getString("folder"),
                mediaType = MediaType.entries.firstOrNull { it.name == o.optString("type") }
                    ?: MediaType.PHOTO,
                link = o.optString("link").takeIf { it.isNotEmpty() },
                uploadedAtMillis = o.getLong("at"),
                isShared = o.optBoolean("shared", false),
                linkTarget = LinkTarget.entries.firstOrNull { it.name == o.optString("linkTarget") }
                    ?: LinkTarget.FILE
            )
        }
    }.getOrDefault(emptyList())

    fun save(records: List<UploadRecord>) {
        val array = JSONArray()
        records.take(MAX_ITEMS).forEach { r ->
            array.put(
                JSONObject()
                    .put("id", r.id)
                    .put("name", r.name)
                    .put("folder", r.folderPath)
                    .put("type", r.mediaType.name)
                    .put("link", r.link.orEmpty())
                    .put("at", r.uploadedAtMillis)
                    .put("shared", r.isShared)
                    .put("linkTarget", r.linkTarget.name)
            )
        }
        prefs.edit { putString(KEY, array.toString()) }
    }

    companion object {
        const val MAX_ITEMS = 30
        private const val KEY = "items"
    }
}
