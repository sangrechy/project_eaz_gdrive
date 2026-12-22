package com.eaz.gdrive.config

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

object StorageConfigXmlCodec {

    fun parse(xml: String): StorageConfig {
        val trimmed = xml.trim()
        require(trimmed.isNotEmpty()) { "The XML is empty." }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = true
            isIgnoringComments = true
        }
        val document = try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(trimmed)))
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid XML: ${e.message?.trim()}", e)
        }

        val root = document.documentElement
        require(root.tagName == "storage-config") {
            "The root element must be <storage-config>, found <${root.tagName}>."
        }

        val rootFolder = root.childText("root-folder").orEmpty()
        require(rootFolder.isNotEmpty()) { "<root-folder> is required." }
        require('/' !in rootFolder && '\\' !in rootFolder) {
            "<root-folder> must be a single folder name without slashes."
        }
        checkTokens(rootFolder, StoragePathResolver.FOLDER_TOKENS, "<root-folder>")

        val levels = buildList {
            val container = root.childElement("folder-levels")
            val nodes = container?.childNodes
            if (nodes != null) {
                for (i in 0 until nodes.length) {
                    val node = nodes.item(i)
                    if (node is Element && node.tagName == "level") {
                        val value = node.textContent.trim()
                        if (value.isNotEmpty()) {
                            checkTokens(value, StoragePathResolver.FOLDER_TOKENS, "<level>")
                            add(value)
                        }
                    }
                }
            }
        }

        val naming = root.childElement("file-naming")
            ?: throw IllegalArgumentException("<file-naming> is required.")

        val photoPattern = naming.childText("photo-pattern").orEmpty()
        val pdfPattern = naming.childText("pdf-pattern").orEmpty()
        require(photoPattern.isNotEmpty()) { "<photo-pattern> is required." }
        require(pdfPattern.isNotEmpty()) { "<pdf-pattern> is required." }
        checkTokens(photoPattern, StoragePathResolver.FILE_TOKENS, "<photo-pattern>")
        checkTokens(pdfPattern, StoragePathResolver.FILE_TOKENS, "<pdf-pattern>")

        val digitsText = naming.childText("sequence-digits") ?: "3"
        val digits = digitsText.toIntOrNull()
        require(digits != null && digits in 1..6) { "<sequence-digits> must be a number from 1 to 6." }

        return StorageConfig(
            rootFolder = rootFolder,
            folderLevels = levels,
            fileNaming = FileNamingConfig(photoPattern, pdfPattern, digits),
            conflictStrategy = ConflictStrategy.fromXml(root.childText("conflict-strategy") ?: "increment")
        )
    }

    fun serialize(config: StorageConfig): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<storage-config version="1">""")
        appendLine("    <!-- Top-level folder in Google Drive. Reused if it exists, created otherwise. -->")
        appendLine("    <root-folder>${escape(config.rootFolder)}</root-folder>")
        appendLine()
        appendLine("    <!-- Subfolders inside the root, one <level> per folder, outermost first. -->")
        appendLine("    <!-- Placeholders: {yyyy} {MM} {dd} {HH} {mm} {ss} {type} {ext} -->")
        appendLine("    <folder-levels>")
        for (level in config.folderLevels) {
            appendLine("        <level>${escape(level)}</level>")
        }
        appendLine("    </folder-levels>")
        appendLine()
        appendLine("    <!-- File names. The .jpg / .pdf extension is added automatically. -->")
        appendLine("    <!-- Same placeholders, plus {seq} for a counter that avoids name clashes. -->")
        appendLine("    <file-naming>")
        appendLine("        <photo-pattern>${escape(config.fileNaming.photoPattern)}</photo-pattern>")
        appendLine("        <pdf-pattern>${escape(config.fileNaming.pdfPattern)}</pdf-pattern>")
        appendLine("        <sequence-digits>${config.fileNaming.sequenceDigits}</sequence-digits>")
        appendLine("    </file-naming>")
        appendLine()
        appendLine("    <!-- If a file with the same name exists: increment | overwrite -->")
        appendLine("    <conflict-strategy>${config.conflictStrategy.xmlValue}</conflict-strategy>")
        appendLine("</storage-config>")
    }

    private fun checkTokens(template: String, allowed: Set<String>, where: String) {
        val unknown = StoragePathResolver.unknownTokens(template, allowed)
        require(unknown.isEmpty()) {
            val names = unknown.joinToString(", ") { "{$it}" }
            val valid = allowed.joinToString(" ") { "{$it}" }
            "Unknown placeholder $names in $where. Allowed: $valid"
        }
    }

    private fun Element.childElement(name: String): Element? {
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node is Element && node.tagName == name) return node
        }
        return null
    }

    private fun Element.childText(name: String): String? = childElement(name)?.textContent?.trim()

    private fun escape(input: String): String = buildString(input.length) {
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
