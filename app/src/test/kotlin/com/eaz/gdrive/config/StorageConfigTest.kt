package com.eaz.gdrive.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StorageConfigTest {

    private val time = LocalDateTime.of(2026, 12, 22, 11, 5, 30)

    @Test
    fun serializeThenParseRoundTrips() {
        val original = StorageConfig(
            rootFolder = "Site Photos",
            folderLevels = listOf("{yyyy}", "{MM}", "{type}"),
            fileNaming = FileNamingConfig("P_{yyyy}{MM}{dd}_{seq}", "D_{yyyy}{MM}{dd}_{seq}", 4),
            conflictStrategy = ConflictStrategy.OVERWRITE
        )
        assertEquals(original, StorageConfigXmlCodec.parse(StorageConfigXmlCodec.serialize(original)))
    }

    @Test
    fun noSubfoldersRoundTrips() {
        val original = StorageConfig(folderLevels = emptyList())
        assertEquals(original, StorageConfigXmlCodec.parse(StorageConfigXmlCodec.serialize(original)))
    }

    @Test
    fun defaultResolvesToDateFolderAndTimestampedName() {
        val config = StorageConfig()

        val photo = StoragePathResolver.resolve(config, MediaType.PHOTO, time)
        assertEquals(listOf("gate", "2026-12-22"), photo.folderSegments)
        assertEquals("IMG_20261222_110530_001.jpg", photo.fileName)

        val pdf = StoragePathResolver.resolve(config, MediaType.PDF, time)
        assertEquals("gate/2026-12-22/DOC_20261222_110530_001.pdf", pdf.fullPath)
    }

    @Test
    fun sequenceSkipsNamesAlreadyInTheFolder_caseInsensitive() {
        val existing = setOf("IMG_20261222_110530_001.jpg", "img_20261222_110530_002.jpg")
        val target = StoragePathResolver.resolve(StorageConfig(), MediaType.PHOTO, time, existing)
        assertEquals("IMG_20261222_110530_003.jpg", target.fileName)
    }

    @Test
    fun patternWithoutSeqGetsNumericSuffixOnClash() {
        val config = StorageConfig(
            fileNaming = FileNamingConfig("Gate_{dd}-{MM}", "Gate_{dd}-{MM}", 2)
        )
        val first = StoragePathResolver.resolve(config, MediaType.PHOTO, time)
        assertEquals("Gate_22-12.jpg", first.fileName)

        val second = StoragePathResolver.resolve(config, MediaType.PHOTO, time, setOf("Gate_22-12.jpg"))
        assertEquals("Gate_22-12_02.jpg", second.fileName)

        val third = StoragePathResolver.resolve(
            config, MediaType.PHOTO, time, setOf("Gate_22-12.jpg", "Gate_22-12_02.jpg")
        )
        assertEquals("Gate_22-12_03.jpg", third.fileName)
    }

    @Test
    fun overwriteKeepsTheSameName() {
        val config = StorageConfig(conflictStrategy = ConflictStrategy.OVERWRITE)
        val target = StoragePathResolver.resolve(
            config, MediaType.PHOTO, time, setOf("IMG_20261222_110530_001.jpg")
        )
        assertEquals("IMG_20261222_110530_001.jpg", target.fileName)
    }

    @Test
    fun extensionIsNotDuplicatedWhenPatternAlreadyHasIt() {
        val config = StorageConfig(
            fileNaming = FileNamingConfig("scan_{ss}.{ext}", "scan_{ss}.{ext}", 3)
        )
        assertEquals("scan_30.jpg", StoragePathResolver.resolve(config, MediaType.PHOTO, time).fileName)
        assertEquals("scan_30.pdf", StoragePathResolver.resolve(config, MediaType.PDF, time).fileName)
    }

    @Test
    fun typePlaceholderCanBeUsedAsAFolder() {
        val config = StorageConfig(folderLevels = listOf("{yyyy}-{MM}-{dd}", "{type}"))
        assertEquals(
            "gate/2026-12-22/photo",
            StoragePathResolver.resolve(config, MediaType.PHOTO, time).folderPath
        )
    }

    @Test
    fun dangerousFolderNamesAreNeutralised() {
        val config = StorageConfig(rootFolder = "gate", folderLevels = listOf("..", "a:b*c", "   "))
        val target = StoragePathResolver.resolve(config, MediaType.PHOTO, time)
        assertEquals(listOf("gate", "a_b_c"), target.folderSegments)
    }

    @Test
    fun rejectsMalformedOrIncompleteXml() {
        assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse("") }
        assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse("<a><b></a>") }
        assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse("<other/>") }
        assertThrows(IllegalArgumentException::class.java) {
            StorageConfigXmlCodec.parse("<storage-config><root-folder>gate</root-folder></storage-config>")
        }
    }

    @Test
    fun rejectsSlashesInRootFolder() {
        val xml = StorageConfigXmlCodec.serialize(StorageConfig()).replace(">gate<", ">a/b<")
        assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse(xml) }
    }

    @Test
    fun rejectsUnknownPlaceholdersWithAHelpfulMessage() {
        val xml = StorageConfigXmlCodec.serialize(StorageConfig()).replace("{yyyy}-{MM}-{dd}", "{year}")
        val error = assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse(xml) }
        assertTrue(error.message!!.contains("{year}"))
    }

    @Test
    fun rejectsSeqInFolderLevels() {
        val xml = StorageConfigXmlCodec.serialize(StorageConfig()).replace("{yyyy}-{MM}-{dd}", "{seq}")
        assertThrows(IllegalArgumentException::class.java) { StorageConfigXmlCodec.parse(xml) }
    }

    @Test
    fun rejectsBadSequenceDigitsAndConflictStrategy() {
        val base = StorageConfigXmlCodec.serialize(StorageConfig())
        assertThrows(IllegalArgumentException::class.java) {
            StorageConfigXmlCodec.parse(base.replace(">3<", ">9<"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            StorageConfigXmlCodec.parse(base.replace(">increment<", ">replace<"))
        }
    }

    @Test
    fun legacyCameraFormatElementIsIgnored() {
        val xml = StorageConfigXmlCodec.serialize(StorageConfig())
            .replace("</storage-config>", "<camera-output-format>pdf</camera-output-format></storage-config>")
        assertEquals(StorageConfig(), StorageConfigXmlCodec.parse(xml))
    }

    @Test
    fun bundledDefaultFileParses() {
        val xml = java.io.File("src/main/res/raw/storage_config.xml").readText()
        assertEquals(StorageConfig(), StorageConfigXmlCodec.parse(xml))
    }
}
