package com.shilapi.xcertplay.airplay

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenCodecTest {
    @Test
    fun validLengthPrefixesBecomeAnnexBInPlace() {
        val first = byteArrayOf(0x40, 0x01)
        val second = byteArrayOf(0x42, 0x01, 0x02)
        val payload =
            byteArrayOf(0, 0, 0, first.size.toByte()) + first +
                byteArrayOf(0, 0, 0, second.size.toByte()) + second

        val converted = ScreenCodec.lengthPrefixedToAnnexB(payload)

        assertSame(payload, converted)
        assertArrayEquals(
            byteArrayOf(0, 0, 0, 1) + first +
                byteArrayOf(0, 0, 0, 1) + second,
            converted,
        )
    }

    @Test
    fun malformedLengthsLeavePayloadUntouched() {
        val payload = byteArrayOf(0, 0, 0, 5, 0x40, 0x01)
        val original = payload.copyOf()

        assertSame(payload, ScreenCodec.lengthPrefixedToAnnexB(payload))
        assertArrayEquals(original, payload)
    }

    @Test
    fun lengthBoundedConversionWorksInsideOversizedPooledBuffer() {
        val pooled = ByteArray(32) { 0x7f.toByte() }
        byteArrayOf(0, 0, 0, 2, 0x65, 0x11).copyInto(pooled, 0)
        assertSame(pooled, ScreenCodec.lengthPrefixedToAnnexB(pooled, length = 6))
        assertArrayEquals(byteArrayOf(0, 0, 0, 1, 0x65, 0x11), pooled.copyOf(6))
        assertEquals(0x7f.toByte(), pooled[6])
    }
}
