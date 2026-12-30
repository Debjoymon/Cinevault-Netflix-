package com.cinevault.tv.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StoredZipDataSourceTest {

    private fun putStoredEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }.value
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    @Test
    fun realStoredZip32_selectsMainVideoAndMapsExactPayloadBytes() {
        val nfoBytes = "Release info".toByteArray(Charsets.UTF_8)
        val sampleBytes = ByteArray(2048) { 0x11 }
        val mainVideoBytes = ByteArray(8192) { i -> ((i * 31) and 0xFF).toByte() }.apply {
            // Matroska EBML header magic at start of movie payload
            this[0] = 0x1A
            this[1] = 0x45
            this[2] = 0xDF.toByte()
            this[3] = 0xA3.toByte()
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            putStoredEntry(zos, "release.nfo", nfoBytes)
            putStoredEntry(zos, "Sample/movie.sample.mkv", sampleBytes)
            putStoredEntry(zos, "Movie.2024.2160p.Remux.mkv", mainVideoBytes)
        }
        val zipBytes = baos.toByteArray()

        assertTrue(StoredZipDataSource.isZipLocalHeaderMagic(zipBytes, zipBytes.size))

        val eocdPos = StoredZipDataSource.findEocdOffset(zipBytes, zipBytes.size)
        assertTrue(eocdPos >= 0)

        val loc = StoredZipDataSource.resolveCentralDirectoryLocation(
            tailBuf = zipBytes,
            tailStart = 0L,
            eocdPos = eocdPos,
            readRange = { pos, len -> zipBytes.copyOfRange(pos.toInt(), pos.toInt() + len) }
        )
        assertNotNull(loc)
        val cdBytes = zipBytes.copyOfRange(loc!!.cdOffset.toInt(), (loc.cdOffset + loc.cdSize).toInt())
        val entries = StoredZipDataSource.parseCentralDirectoryEntries(cdBytes, loc.totalEntries)
        assertEquals(3, entries.size)

        val selection = StoredZipDataSource.selectBestPlayableZipEntry(entries)
        assertTrue(selection is StoredZipSelection.Playable)
        val chosen = (selection as StoredZipSelection.Playable).entry
        assertEquals("Movie.2024.2160p.Remux.mkv", chosen.fileName)
        assertEquals(mainVideoBytes.size.toLong(), chosen.uncompressedSize)

        val lfh = zipBytes.copyOfRange(
            chosen.localHeaderOffset.toInt(),
            chosen.localHeaderOffset.toInt() + StoredZipDataSource.LOCAL_FILE_HEADER_SIZE
        )
        val dataOffset = StoredZipDataSource.computeLocalFileDataOffset(chosen.localHeaderOffset, lfh)
        assertNotNull(dataOffset)
        val extracted = zipBytes.copyOfRange(dataOffset!!.toInt(), dataOffset.toInt() + mainVideoBytes.size)
        assertArrayEquals(mainVideoBytes, extracted)
    }

    @Test
    fun zip64Over4Gb_parses64BitCentralDirectoryAndEntryOffsets() {
        val hugeCdOffset = 58_000_000_000L
        val hugeCdSize = 128L
        val hugeEntryOffset = 5_200_000_000L
        val hugeVideoSize = 52_500_000_000L
        val zip64EocdOffset = hugeCdOffset + hugeCdSize

        // Build synthetic tail containing: ZIP64 EOCD (56B) + ZIP64 Locator (20B) + EOCD (22B)
        val tail = ByteBuffer.allocate(56 + 20 + 22).order(ByteOrder.LITTLE_ENDIAN)
        // ZIP64 EOCD
        tail.putInt(StoredZipDataSource.SIG_ZIP64_EOCD.toInt())
        tail.putLong(44L) // remaining size
        tail.putShort(45) // version made by
        tail.putShort(45) // version needed
        tail.putInt(0) // disk number
        tail.putInt(0) // cd start disk
        tail.putLong(1L) // entries on disk
        tail.putLong(1L) // total entries (offset 32)
        tail.putLong(hugeCdSize) // cd size (offset 40)
        tail.putLong(hugeCdOffset) // cd offset (offset 48)

        // ZIP64 EOCD Locator
        tail.putInt(StoredZipDataSource.SIG_ZIP64_LOCATOR.toInt())
        tail.putInt(0) // disk with zip64 eocd
        tail.putLong(zip64EocdOffset) // relative offset of zip64 eocd
        tail.putInt(1) // total disks

        // Standard EOCD with 0xFFFFFFFF sentinels
        tail.putInt(StoredZipDataSource.SIG_EOCD.toInt())
        tail.putShort(0)
        tail.putShort(0)
        tail.putShort(0xFFFF.toShort())
        tail.putShort(0xFFFF.toShort())
        tail.putInt(0xFFFFFFFF.toInt())
        tail.putInt(0xFFFFFFFF.toInt())
        tail.putShort(0)

        val tailBytes = tail.array()
        val eocdPos = StoredZipDataSource.findEocdOffset(tailBytes, tailBytes.size)
        assertEquals(76, eocdPos)

        val loc = StoredZipDataSource.resolveCentralDirectoryLocation(
            tailBuf = tailBytes,
            tailStart = zip64EocdOffset,
            eocdPos = eocdPos,
            readRange = { _, _ -> null }
        )
        assertNotNull(loc)
        assertEquals(hugeCdOffset, loc!!.cdOffset)
        assertEquals(hugeCdSize, loc.cdSize)
        assertEquals(1L, loc.totalEntries)

        // Build synthetic Central Directory header with ZIP64 Extra Field (0x0001)
        val nameBytes = "4K.Remux.m2ts".toByteArray(Charsets.UTF_8)
        val extraSize = 4 + 24 // headerId(2) + dataSize(2) + uncomp(8) + comp(8) + localOff(8)
        val cd = ByteBuffer.allocate(46 + nameBytes.size + extraSize).order(ByteOrder.LITTLE_ENDIAN)
        cd.putInt(StoredZipDataSource.SIG_CENTRAL_DIR_HEADER.toInt())
        cd.putShort(45) // version made by
        cd.putShort(45) // version needed
        cd.putShort(0) // flags
        cd.putShort(StoredZipEntry.COMPRESSION_STORED.toShort())
        cd.putShort(0) // mod time
        cd.putShort(0) // mod date
        cd.putInt(0) // crc
        cd.putInt(0xFFFFFFFF.toInt()) // compressedSize32 sentinel
        cd.putInt(0xFFFFFFFF.toInt()) // uncompressedSize32 sentinel
        cd.putShort(nameBytes.size.toShort())
        cd.putShort(extraSize.toShort())
        cd.putShort(0) // comment len
        cd.putShort(0) // disk start
        cd.putShort(0) // internal attrs
        cd.putInt(0) // external attrs
        cd.putInt(0xFFFFFFFF.toInt()) // localHeaderOffset32 sentinel
        cd.put(nameBytes)
        // ZIP64 extra field: strict spec order (uncompressed, compressed, localHeaderOffset)
        cd.putShort(StoredZipDataSource.EXTRA_ID_ZIP64.toShort())
        cd.putShort(24)
        cd.putLong(hugeVideoSize)
        cd.putLong(hugeVideoSize)
        cd.putLong(hugeEntryOffset)

        val parsed = StoredZipDataSource.parseCentralDirectoryEntries(cd.array(), 1L)
        assertEquals(1, parsed.size)
        assertEquals("4K.Remux.m2ts", parsed[0].fileName)
        assertEquals(hugeVideoSize, parsed[0].uncompressedSize)
        assertEquals(hugeVideoSize, parsed[0].compressedSize)
        assertEquals(hugeEntryOffset, parsed[0].localHeaderOffset)

        val selection = StoredZipDataSource.selectBestPlayableZipEntry(parsed)
        assertTrue(selection is StoredZipSelection.Playable)
        assertEquals(hugeVideoSize, (selection as StoredZipSelection.Playable).entry.uncompressedSize)
    }

    @Test
    fun selectBestPlayableZipEntry_reportsDeflateAndEncryptedArchivesClearly() {
        val deflated = listOf(
            StoredZipEntry(
                fileName = "Movie.mkv",
                compressionMethod = StoredZipEntry.COMPRESSION_DEFLATE,
                flags = 0,
                compressedSize = 1_000_000_000L,
                uncompressedSize = 1_500_000_000L,
                localHeaderOffset = 0L
            )
        )
        val deflateSelection = StoredZipDataSource.selectBestPlayableZipEntry(deflated)
        assertTrue(deflateSelection is StoredZipSelection.Unsupported)
        assertTrue((deflateSelection as StoredZipSelection.Unsupported).reason.contains("Deflate"))

        val encrypted = listOf(
            StoredZipEntry(
                fileName = "Movie.mp4",
                compressionMethod = StoredZipEntry.COMPRESSION_STORED,
                flags = 0x01,
                compressedSize = 2_000_000_000L,
                uncompressedSize = 2_000_000_000L,
                localHeaderOffset = 0L
            )
        )
        val encSelection = StoredZipDataSource.selectBestPlayableZipEntry(encrypted)
        assertTrue(encSelection is StoredZipSelection.Unsupported)
        assertTrue((encSelection as StoredZipSelection.Unsupported).reason.contains("encrypted", ignoreCase = true))
    }

    @Test
    fun isZipLocalHeaderMagic_rejectsNonZipContainers() {
        val mkv = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
        val mp4 = byteArrayOf(0x00, 0x00, 0x00, 0x20)
        assertFalse(StoredZipDataSource.isZipLocalHeaderMagic(mkv, mkv.size))
        assertFalse(StoredZipDataSource.isZipLocalHeaderMagic(mp4, mp4.size))
    }
}
