package com.eaz.gatedrive.config

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object StoragePathResolver {

    private val invalidNameChars = Regex("""[/\\:*?"<>|]""")

    fun resolve(
        config: StorageConfig,
        mediaType: MediaType,
        timestamp: LocalDateTime = LocalDateTime.now(),
        existingFileNames: Set<String> = emptySet()
    ): ResolvedUploadTarget {
        val folderSegments = buildList {
            add(sanitizeSegment(expandTokens(config.rootFolder, mediaType, timestamp, sequence = null, sequenceDigits = config.fileNaming.sequenceDigits)))
            for (level in config.folderLevels) {
                val expanded = sanitizeSegment(
                    expandTokens(
                        template = level,
                        mediaType = mediaType,
                        timestamp = timestamp,
                        sequence = null,
                        sequenceDigits = config.fileNaming.sequenceDigits
                    )
                )
                if (expanded.isNotEmpty()) {
                    add(expanded)
                }
            }
        }

        val rawPattern = when (mediaType) {
            MediaType.PHOTO -> config.fileNaming.photoPattern
            MediaType.PDF -> config.fileNaming.pdfPattern
        }

        val fileName = resolveFileName(
            pattern = rawPattern,
            mediaType = mediaType,
            timestamp = timestamp,
            sequenceDigits = config.fileNaming.sequenceDigits,
            conflictStrategy = config.conflictStrategy,
            existingFileNames = existingFileNames
        )

        return ResolvedUploadTarget(
            folderSegments = folderSegments,
            fileName = fileName,
            mediaType = mediaType
        )
    }

    private fun resolveFileName(
        pattern: String,
        mediaType: MediaType,
        timestamp: LocalDateTime,
        sequenceDigits: Int,
        conflictStrategy: ConflictStrategy,
        existingFileNames: Set<String>
    ): String {
        val hasSeqToken = pattern.contains("{seq}")
        val normalizedExisting = existingFileNames.map { it.lowercase() }.toSet()

        fun buildCandidate(seq: Int): String {
            val base = sanitizeSegment(
                expandTokens(
                    template = pattern,
                    mediaType = mediaType,
                    timestamp = timestamp,
                    sequence = seq,
                    sequenceDigits = sequenceDigits
                )
            ).ifEmpty { mediaType.typeToken }
            val extSuffix = ".${mediaType.extension}"
            return if (base.endsWith(extSuffix, ignoreCase = true)) {
                base
            } else {
                "$base$extSuffix"
            }
        }

        if (conflictStrategy == ConflictStrategy.OVERWRITE) {
            return buildCandidate(1)
        }

        if (hasSeqToken) {
            var seq = 1
            while (true) {
                val candidate = buildCandidate(seq)
                if (candidate.lowercase() !in normalizedExisting) {
                    return candidate
                }
                seq++
            }
        } else {
            val first = buildCandidate(1)
            if (first.lowercase() !in normalizedExisting) {
                return first
            }
            val dotIndex = first.lastIndexOf('.')
            val stem = if (dotIndex > 0) first.substring(0, dotIndex) else first
            val ext = if (dotIndex > 0) first.substring(dotIndex) else ""
            var suffix = 2
            while (true) {
                val candidate = "${stem}_${suffix.toString().padStart(sequenceDigits, '0')}$ext"
                if (candidate.lowercase() !in normalizedExisting) {
                    return candidate
                }
                suffix++
            }
        }
    }

    private fun expandTokens(
        template: String,
        mediaType: MediaType,
        timestamp: LocalDateTime,
        sequence: Int?,
        sequenceDigits: Int
    ): String {
        var result = template
            .replace("{yyyy}", timestamp.format(DateTimeFormatter.ofPattern("yyyy")))
            .replace("{MM}", timestamp.format(DateTimeFormatter.ofPattern("MM")))
            .replace("{dd}", timestamp.format(DateTimeFormatter.ofPattern("dd")))
            .replace("{HH}", timestamp.format(DateTimeFormatter.ofPattern("HH")))
            .replace("{mm}", timestamp.format(DateTimeFormatter.ofPattern("mm")))
            .replace("{ss}", timestamp.format(DateTimeFormatter.ofPattern("ss")))
            .replace("{ext}", mediaType.extension)
            .replace("{type}", mediaType.typeToken)

        if (sequence != null) {
            val padded = sequence.toString().padStart(sequenceDigits, '0')
            result = result.replace("{seq}", padded)
        }
        return result
    }

    private fun sanitizeSegment(segment: String): String =
        segment.trim().replace(invalidNameChars, "_")
}
