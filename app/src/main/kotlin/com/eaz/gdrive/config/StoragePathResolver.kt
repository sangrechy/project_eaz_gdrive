package com.eaz.gdrive.config

import java.time.LocalDateTime

object StoragePathResolver {

    val FILE_TOKENS: Set<String> =
        setOf("yyyy", "MM", "dd", "HH", "mm", "ss", "type", "ext", "seq")

    /** `{seq}` only makes sense for file names, never for folders. */
    val FOLDER_TOKENS: Set<String> = FILE_TOKENS - "seq"

    private val tokenRegex = Regex("""\{([^{}]*)\}""")
    private val invalidChars = Regex("""[/\\:*?"<>|\u0000-\u001F]""")
    private const val MAX_SEGMENT_LENGTH = 100
    private const val FALLBACK_FOLDER = "Uploads"

    fun unknownTokens(template: String, allowed: Set<String>): List<String> =
        tokenRegex.findAll(template)
            .map { it.groupValues[1] }
            .filter { it !in allowed }
            .distinct()
            .toList()

    fun resolve(
        config: StorageConfig,
        mediaType: MediaType,
        timestamp: LocalDateTime,
        existingFileNames: Set<String> = emptySet()
    ): ResolvedUploadTarget {
        val segments = buildList {
            val root = sanitize(expand(config.rootFolder, mediaType, timestamp, null, 1))
            add(root.ifEmpty { FALLBACK_FOLDER })
            for (level in config.folderLevels) {
                val segment = sanitize(expand(level, mediaType, timestamp, null, 1))
                if (segment.isNotEmpty()) add(segment)
            }
        }

        val pattern = when (mediaType) {
            MediaType.PHOTO -> config.fileNaming.photoPattern
            MediaType.PDF -> config.fileNaming.pdfPattern
        }

        return ResolvedUploadTarget(
            folderSegments = segments,
            fileName = resolveFileName(
                pattern = pattern,
                mediaType = mediaType,
                timestamp = timestamp,
                digits = config.fileNaming.sequenceDigits,
                strategy = config.conflictStrategy,
                existing = existingFileNames.mapTo(HashSet()) { it.lowercase() }
            ),
            mediaType = mediaType
        )
    }

    private fun resolveFileName(
        pattern: String,
        mediaType: MediaType,
        timestamp: LocalDateTime,
        digits: Int,
        strategy: ConflictStrategy,
        existing: Set<String>
    ): String {
        val suffix = ".${mediaType.extension}"

        fun candidate(seq: Int): String {
            val base = sanitize(expand(pattern, mediaType, timestamp, seq, digits))
                .ifEmpty { mediaType.typeToken }
            return if (base.endsWith(suffix, ignoreCase = true)) base else base + suffix
        }

        if (strategy == ConflictStrategy.OVERWRITE) return candidate(1)

        if (pattern.contains("{seq}")) {
            var seq = 1
            while (true) {
                val name = candidate(seq)
                if (name.lowercase() !in existing) return name
                seq++
            }
        }

        val first = candidate(1)
        if (first.lowercase() !in existing) return first
        val stem = first.removeSuffix(suffix)
        var n = 2
        while (true) {
            val name = "${stem}_${n.toString().padStart(digits, '0')}$suffix"
            if (name.lowercase() !in existing) return name
            n++
        }
    }

    private fun expand(
        template: String,
        mediaType: MediaType,
        t: LocalDateTime,
        seq: Int?,
        digits: Int
    ): String = tokenRegex.replace(template) { match ->
        when (match.groupValues[1]) {
            "yyyy" -> t.year.toString().padStart(4, '0')
            "MM" -> t.monthValue.toString().padStart(2, '0')
            "dd" -> t.dayOfMonth.toString().padStart(2, '0')
            "HH" -> t.hour.toString().padStart(2, '0')
            "mm" -> t.minute.toString().padStart(2, '0')
            "ss" -> t.second.toString().padStart(2, '0')
            "type" -> mediaType.typeToken
            "ext" -> mediaType.extension
            "seq" -> seq?.toString()?.padStart(digits, '0') ?: match.value
            else -> match.value
        }
    }

    /** Drive allows almost anything, but `/`, control characters and dot-only names cause trouble. */
    private fun sanitize(segment: String): String =
        segment.replace(invalidChars, "_").trim().trim('.').trim().take(MAX_SEGMENT_LENGTH)
}
