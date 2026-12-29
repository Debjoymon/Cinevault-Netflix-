package com.cinevault.tv.player

import androidx.media3.common.C
import androidx.media3.exoplayer.Renderer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class SubtitleOffsetRendererTest {

    @Test
    fun formatSubtitleOffsetSeconds_formatsZeroPositiveNegativeAndBounds() {
        assertEquals("0.0s", formatSubtitleOffsetSeconds(0L))
        assertEquals("+0.5s", formatSubtitleOffsetSeconds(500L))
        assertEquals("-1.5s", formatSubtitleOffsetSeconds(-1_500L))
        assertEquals("+30.0s", formatSubtitleOffsetSeconds(SUBTITLE_OFFSET_MAX_MS))
        assertEquals("-30.0s", formatSubtitleOffsetSeconds(SUBTITLE_OFFSET_MIN_MS))
    }

    @Test
    fun clampSubtitleOffsetMs_clampsToSupportedRange() {
        assertEquals(SUBTITLE_OFFSET_MIN_MS, clampSubtitleOffsetMs(-90_000L))
        assertEquals(SUBTITLE_OFFSET_MAX_MS, clampSubtitleOffsetMs(90_000L))
        assertEquals(1_500L, clampSubtitleOffsetMs(1_500L))
    }

    @Test
    fun computeShiftedSubtitlePositionUs_shiftsAndClampsProperly() {
        assertEquals(C.TIME_UNSET, computeShiftedSubtitlePositionUs(C.TIME_UNSET, 1_000_000L))
        assertEquals(5_000_000L, computeShiftedSubtitlePositionUs(5_000_000L, 0L))
        assertEquals(3_500_000L, computeShiftedSubtitlePositionUs(5_000_000L, 1_500_000L))
        assertEquals(0L, computeShiftedSubtitlePositionUs(1_000_000L, 2_500_000L))
        assertEquals(6_500_000L, computeShiftedSubtitlePositionUs(5_000_000L, -1_500_000L))
    }

    @Test
    fun subtitleOffsetRenderer_shiftsPositionAndNotifiesOnlyOnOffsetChange() {
        val recordedCalls = mutableListOf<Pair<Long, Long>>()
        val fakeDelegate = Proxy.newProxyInstance(
            Renderer::class.java.classLoader,
            arrayOf(Renderer::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "render" -> {
                    val posUs = args[0] as Long
                    val elapsedUs = args[1] as Long
                    recordedCalls.add(posUs to elapsedUs)
                    null
                }
                "getName" -> "FakeTextRenderer"
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "FakeTextRendererProxy"
                else -> defaultValueFor(method.returnType)
            }
        } as Renderer

        var currentOffsetUs = 0L
        var offsetChangeNotifications = 0
        val renderer = SubtitleOffsetRenderer(
            delegate = fakeDelegate,
            offsetUsProvider = { currentOffsetUs },
            onOffsetChanged = { offsetChangeNotifications += 1 }
        )

        renderer.render(5_000_000L, 123_456L)
        assertEquals(0, offsetChangeNotifications)
        assertEquals(5_000_000L to 123_456L, recordedCalls.last())

        // Offset changed to +1.5s (subtitles later -> shift render time earlier by 1.5s)
        currentOffsetUs = 1_500_000L
        renderer.render(5_000_000L, 200_000L)
        assertEquals(1, offsetChangeNotifications)
        assertEquals(3_500_000L to 200_000L, recordedCalls.last())

        // Same offset should not re-trigger notification
        renderer.render(1_000_000L, 250_000L)
        assertEquals(1, offsetChangeNotifications)
        assertEquals(0L to 250_000L, recordedCalls.last())

        // C.TIME_UNSET must pass through unchanged
        renderer.render(C.TIME_UNSET, 300_000L)
        assertEquals(1, offsetChangeNotifications)
        assertEquals(C.TIME_UNSET to 300_000L, recordedCalls.last())

        // Offset changed to -2.0s (subtitles earlier -> shift render time later by 2.0s)
        currentOffsetUs = -2_000_000L
        renderer.render(4_000_000L, 350_000L)
        assertEquals(2, offsetChangeNotifications)
        assertEquals(6_000_000L to 350_000L, recordedCalls.last())
    }

    private fun defaultValueFor(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }
}
