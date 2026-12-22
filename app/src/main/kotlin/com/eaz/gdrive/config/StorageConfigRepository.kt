package com.eaz.gdrive.config

import android.content.Context
import android.net.Uri
import com.eaz.gdrive.R
import java.io.File
import java.io.IOException

class StorageConfigRepository(private val context: Context) {

    private val configFile: File get() = File(context.filesDir, FILE_NAME)

    fun defaultXml(): String =
        context.resources.openRawResource(R.raw.storage_config).bufferedReader().use { it.readText() }

    /**
     * Never throws. A missing file is created from the default; an unreadable one is kept as
     * `storage_config.invalid.xml` so the user's edits are not silently lost.
     */
    fun load(): Pair<String, StorageConfig> {
        val file = configFile
        if (file.exists()) {
            val xml = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
            val parsed = xml?.let { runCatching { StorageConfigXmlCodec.parse(it) }.getOrNull() }
            if (xml != null && parsed != null) return xml to parsed
            runCatching { file.copyTo(File(context.filesDir, INVALID_FILE_NAME), overwrite = true) }
        }
        return resetToDefault()
    }

    fun save(xml: String): StorageConfig {
        val parsed = StorageConfigXmlCodec.parse(xml)
        writeAtomically(xml)
        return parsed
    }

    fun resetToDefault(): Pair<String, StorageConfig> {
        val xml = defaultXml()
        writeAtomically(xml)
        return xml to StorageConfigXmlCodec.parse(xml)
    }

    fun importFrom(uri: Uri): Pair<String, StorageConfig> {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected file.")
        val buffer = ByteArray(MAX_IMPORT_BYTES + 1)
        var length = 0
        input.use {
            while (length < buffer.size) {
                val read = it.read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
        }
        if (length > MAX_IMPORT_BYTES) throw IOException("That file is too large to be a configuration.")
        val xml = String(buffer, 0, length, Charsets.UTF_8)
        return xml to save(xml)
    }

    fun exportTo(uri: Uri, xml: String) {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not write to the selected location.")
        output.bufferedWriter(Charsets.UTF_8).use { it.write(xml) }
    }

    private fun writeAtomically(xml: String) {
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")
        tmp.writeText(xml, Charsets.UTF_8)
        if (!tmp.renameTo(configFile)) {
            configFile.writeText(xml, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private companion object {
        const val FILE_NAME = "storage_config.xml"
        const val INVALID_FILE_NAME = "storage_config.invalid.xml"
        const val MAX_IMPORT_BYTES = 256 * 1024
    }
}
