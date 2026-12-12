package com.shilapi.xcertplay.airplay

import com.shilapi.xcertplay.compat.LegacyNative
import org.bouncycastle.crypto.Digest
import org.bouncycastle.crypto.InvalidCipherTextException
import org.bouncycastle.crypto.digests.SHA512Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.SecureRandom

/** Native-first (RFC 8439 C) with BouncyCastle fallback primitives for CarPlay. */
object AirPlayCrypto {
    private const val MAC_BITS = 128
    private const val TAG_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val LABEL_SIZE = 8
    private val random = SecureRandom()
    // Reuse BouncyCastle cipher instances per thread when native JNI is absent (e.g. JVM tests).
    private val bcCipher = object : ThreadLocal<ChaCha20Poly1305>() {
        override fun initialValue(): ChaCha20Poly1305 = ChaCha20Poly1305()
    }

    val chachaImplementation: String
        get() = LegacyNative.backendName()

    data class X25519KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)
    data class Ed25519KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

    fun x25519Generate(): X25519KeyPair {
        val privateKey = X25519PrivateKeyParameters(random)
        return X25519KeyPair(privateKey.encoded, privateKey.generatePublicKey().encoded)
    }

    fun x25519Shared(privateKeyRaw: ByteArray, peerPublicKeyRaw: ByteArray): ByteArray {
        val privateKey = X25519PrivateKeyParameters(privateKeyRaw, 0)
        val peerPublicKey = X25519PublicKeyParameters(peerPublicKeyRaw, 0)
        val shared = ByteArray(X25519PrivateKeyParameters.SECRET_SIZE)
        privateKey.generateSecret(peerPublicKey, shared, 0)
        return shared
    }

    fun ed25519Generate(): Ed25519KeyPair {
        val privateKey = Ed25519PrivateKeyParameters(random)
        return Ed25519KeyPair(privateKey.encoded, privateKey.generatePublicKey().encoded)
    }

    fun ed25519Sign(privateKeyRaw: ByteArray, data: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKeyRaw, 0))
        signer.update(data, 0, data.size)
        return signer.generateSignature()
    }

    fun ed25519Verify(publicKeyRaw: ByteArray, data: ByteArray, signature: ByteArray): Boolean = try {
        val signer = Ed25519Signer()
        signer.init(false, Ed25519PublicKeyParameters(publicKeyRaw, 0))
        signer.update(data, 0, data.size)
        signer.verifySignature(signature)
    } catch (_: Exception) {
        false
    }

    fun hkdfSha512(
        inputKeyMaterial: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = 32,
    ): ByteArray {
        val generator = HKDFBytesGenerator(SHA512Digest())
        generator.init(HKDFParameters(inputKeyMaterial, salt, info))
        val output = ByteArray(length)
        generator.generateBytes(output, 0, length)
        return output
    }

    fun sha512(vararg parts: ByteArray): ByteArray = digest(SHA512Digest(), parts)

    fun chachaSeal(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray {
        if (LegacyNative.isAvailable() && key.size == 32 && nonce.size == NONCE_SIZE) {
            val output = ByteArray(plaintext.size + TAG_SIZE)
            val rc = LegacyNative.chacha20Poly1305Seal(
                key, nonce, plaintext, 0, plaintext.size, aad, 0, aad.size, output, 0,
            )
            if (rc == 0) return output
        }
        val cipher = bcCipher.get()!!
        cipher.init(true, AEADParameters(KeyParameter(key), MAC_BITS, nonce, aad))
        val output = ByteArray(cipher.getOutputSize(plaintext.size))
        val length = cipher.processBytes(plaintext, 0, plaintext.size, output, 0)
        cipher.doFinal(output, length)
        return output
    }

    fun chachaOpen(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        aad: ByteArray = ByteArray(0),
    ): ByteArray = chachaOpenSlice(
        key = key,
        nonce = nonce,
        ciphertextAndTag = ciphertextAndTag,
        ctOffset = 0,
        ctLength = ciphertextAndTag.size,
        aad = aad,
        aadOffset = 0,
        aadLength = aad.size,
    )

    /**
     * Zero-slice-copy ChaCha20-Poly1305 decryption, writing directly into [output] at [outputOffset]
     * when supplied (otherwise allocating a fresh array of `ctLength - 16`).
     */
    fun chachaOpenSlice(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextAndTag: ByteArray,
        ctOffset: Int,
        ctLength: Int,
        aad: ByteArray,
        aadOffset: Int,
        aadLength: Int,
        output: ByteArray? = null,
        outputOffset: Int = 0,
    ): ByteArray {
        if (ctLength < TAG_SIZE) throw InvalidCipherTextException("data too short")
        val ptLen = ctLength - TAG_SIZE
        if (LegacyNative.isAvailable() && key.size == 32 && nonce.size == NONCE_SIZE) {
            val dest = output ?: ByteArray(ptLen)
            val rc = LegacyNative.chacha20Poly1305Open(
                key, nonce, ciphertextAndTag, ctOffset, ctLength, aad, aadOffset, aadLength, dest, outputOffset,
            )
            if (rc == 0) return dest
            if (rc == -1) throw InvalidCipherTextException("mac check in ChaCha20Poly1305 failed")
        }
        val cipher = bcCipher.get()!!
        val aadSlice = if (aadOffset == 0 && aadLength == aad.size) aad else aad.copyOfRange(aadOffset, aadOffset + aadLength)
        cipher.init(false, AEADParameters(KeyParameter(key), MAC_BITS, nonce, aadSlice))
        val dest = output ?: ByteArray(ptLen)
        val processed = cipher.processBytes(ciphertextAndTag, ctOffset, ctLength, dest, outputOffset)
        cipher.doFinal(dest, outputOffset + processed)
        return dest
    }

    /**
     * In-place ChaCha20-Poly1305 decryption overwriting `[offset .. offset + sealedLength - 16)`.
     * Returns the plaintext length (`sealedLength - 16`), or throws [InvalidCipherTextException]
     * if MAC verification fails (leaving the ciphertext intact on native paths).
     */
    fun chachaOpenInPlace(
        key: ByteArray,
        nonce: ByteArray,
        buffer: ByteArray,
        offset: Int = 0,
        sealedLength: Int = buffer.size - offset,
        aad: ByteArray = EMPTY_BYTES,
        aadOffset: Int = 0,
        aadLength: Int = aad.size,
    ): Int {
        if (sealedLength < TAG_SIZE) throw InvalidCipherTextException("data too short")
        val ptLen = sealedLength - TAG_SIZE
        if (LegacyNative.isAvailable() && key.size == 32 && nonce.size == NONCE_SIZE) {
            val rc = LegacyNative.chacha20Poly1305Open(
                key, nonce, buffer, offset, sealedLength, aad, aadOffset, aadLength, buffer, offset,
            )
            if (rc == 0) return ptLen
            if (rc == -1) throw InvalidCipherTextException("mac check in ChaCha20Poly1305 failed")
        }
        val cipher = bcCipher.get()!!
        val aadSlice = if (aadOffset == 0 && aadLength == aad.size) aad else aad.copyOfRange(aadOffset, aadOffset + aadLength)
        cipher.init(false, AEADParameters(KeyParameter(key), MAC_BITS, nonce, aadSlice))
        val tmp = ByteArray(ptLen)
        val processed = cipher.processBytes(buffer, offset, sealedLength, tmp, 0)
        cipher.doFinal(tmp, processed)
        tmp.copyInto(buffer, destinationOffset = offset, startIndex = 0, endIndex = ptLen)
        return ptLen
    }

    /** Writes a 12-byte nonce (4 zero bytes + 8-byte LE counter) into [out] without allocating. */
    fun writeNonce64(counter: Long, out: ByteArray) {
        out[0] = 0
        out[1] = 0
        out[2] = 0
        out[3] = 0
        var value = counter
        for (index in 4 until NONCE_SIZE) {
            out[index] = value.toByte()
            value = value ushr 8
        }
    }

    /** 12-byte nonce: four zero bytes followed by an eight-byte little-endian counter. */
    fun nonce64(counter: Long): ByteArray = ByteArray(NONCE_SIZE).also { writeNonce64(counter, it) }

    private val EMPTY_BYTES = ByteArray(0)

    /** 12-byte nonce from an eight-byte ASCII label placed after four zero bytes. */
    fun nonceLabel(label: String): ByteArray {
        val nonce = ByteArray(NONCE_SIZE)
        val ascii = label.asciiBytes()
        ascii.copyInto(nonce, 4, 0, minOf(ascii.size, LABEL_SIZE))
        return nonce
    }

    private fun digest(digest: Digest, parts: Array<out ByteArray>): ByteArray {
        for (part in parts) digest.update(part, 0, part.size)
        val output = ByteArray(digest.digestSize)
        digest.doFinal(output, 0)
        return output
    }
}
