package com.eaz.gatedrive.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime

class StorageConfigTest {

    private val fixedTime = LocalDateTime.of(2026, 12, 22, 11, 5, 30)

    @Test
    fun parseAndSerializeRoundTrip() {
        val original = StorageConfig(
            rootFolder = "gate",
            folderLevels = listOf("{yyyy}", "{MM}", "{yyyy}-{MM}-{dd}"),
            fileNaming = FileNamingConfig(
                photoPattern = "GATE_IMG_{yyyy}{MM}{dd}_{seq}",
                pdfPattern = "GATE_DOC_{yyyy}{MM}{dd}_{seq}",
                sequenceDigits = 4
            ),
            conflictStrategy = ConflictStrategy.OVERWRITE,
            cameraOutputFormat = CameraOutputFormat.PDF
        )

        val xml = StorageConfigXmlCodec.serialize(original)
        val parsed = StorageConfigXmlCodec.parse(xml)

        assertEquals(original, parsed)
    }

    @Test
    fun resolvesDefaultGateDateFolderAndAutoNames() {
        val config = StorageConfig()

        val photoTarget = StoragePathResolver.resolve(config, MediaType.PHOTO, fixedTime)
        assertEquals(listOf("gate", "2026-12-22"), photoTarget.folderSegments)
        assertEquals("IMG_20261222_110530_001.jpg", photoTarget.fileName)
        assertEquals("gate/2026-12-22/IMG_20261222_110530_001.jpg", photoTarget.fullPath)

        val pdfTarget = StoragePathResolver.resolve(config, MediaType.PDF, fixedTime)
        assertEquals(listOf("gate", "2026-12-22"), pdfTarget.folderSegments)
        assertEquals("DOC_20261222_110530_001.pdf", pdfTarget.fileName)
    }

    @Test
    fun incrementsSequenceWhenFileAlreadyExists() {
        val config = StorageConfig()
        val existing = setOf(
            "IMG_20261222_110530_001.jpg",
            "img_20261222_110530_002.jpg"
        )

        val target = StoragePathResolver.resolve(config, MediaType.PHOTO, fixedTime, existing)
        assertEquals("IMG_20261222_110530_003.jpg", target.fileName)
    }

    @Test
    fun overwriteStrategyKeepsFirstFileName() {
        val config = StorageConfig(conflictStrategy = ConflictStrategy.OVERWRITE)
        val existing = setOf("IMG_20261222_110530_001.jpg")

        val target = StoragePathResolver.resolve(config, MediaType.PHOTO, fixedTime, existing)
        assertEquals("IMG_20261222_110530_001.jpg", target.fileName)
    }

    @Test
    fun rejectsInvalidXml() {
        assertThrows(IllegalArgumentException::class.java) {
            StorageConfigXmlCodec.parse("<wrong-root></wrong-root>")
        }
        assertThrows(IllegalArgumentException::class.java) {
            StorageConfigXmlCodec.parse("<storage-config><root-folder>a/b</root-folder></storage-config>")
        }
    }
}
