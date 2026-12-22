package com.eaz.gatedrive.config

import android.content.Context
import android.net.Uri
import com.eaz.gatedrive.R
import java.io.File

class StorageConfigRepository(private val context: Context) {

    private val configFile: File
        get() = File(context.filesDir, CONFIG_FILE_NAME)

    fun loadDefaultXml(): String =
        context.resources.openRawResource(R.raw.storage_config).bufferedReader().use { it.readText() }

    fun loadXml(): String {
        val file = configFile
        if (!file.exists()) {
            val defaultXml = loadDefaultXml()
            file.writeText(defaultXml, Charsets.UTF_8)
            return defaultXml
        }
        return file.readText(Charsets.UTF_8)
    }

    fun loadConfig(): StorageConfig {
        return try {
            StorageConfigXmlCodec.parse(loadXml())
        } catch (_: Exception) {
            val defaultXml = loadDefaultXml()
            configFile.writeText(defaultXml, Charsets.UTF_8)
            StorageConfigXmlCodec.parse(defaultXml)
        }
    }

    fun saveXml(xml: String): StorageConfig {
        val parsed = StorageConfigXmlCodec.parse(xml)
        configFile.writeText(xml, Charsets.UTF_8)
        return parsed
    }

    fun saveConfig(config: StorageConfig): String {
        val xml = StorageConfigXmlCodec.serialize(config)
        configFile.writeText(xml, Charsets.UTF_8)
        return xml
    }

    fun resetToDefault(): Pair<String, StorageConfig> {
        val defaultXml = loadDefaultXml()
        configFile.writeText(defaultXml, Charsets.UTF_8)
        return defaultXml to StorageConfigXmlCodec.parse(defaultXml)
    }

    fun importFromUri(uri: Uri): Pair<String, StorageConfig> {
        val xml = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Could not read selected XML file.")
        val config = saveXml(xml)
        return xml to config
    }

    fun exportToUri(uri: Uri, xml: String) {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(xml) }
            ?: throw IllegalStateException("Could not write to selected destination.")
    }

    companion object {
        const val CONFIG_FILE_NAME = "storage_config.xml"
    }
}
