package com.shilapi.xcertplay.airplay

import org.bouncycastle.crypto.InvalidCipherTextException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AirPlayCryptoInPlaceTest {
    @Test
    fun inPlaceDecryptMatchesOutOfPlaceAcrossSizesAndRejectsTamperedTag() {
        val key = ByteArray(32) { (it * 7 + 3).toByte() }
        val aad = ByteArray(128) { (it * 3).toByte() }
        val nonce = ByteArray(12)
        for (size in listOf(0, 1, 15, 64, 255, 256, 257, 1024, 8192)) {
            val plaintext = ByteArray(size) { ((it * 31 + size) and 0xff).toByte() }
            AirPlayCrypto.writeNonce64(size.toLong(), nonce)
            assertArrayEquals(AirPlayCrypto.nonce64(size.toLong()), nonce)

            val sealed = AirPlayCrypto.chachaSeal(key, nonce, plaintext, aad)
            val scratch = ByteArray(sealed.size + 16)
            sealed.copyInto(scratch, destinationOffset = 8)

            val plainLen = AirPlayCrypto.chachaOpenInPlace(
                key = key,
                nonce = nonce,
                buffer = scratch,
                offset = 8,
                sealedLength = sealed.size,
                aad = aad,
                aadOffset = 0,
                aadLength = aad.size,
            )
            assertEquals(size, plainLen)
            assertArrayEquals(plaintext, scratch.copyOfRange(8, 8 + plainLen))

            val tampered = sealed.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0x01).toByte()
            var rejected = false
            try {
                AirPlayCrypto.chachaOpenInPlace(key, nonce, tampered, 0, tampered.size, aad, 0, aad.size)
            } catch (_: InvalidCipherTextException) {
                rejected = true
            }
            assertEquals("tampered tag must fail for size=$size", true, rejected)
        }
    }
}
