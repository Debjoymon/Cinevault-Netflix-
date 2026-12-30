package com.cinevault.tv.player

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M2tsToTsDataSourceTest {

    private fun buildM2tsBuffer(packetCount: Int, leadingGarbage: Int = 0): ByteArray {
        val buf = ByteArray(leadingGarbage + packetCount * M2tsDetectionState.M2TS_PACKET_SIZE)
        for (p in 0 until packetCount) {
            val base = leadingGarbage + p * M2tsDetectionState.M2TS_PACKET_SIZE
            buf[base + M2tsDetectionState.M2TS_HEADER_SIZE] = M2tsDetectionState.TS_SYNC_BYTE
        }
        return buf
    }

    @Test
    fun detectBluRayM2tsBaseOffset_detectsCanonicalM2tsAndRejectsStandardTs() {
        val m2ts = buildM2tsBuffer(packetCount = 6)
        assertEquals(0, M2tsToTsDataSource.detectBluRayM2tsBaseOffset(m2ts, m2ts.size))

        val shifted = buildM2tsBuffer(packetCount = 6, leadingGarbage = 13)
        assertEquals(13, M2tsToTsDataSource.detectBluRayM2tsBaseOffset(shifted, shifted.size))

        val standardTs = ByteArray(6 * M2tsDetectionState.TS_PACKET_SIZE)
        for (p in 0 until 6) {
            standardTs[p * M2tsDetectionState.TS_PACKET_SIZE] = M2tsDetectionState.TS_SYNC_BYTE
        }
        assertNull(M2tsToTsDataSource.detectBluRayM2tsBaseOffset(standardTs, standardTs.size))
    }

    @Test
    fun computeMappedM2tsRawLength_preservesOpenEndedRangeRequests() {
        val rawLength = M2tsToTsDataSource.computeMappedM2tsRawLength(
            dataSpecLength = C.LENGTH_UNSET.toLong(),
            logicalPos = 188L * 100L,
            requestedLogicalLen = 188L * 900L,
            startPacket = 100L,
            rawStartByte = 192L * 100L,
            knownRawTotal = 192L * 1000L
        )
        assertEquals(C.LENGTH_UNSET.toLong(), rawLength)
    }

    @Test
    fun computeMappedM2tsRawLength_mapsBoundedRequestsAndClampsToKnownRawTotal() {
        val exact = M2tsToTsDataSource.computeMappedM2tsRawLength(
            dataSpecLength = 188L * 5L,
            logicalPos = 188L * 10L,
            requestedLogicalLen = 188L * 5L,
            startPacket = 10L,
            rawStartByte = 192L * 10L,
            knownRawTotal = 192L * 100L
        )
        assertEquals(192L * 5L, exact)

        val clamped = M2tsToTsDataSource.computeMappedM2tsRawLength(
            dataSpecLength = 188L * 20L,
            logicalPos = 188L * 95L,
            requestedLogicalLen = 188L * 20L,
            startPacket = 95L,
            rawStartByte = 192L * 95L,
            knownRawTotal = 192L * 100L
        )
        assertEquals(192L * 5L, clamped)
    }

    @Test
    fun findNextM2tsSync_requiresConsecutiveStrideAndRejectsStrayTailSyncByte() {
        val valid = buildM2tsBuffer(packetCount = 4, leadingGarbage = 17)
        assertEquals(
            17 + M2tsDetectionState.M2TS_HEADER_SIZE,
            M2tsToTsDataSource.findNextM2tsSync(valid, from = 0, limit = valid.size)
        )

        // Lone stray 0x47 byte near the tail of the buffer without a 192-byte-strided partner
        // must return -1 instead of false-locking on payload data.
        val tailStray = ByteArray(300)
        tailStray[210] = M2tsDetectionState.TS_SYNC_BYTE
        assertEquals(-1, M2tsToTsDataSource.findNextM2tsSync(tailStray, from = 0, limit = tailStray.size))
    }

    @Test
    fun detectionState_logicalTotalLengthMaps192To188Packets() {
        val state = M2tsDetectionState()
        assertEquals(C.LENGTH_UNSET.toLong(), state.logicalTotalLength())

        state.markM2ts(packetBaseOffset = 0, rawTotalBytes = 192L * 500L + 77L)
        assertEquals(188L * 500L, state.logicalTotalLength())
    }
}
