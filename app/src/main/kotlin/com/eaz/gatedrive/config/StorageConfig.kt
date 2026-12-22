package com.eaz.gatedrive.config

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
                    "Invalid <conflict-strategy> '$value'. Allowed values: increment, overwrite"
                )
    }
}

enum class CameraOutputFormat(val xmlValue: String, val mediaType: MediaType) {
    JPG("jpg", MediaType.PHOTO),
    PDF("pdf", MediaType.PDF);

    companion object {
        fun fromXml(value: String): CameraOutputFormat =
            entries.firstOrNull { it.xmlValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Invalid <camera-output-format> '$value'. Allowed values: jpg, pdf"
                )
    }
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
    val cameraOutputFormat: CameraOutputFormat = CameraOutputFormat.JPG
)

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
