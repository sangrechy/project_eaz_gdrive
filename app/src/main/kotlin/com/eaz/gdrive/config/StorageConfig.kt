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
    val conflictStrategy: ConflictStrategy = ConflictStrategy.INCREMENT
) {
    /** Folder template as shown to the user, e.g. `gate/{yyyy}-{MM}-{dd}`. */
    val folderTemplate: String
        get() = (listOf(rootFolder) + folderLevels).joinToString("/")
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
