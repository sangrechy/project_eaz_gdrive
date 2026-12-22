package com.eaz.gatedrive.config

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object StorageConfigXmlCodec {

    fun parse(xml: String): StorageConfig {
        val trimmedXml = xml.trim()
        require(trimmedXml.isNotEmpty()) { "XML configuration cannot be empty." }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = true
            isIgnoringComments = true
        }
        val document = try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(trimmedXml)))
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid XML syntax: ${e.message}", e)
        }

        val root = document.documentElement
            ?: throw IllegalArgumentException("Missing root <storage-config> element.")
        if (root.tagName != "storage-config") {
            throw IllegalArgumentException(
                "Root element must be <storage-config>, found <${root.tagName}>."
            )
        }

        val rootFolder = root.firstChildText("root-folder")?.trim().orEmpty()
        require(rootFolder.isNotEmpty()) { "<root-folder> is required and cannot be blank." }
        require(!rootFolder.contains("/") && !rootFolder.contains("\\")) {
            "<root-folder> must be a single folder name without slashes."
        }

        val levelsElement = root.firstChildElement("folder-levels")
        val folderLevels = buildList {
            if (levelsElement != null) {
                val nodes = levelsElement.childNodes
                for (i in 0 until nodes.length) {
                    val node = nodes.item(i)
                    if (node is Element && node.tagName == "level") {
                        val value = node.textContent.trim()
                        if (value.isNotEmpty()) {
                            add(value)
                        }
                    }
                }
            }
        }

        val namingElement = root.firstChildElement("file-naming")
            ?: throw IllegalArgumentException("Missing <file-naming> section.")

        val photoPattern = namingElement.firstChildText("photo-pattern")?.trim().orEmpty()
        val pdfPattern = namingElement.firstChildText("pdf-pattern")?.trim().orEmpty()
        require(photoPattern.isNotEmpty()) { "<photo-pattern> cannot be blank." }
        require(pdfPattern.isNotEmpty()) { "<pdf-pattern> cannot be blank." }

        val sequenceDigitsText = namingElement.firstChildText("sequence-digits")?.trim() ?: "3"
        val sequenceDigits = sequenceDigitsText.toIntOrNull()
            ?: throw IllegalArgumentException("<sequence-digits> must be an integer (1-6).")
        require(sequenceDigits in 1..6) { "<sequence-digits> must be between 1 and 6." }

        val conflictText = root.firstChildText("conflict-strategy") ?: "increment"
        val conflictStrategy = ConflictStrategy.fromXml(conflictText)

        val cameraFormatText = root.firstChildText("camera-output-format") ?: "jpg"
        val cameraOutputFormat = CameraOutputFormat.fromXml(cameraFormatText)

        return StorageConfig(
            rootFolder = rootFolder,
            folderLevels = folderLevels,
            fileNaming = FileNamingConfig(
                photoPattern = photoPattern,
                pdfPattern = pdfPattern,
                sequenceDigits = sequenceDigits
            ),
            conflictStrategy = conflictStrategy,
            cameraOutputFormat = cameraOutputFormat
        )
    }

    fun serialize(config: StorageConfig): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<storage-config version="1">""")
        appendLine("    <!-- Root folder in Google Drive (reused if it already exists, created otherwise) -->")
        appendLine("    <root-folder>${escapeXml(config.rootFolder)}</root-folder>")
        appendLine()
        appendLine("    <!-- Subfolder hierarchy inside root-folder. Add, remove, or reorder <level> tags. -->")
        appendLine("    <folder-levels>")
        if (config.folderLevels.isEmpty()) {
            appendLine("        <!-- No subfolders; files saved directly under root-folder -->")
        } else {
            for (level in config.folderLevels) {
                appendLine("        <level>${escapeXml(level)}</level>")
            }
        }
        appendLine("    </folder-levels>")
        appendLine()
        appendLine("    <!-- Automatic file naming (extension .jpg or .pdf is appended automatically) -->")
        appendLine("    <file-naming>")
        appendLine("        <photo-pattern>${escapeXml(config.fileNaming.photoPattern)}</photo-pattern>")
        appendLine("        <pdf-pattern>${escapeXml(config.fileNaming.pdfPattern)}</pdf-pattern>")
        appendLine("        <sequence-digits>${config.fileNaming.sequenceDigits}</sequence-digits>")
        appendLine("    </file-naming>")
        appendLine()
        appendLine("    <!-- Conflict strategy: increment | overwrite -->")
        appendLine("    <conflict-strategy>${config.conflictStrategy.xmlValue}</conflict-strategy>")
        appendLine()
        appendLine("    <!-- Default format for Take Photo: jpg | pdf -->")
        appendLine("    <camera-output-format>${config.cameraOutputFormat.xmlValue}</camera-output-format>")
        appendLine("</storage-config>")
    }

    private fun Element.firstChildElement(tagName: String): Element? {
        val children = childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element && node.tagName == tagName) {
                return node
            }
        }
        return null
    }

    private fun Element.firstChildText(tagName: String): String? =
        firstChildElement(tagName)?.textContent

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
