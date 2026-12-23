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

        val periods = parsePeriods(root.childElement("periods"))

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

        val access = parseAccess(root.childElement("access"))
        val linkTarget = LinkTarget.fromXml(root.childText("link-target") ?: "file")

        return StorageConfig(
            rootFolder = rootFolder,
            folderLevels = levels,
            fileNaming = FileNamingConfig(photoPattern, pdfPattern, digits),
            conflictStrategy = ConflictStrategy.fromXml(root.childText("conflict-strategy") ?: "increment"),
            periods = periods,
            access = access,
            linkTarget = linkTarget
        )
    }

    private fun parsePeriods(container: Element?): List<PeriodRule> {
        if (container == null) return StorageConfig.DEFAULT_PERIODS
        val parsed = buildList {
            val nodes = container.childNodes
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node is Element && node.tagName == "period") {
                    val name = node.getAttribute("name").trim()
                    val from = node.getAttribute("from").trim().toIntOrNull()
                    val to = node.getAttribute("to").trim().toIntOrNull()
                    require(name.isNotEmpty()) { "<period> requires a non-empty name attribute." }
                    require(from != null && from in 0..23) {
                        "<period name=\"$name\"> requires 'from' between 0 and 23."
                    }
                    require(to != null && to in 0..23) {
                        "<period name=\"$name\"> requires 'to' between 0 and 23."
                    }
                    add(PeriodRule(name, from, to))
                }
            }
        }
        return parsed.ifEmpty { StorageConfig.DEFAULT_PERIODS }
    }

    private fun parseAccess(element: Element?): AccessConfig {
        if (element == null) return AccessConfig()
        val visibility = element.getAttribute("visibility").ifBlank { "private" }
        val role = element.getAttribute("role").ifBlank { "reader" }
        val target = element.getAttribute("target").ifBlank { "file" }
        val domain = element.getAttribute("domain").trim().takeIf { it.isNotEmpty() }
        return AccessConfig(
            visibility = AccessVisibility.fromXml(visibility),
            role = AccessRole.fromXml(role),
            target = AccessTarget.fromXml(target),
            domain = domain
        )
    }

    fun serialize(config: StorageConfig): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<storage-config version="2">""")
        appendLine("    <!-- Top-level folder in Google Drive. Reused if it exists, created otherwise. -->")
        appendLine("    <root-folder>${escape(config.rootFolder)}</root-folder>")
        appendLine()
        appendLine("    <!-- Multi-level subfolders inside root, one <level> per folder. -->")
        appendLine("    <!-- Tokens: {yyyy} {yy} {MM} {MMM} {dd} {day} {day-full} {HH} {hh} {mm} {ss} {ampm} {period} {type} {ext} {name} -->")
        appendLine("    <folder-levels>")
        for (level in config.folderLevels) {
            appendLine("        <level>${escape(level)}</level>")
        }
        appendLine("    </folder-levels>")
        appendLine()
        appendLine("    <!-- Custom time-of-day ranges (00-23) used by {period}. -->")
        appendLine("    <periods>")
        for (p in config.periods) {
            val f = p.fromHour.toString().padStart(2, '0')
            val t = p.toHour.toString().padStart(2, '0')
            appendLine("""        <period name="${escape(p.name)}" from="$f" to="$t" />""")
        }
        appendLine("    </periods>")
        appendLine()
        appendLine("    <!-- File names (.jpg / .pdf added automatically). Supports {name} for manual prompt and {seq}. -->")
        appendLine("    <file-naming>")
        appendLine("        <photo-pattern>${escape(config.fileNaming.photoPattern)}</photo-pattern>")
        appendLine("        <pdf-pattern>${escape(config.fileNaming.pdfPattern)}</pdf-pattern>")
        appendLine("        <sequence-digits>${config.fileNaming.sequenceDigits}</sequence-digits>")
        appendLine("    </file-naming>")
        appendLine()
        appendLine("    <!-- If a file with the same name exists: increment | overwrite -->")
        appendLine("    <conflict-strategy>${config.conflictStrategy.xmlValue}</conflict-strategy>")
        appendLine()
        appendLine("    <!-- Which Drive link to return after upload: file | folder | root -->")
        appendLine("    <link-target>${config.linkTarget.xmlValue}</link-target>")
        appendLine()
        appendLine("    <!-- Access: visibility = private | anyone | domain, role = reader | commenter | writer, target = file | folder | root | both -->")
        val domainAttr = config.access.domain?.let { """ domain="${escape(it)}"""" }.orEmpty()
        appendLine(
            """    <access visibility="${config.access.visibility.xmlValue}" """ +
                """role="${config.access.role.xmlValue}" """ +
                """target="${config.access.target.xmlValue}"$domainAttr />"""
        )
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
