package com.eaz.gdrive.config

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object StoragePathResolver {

    /** Placeholders valid in folder names (everything except `{seq}`). */
    val FOLDER_TOKENS: Set<String> = setOf(
        "yyyy", "yy", "MM", "MMM", "dd",
        "day", "day-full",
        "HH", "hh", "mm", "ss", "ampm", "period",
        "type", "ext", "name"
    )

    /** Placeholders valid in file names. */
    val FILE_TOKENS: Set<String> = FOLDER_TOKENS + "seq"

    private val tokenRegex = Regex("""\{([^{}]*)\}""")
    private val invalidChars = Regex("""[/\\:*?"<>|\u0000-\u001F]""")
    private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    private val shortDayFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val fullDayFmt = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private const val MAX_SEGMENT_LENGTH = 100
    private const val FALLBACK_FOLDER = "Uploads"
    private const val FALLBACK_NAME = "item"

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
        existingFileNames: Set<String> = emptySet(),
        manualName: String? = null
    ): ResolvedUploadTarget {
        val cleanName = manualName?.let(::sanitize)?.takeIf { it.isNotEmpty() } ?: FALLBACK_NAME
        val periodLabel = resolvePeriod(config.periods, timestamp.hour)

        val segments = buildList {
            val root = sanitize(expand(config.rootFolder, mediaType, timestamp, periodLabel, cleanName, null, 1))
            add(root.ifEmpty { FALLBACK_FOLDER })
            for (level in config.folderLevels) {
                val segment = sanitize(expand(level, mediaType, timestamp, periodLabel, cleanName, null, 1))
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
                periodLabel = periodLabel,
                manualName = cleanName,
                digits = config.fileNaming.sequenceDigits,
                strategy = config.conflictStrategy,
                existing = existingFileNames.mapTo(HashSet()) { it.lowercase() }
            ),
            mediaType = mediaType
        )
    }

    private fun resolvePeriod(periods: List<PeriodRule>, hour: Int): String =
        periods.firstOrNull { it.matches(hour) }?.name
            ?: StorageConfig.DEFAULT_PERIODS.firstOrNull { it.matches(hour) }?.name
            ?: "day"

    private fun resolveFileName(
        pattern: String,
        mediaType: MediaType,
        timestamp: LocalDateTime,
        periodLabel: String,
        manualName: String,
        digits: Int,
        strategy: ConflictStrategy,
        existing: Set<String>
    ): String {
        val suffix = ".${mediaType.extension}"

        fun candidate(seq: Int): String {
            val base = sanitize(expand(pattern, mediaType, timestamp, periodLabel, manualName, seq, digits))
                .ifEmpty { mediaType.typeToken }
            return if (base.endsWith(suffix, ignoreCase = true)) base else base + suffix
        }

        if (strategy == ConflictStrategy.OVERWRITE) return candidate(1)

        if ("{seq}" in pattern) {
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
        periodLabel: String,
        manualName: String,
        seq: Int?,
        digits: Int
    ): String = tokenRegex.replace(template) { match ->
        when (match.groupValues[1]) {
            "yyyy" -> t.year.toString().padStart(4, '0')
            "yy" -> (t.year % 100).toString().padStart(2, '0')
            "MM" -> t.monthValue.toString().padStart(2, '0')
            "MMM" -> t.format(shortMonthFmt)
            "dd" -> t.dayOfMonth.toString().padStart(2, '0')
            "day" -> t.format(shortDayFmt)
            "day-full" -> t.format(fullDayFmt)
            "HH" -> t.hour.toString().padStart(2, '0')
            "hh" -> {
                val h = t.hour % 12
                (if (h == 0) 12 else h).toString().padStart(2, '0')
            }
            "mm" -> t.minute.toString().padStart(2, '0')
            "ss" -> t.second.toString().padStart(2, '0')
            "ampm" -> if (t.hour < 12) "AM" else "PM"
            "period" -> periodLabel
            "type" -> mediaType.typeToken
            "ext" -> mediaType.extension
            "name" -> manualName
            "seq" -> seq?.toString()?.padStart(digits, '0') ?: match.value
            else -> match.value
        }
    }

    /** Drive allows almost anything, but `/`, control characters and dot-only names cause trouble. */
    private fun sanitize(segment: String): String =
        segment.replace(invalidChars, "_").trim().trim('.').trim().take(MAX_SEGMENT_LENGTH)
}
