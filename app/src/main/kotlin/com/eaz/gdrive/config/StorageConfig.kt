package com.eaz.gdrive.config

enum class MediaType(val extension: String, val mimeType: String, val typeToken: String) {
    PHOTO(extension = "jpg", mimeType = "image/jpeg", typeToken = "photo"),
    PDF(extension = "pdf", mimeType = "application/pdf", typeToken = "pdf")
}

enum class ConflictStrategy(val xmlValue: String) {
    INCREMENT("increment"),
    OVERWRITE("overwrite");

    companion object {
        fun fromXml(value: String): ConflictStrategy =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid <conflict-strategy> '$value'. Allowed values: increment, overwrite."
                )
    }
}

enum class LinkTarget(val xmlValue: String, val label: String) {
    FILE("file", "File link"),
    FOLDER("folder", "Folder link"),
    ROOT("root", "Root link");

    companion object {
        fun fromXml(value: String): LinkTarget =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid <link-target> '$value'. Allowed values: file, folder, root."
                )
    }
}

enum class AccessVisibility(val xmlValue: String) {
    PRIVATE("private"),
    ANYONE("anyone"),
    DOMAIN("domain");

    companion object {
        fun fromXml(value: String): AccessVisibility =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid access visibility '$value'. Allowed: private, anyone, domain."
                )
    }
}

enum class AccessRole(val xmlValue: String) {
    READER("reader"),
    COMMENTER("commenter"),
    WRITER("writer");

    companion object {
        fun fromXml(value: String): AccessRole =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid access role '$value'. Allowed: reader, commenter, writer."
                )
    }
}

enum class AccessTarget(val xmlValue: String) {
    FILE("file"),
    FOLDER("folder"),
    ROOT("root"),
    BOTH("both");

    companion object {
        fun fromXml(value: String): AccessTarget =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid access target '$value'. Allowed: file, folder, root, both."
                )
    }
}

data class AccessConfig(
    val visibility: AccessVisibility = AccessVisibility.PRIVATE,
    val role: AccessRole = AccessRole.READER,
    val target: AccessTarget = AccessTarget.FILE,
    val domain: String? = null
)

data class PeriodRule(
    val name: String,
    val fromHour: Int,
    val toHour: Int
) {
    fun matches(hour: Int): Boolean =
        if (fromHour <= toHour) hour in fromHour..toHour
        else hour >= fromHour || hour <= toHour
}

/** What a photo taken with the camera is saved as. A user preference, not part of the folder XML. */
enum class CameraOutputFormat(val label: String, val mediaType: MediaType) {
    JPG("JPG", MediaType.PHOTO),
    PDF("PDF", MediaType.PDF)
}

data class FileNamingConfig(
    val photoPattern: String = "IMG_{yyyy}{MM}{dd}_{HH}{mm}{ss}_{seq}",
    val pdfPattern: String = "DOC_{yyyy}{MM}{dd}_{HH}{mm}{ss}_{seq}",
    val sequenceDigits: Int = 3
)

data class StorageConfig(
    val rootFolder: String = "gate",
    val folderLevels: List<String> = listOf("{yyyy}-{MM}-{dd}"),
    val fileNaming: FileNamingConfig = FileNamingConfig(),
    val conflictStrategy: ConflictStrategy = ConflictStrategy.INCREMENT,
    val periods: List<PeriodRule> = DEFAULT_PERIODS,
    val access: AccessConfig = AccessConfig(),
    val linkTarget: LinkTarget = LinkTarget.FILE
) {
    /** Folder template as shown to the user, e.g. `gate/{yyyy}-{MM}-{dd}`. */
    val folderTemplate: String
        get() = (listOf(rootFolder) + folderLevels).joinToString("/")

    fun requiresManualName(mediaTypes: Collection<MediaType> = MediaType.entries): Boolean {
        if ("{name}" in rootFolder || folderLevels.any { "{name}" in it }) return true
        return mediaTypes.any { type ->
            val pattern = when (type) {
                MediaType.PHOTO -> fileNaming.photoPattern
                MediaType.PDF -> fileNaming.pdfPattern
            }
            "{name}" in pattern
        }
    }

    companion object {
        val DEFAULT_PERIODS: List<PeriodRule> = listOf(
            PeriodRule("morning", 5, 11),
            PeriodRule("afternoon", 12, 16),
            PeriodRule("evening", 17, 20),
            PeriodRule("night", 21, 4)
        )
    }
}

data class ResolvedUploadTarget(
    val folderSegments: List<String>,
    val fileName: String,
    val mediaType: MediaType
) {
    val folderPath: String
        get() = folderSegments.joinToString("/")

    val fullPath: String
        get() = (folderSegments + fileName).joinToString("/")
}
