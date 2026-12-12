#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdint.h>
#include <string.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <unistd.h>

/* Linux UAPI <linux/tcp.h> constants (safe across all Android NDK API levels). */
#ifndef TCP_KEEPIDLE
#define TCP_KEEPIDLE 4
#endif
#ifndef TCP_KEEPINTVL
#define TCP_KEEPINTVL 5
#endif
#ifndef TCP_KEEPCNT
#define TCP_KEEPCNT 6
#endif
#ifndef TCP_USER_TIMEOUT
#define TCP_USER_TIMEOUT 18
#endif

/* ---- Runtime NEON capability detection (API 18 safe, no getauxval dependency) --------- */

#ifdef LEGACY_FAST_HAVE_ARM_NEON
extern size_t legacy_fast_chacha20_xor_neon(
    uint32_t state[16],
    const uint8_t *in,
    uint8_t *out,
    size_t len
);

static pthread_once_t g_neon_once = PTHREAD_ONCE_INIT;
static int g_has_neon = 0;

static void detect_neon_once(void) {
    int fd = open("/proc/self/auxv", O_RDONLY);
    if (fd < 0) {
        g_has_neon = 0;
        return;
    }
    unsigned long pair[2];
    while (read(fd, pair, sizeof(pair)) == (ssize_t) sizeof(pair)) {
        if (pair[0] == 0UL) break; /* AT_NULL */
        if (pair[0] == 16UL) {     /* AT_HWCAP */
            /* ARM HWCAP_NEON = (1 << 12) = 4096 */
            if ((pair[1] & (1UL << 12)) != 0UL) {
                g_has_neon = 1;
            }
            break;
        }
    }
    close(fd);
}

static inline int has_arm_neon(void) {
    pthread_once(&g_neon_once, detect_neon_once);
    return g_has_neon;
}
#endif

/* ---- RFC 8439 ChaCha20 ---------------------------------------------------------------- */

static inline uint32_t load32_le(const uint8_t *p) {
    return ((uint32_t) p[0]) |
           ((uint32_t) p[1] << 8) |
           ((uint32_t) p[2] << 16) |
           ((uint32_t) p[3] << 24);
}

static inline void store32_le(uint8_t *p, uint32_t v) {
    p[0] = (uint8_t) (v & 0xffu);
    p[1] = (uint8_t) ((v >> 8) & 0xffu);
    p[2] = (uint8_t) ((v >> 16) & 0xffu);
    p[3] = (uint8_t) ((v >> 24) & 0xffu);
}

static inline void store64_le(uint8_t *p, uint64_t v) {
    store32_le(p, (uint32_t) (v & 0xffffffffu));
    store32_le(p + 4, (uint32_t) (v >> 32));
}

static inline uint32_t rotl32(uint32_t v, int n) {
    return (v << n) | (v >> (32 - n));
}

#define QUARTERROUND(a, b, c, d) \
    do {                         \
        a += b; d = rotl32(d ^ a, 16); \
        c += d; b = rotl32(b ^ c, 12); \
        a += b; d = rotl32(d ^ a, 8);  \
        c += d; b = rotl32(b ^ c, 7);  \
    } while (0)

static void chacha20_block(const uint32_t state[16], uint8_t out[64]) {
    uint32_t x0 = state[0], x1 = state[1], x2 = state[2], x3 = state[3];
    uint32_t x4 = state[4], x5 = state[5], x6 = state[6], x7 = state[7];
    uint32_t x8 = state[8], x9 = state[9], x10 = state[10], x11 = state[11];
    uint32_t x12 = state[12], x13 = state[13], x14 = state[14], x15 = state[15];

    for (int i = 0; i < 10; i++) {
        QUARTERROUND(x0, x4, x8, x12);
        QUARTERROUND(x1, x5, x9, x13);
        QUARTERROUND(x2, x6, x10, x14);
        QUARTERROUND(x3, x7, x11, x15);
        QUARTERROUND(x0, x5, x10, x15);
        QUARTERROUND(x1, x6, x11, x12);
        QUARTERROUND(x2, x7, x8, x13);
        QUARTERROUND(x3, x4, x9, x14);
    }

    store32_le(out + 0, x0 + state[0]);
    store32_le(out + 4, x1 + state[1]);
    store32_le(out + 8, x2 + state[2]);
    store32_le(out + 12, x3 + state[3]);
    store32_le(out + 16, x4 + state[4]);
    store32_le(out + 20, x5 + state[5]);
    store32_le(out + 24, x6 + state[6]);
    store32_le(out + 28, x7 + state[7]);
    store32_le(out + 32, x8 + state[8]);
    store32_le(out + 36, x9 + state[9]);
    store32_le(out + 40, x10 + state[10]);
    store32_le(out + 44, x11 + state[11]);
    store32_le(out + 48, x12 + state[12]);
    store32_le(out + 52, x13 + state[13]);
    store32_le(out + 56, x14 + state[14]);
    store32_le(out + 60, x15 + state[15]);
}

static void chacha20_init(uint32_t state[16], const uint8_t key[32], const uint8_t nonce[12], uint32_t counter) {
    state[0] = 0x61707865u;
    state[1] = 0x3320646eu;
    state[2] = 0x79622d32u;
    state[3] = 0x6b206574u;
    for (int i = 0; i < 8; i++) {
        state[4 + i] = load32_le(key + i * 4);
    }
    state[12] = counter;
    state[13] = load32_le(nonce + 0);
    state[14] = load32_le(nonce + 4);
    state[15] = load32_le(nonce + 8);
}

static void chacha20_xor(
    const uint8_t key[32],
    const uint8_t nonce[12],
    uint32_t counter,
    const uint8_t *in,
    uint8_t *out,
    size_t len
) {
    uint32_t state[16];
    uint8_t block[64];
    chacha20_init(state, key, nonce, counter);

    size_t offset = 0;
#ifdef LEGACY_FAST_HAVE_ARM_NEON
    if (len >= 256u && has_arm_neon()) {
        offset = legacy_fast_chacha20_xor_neon(state, in, out, len);
    }
#endif
    while (offset + 64u <= len) {
        chacha20_block(state, block);
        state[12]++;
        const uint8_t *src = in + offset;
        uint8_t *dst = out + offset;
        for (size_t i = 0; i < 64u; i += 4u) {
            uint32_t w = load32_le(src + i) ^ load32_le(block + i);
            store32_le(dst + i, w);
        }
        offset += 64u;
    }
    if (offset < len) {
        chacha20_block(state, block);
        size_t rem = len - offset;
        for (size_t i = 0; i < rem; i++) {
            out[offset + i] = in[offset + i] ^ block[i];
        }
    }
}

/* ---- RFC 8439 Poly1305 (Donna 5x26-bit limbs, 32-bit ARM safe) ------------------------ */

typedef struct {
    uint32_t r[5];
    uint32_t h[5];
    uint32_t pad[4];
    uint8_t buf[16];
    size_t leftover;
} poly1305_ctx;

static void poly1305_init(poly1305_ctx *st, const uint8_t key[32]) {
    st->r[0] = (load32_le(key + 0)) & 0x3ffffffu;
    st->r[1] = (load32_le(key + 3) >> 2) & 0x3ffff03u;
    st->r[2] = (load32_le(key + 6) >> 4) & 0x3ffc0ffu;
    st->r[3] = (load32_le(key + 9) >> 6) & 0x3f03fffu;
    st->r[4] = (load32_le(key + 12) >> 8) & 0x00fffffu;

    st->h[0] = 0;
    st->h[1] = 0;
    st->h[2] = 0;
    st->h[3] = 0;
    st->h[4] = 0;

    st->pad[0] = load32_le(key + 16);
    st->pad[1] = load32_le(key + 20);
    st->pad[2] = load32_le(key + 24);
    st->pad[3] = load32_le(key + 28);
    st->leftover = 0;
}

static void poly1305_blocks(poly1305_ctx *st, const uint8_t *m, size_t bytes, int is_final) {
    const uint32_t hibit = is_final ? 0u : (1u << 24);
    uint32_t r0 = st->r[0], r1 = st->r[1], r2 = st->r[2], r3 = st->r[3], r4 = st->r[4];
    uint32_t s1 = r1 * 5, s2 = r2 * 5, s3 = r3 * 5, s4 = r4 * 5;
    uint32_t h0 = st->h[0], h1 = st->h[1], h2 = st->h[2], h3 = st->h[3], h4 = st->h[4];

    while (bytes >= 16) {
        h0 += (load32_le(m + 0)) & 0x3ffffffu;
        h1 += (load32_le(m + 3) >> 2) & 0x3ffffffu;
        h2 += (load32_le(m + 6) >> 4) & 0x3ffffffu;
        h3 += (load32_le(m + 9) >> 6) & 0x3ffffffu;
        h4 += (load32_le(m + 12) >> 8) | hibit;

        uint64_t d0 = ((uint64_t) h0 * r0) + ((uint64_t) h1 * s4) + ((uint64_t) h2 * s3) + ((uint64_t) h3 * s2) + ((uint64_t) h4 * s1);
        uint64_t d1 = ((uint64_t) h0 * r1) + ((uint64_t) h1 * r0) + ((uint64_t) h2 * s4) + ((uint64_t) h3 * s3) + ((uint64_t) h4 * s2);
        uint64_t d2 = ((uint64_t) h0 * r2) + ((uint64_t) h1 * r1) + ((uint64_t) h2 * r0) + ((uint64_t) h3 * s4) + ((uint64_t) h4 * s3);
        uint64_t d3 = ((uint64_t) h0 * r3) + ((uint64_t) h1 * r2) + ((uint64_t) h2 * r1) + ((uint64_t) h3 * r0) + ((uint64_t) h4 * s4);
        uint64_t d4 = ((uint64_t) h0 * r4) + ((uint64_t) h1 * r3) + ((uint64_t) h2 * r2) + ((uint64_t) h3 * r1) + ((uint64_t) h4 * r0);

        uint32_t c;
        c = (uint32_t) (d0 >> 26); h0 = (uint32_t) d0 & 0x3ffffffu;
        d1 += c; c = (uint32_t) (d1 >> 26); h1 = (uint32_t) d1 & 0x3ffffffu;
        d2 += c; c = (uint32_t) (d2 >> 26); h2 = (uint32_t) d2 & 0x3ffffffu;
        d3 += c; c = (uint32_t) (d3 >> 26); h3 = (uint32_t) d3 & 0x3ffffffu;
        d4 += c; c = (uint32_t) (d4 >> 26); h4 = (uint32_t) d4 & 0x3ffffffu;
        h0 += c * 5; c = (h0 >> 26); h0 &= 0x3ffffffu;
        h1 += c;

        m += 16;
        bytes -= 16;
    }

    st->h[0] = h0;
    st->h[1] = h1;
    st->h[2] = h2;
    st->h[3] = h3;
    st->h[4] = h4;
}

static void poly1305_update(poly1305_ctx *st, const uint8_t *m, size_t bytes) {
    if (st->leftover > 0) {
        size_t want = 16 - st->leftover;
        if (want > bytes) want = bytes;
        memcpy(st->buf + st->leftover, m, want);
        bytes -= want;
        m += want;
        st->leftover += want;
        if (st->leftover < 16) return;
        poly1305_blocks(st, st->buf, 16, 0);
        st->leftover = 0;
    }
    if (bytes >= 16) {
        size_t want = bytes & ~((size_t) 15);
        poly1305_blocks(st, m, want, 0);
        m += want;
        bytes -= want;
    }
    if (bytes > 0) {
        memcpy(st->buf, m, bytes);
        st->leftover = bytes;
    }
}

static void poly1305_pad16(poly1305_ctx *st, size_t len) {
    size_t rem = len & 15u;
    if (rem != 0) {
        static const uint8_t zeros[16] = {0};
        poly1305_update(st, zeros, 16 - rem);
    }
}

static void poly1305_finish(poly1305_ctx *st, uint8_t mac[16]) {
    if (st->leftover > 0) {
        size_t i = st->leftover;
        st->buf[i++] = 1;
        while (i < 16) st->buf[i++] = 0;
        poly1305_blocks(st, st->buf, 16, 1);
    }

    uint32_t h0 = st->h[0], h1 = st->h[1], h2 = st->h[2], h3 = st->h[3], h4 = st->h[4];
    uint32_t c;
    c = h1 >> 26; h1 &= 0x3ffffffu;
    h2 += c; c = h2 >> 26; h2 &= 0x3ffffffu;
    h3 += c; c = h3 >> 26; h3 &= 0x3ffffffu;
    h4 += c; c = h4 >> 26; h4 &= 0x3ffffffu;
    h0 += c * 5; c = h0 >> 26; h0 &= 0x3ffffffu;
    h1 += c;

    uint32_t g0 = h0 + 5; c = g0 >> 26; g0 &= 0x3ffffffu;
    uint32_t g1 = h1 + c; c = g1 >> 26; g1 &= 0x3ffffffu;
    uint32_t g2 = h2 + c; c = g2 >> 26; g2 &= 0x3ffffffu;
    uint32_t g3 = h3 + c; c = g3 >> 26; g3 &= 0x3ffffffu;
    uint32_t g4 = h4 + c - (1u << 26);

    uint32_t mask = (g4 >> 31) - 1u;
    g0 &= mask; g1 &= mask; g2 &= mask; g3 &= mask; g4 &= mask;
    mask = ~mask;
    h0 = (h0 & mask) | g0;
    h1 = (h1 & mask) | g1;
    h2 = (h2 & mask) | g2;
    h3 = (h3 & mask) | g3;
    h4 = (h4 & mask) | g4;

    h0 = (h0 | (h1 << 26)) & 0xffffffffu;
    h1 = ((h1 >> 6) | (h2 << 20)) & 0xffffffffu;
    h2 = ((h2 >> 12) | (h3 << 14)) & 0xffffffffu;
    h3 = ((h3 >> 18) | (h4 << 8)) & 0xffffffffu;

    uint64_t f;
    f = (uint64_t) h0 + st->pad[0]; h0 = (uint32_t) f;
    f = (uint64_t) h1 + st->pad[1] + (f >> 32); h1 = (uint32_t) f;
    f = (uint64_t) h2 + st->pad[2] + (f >> 32); h2 = (uint32_t) f;
    f = (uint64_t) h3 + st->pad[3] + (f >> 32); h3 = (uint32_t) f;

    store32_le(mac + 0, h0);
    store32_le(mac + 4, h1);
    store32_le(mac + 8, h2);
    store32_le(mac + 12, h3);
}

static void aead_compute_tag(
    const uint8_t key[32],
    const uint8_t nonce[12],
    const uint8_t *aad,
    size_t aad_len,
    const uint8_t *ct,
    size_t ct_len,
    uint8_t tag[16]
) {
    uint32_t state[16];
    uint8_t poly_key[64];
    chacha20_init(state, key, nonce, 0);
    chacha20_block(state, poly_key);

    poly1305_ctx st;
    poly1305_init(&st, poly_key);
    if (aad_len > 0) {
        poly1305_update(&st, aad, aad_len);
        poly1305_pad16(&st, aad_len);
    }
    if (ct_len > 0) {
        poly1305_update(&st, ct, ct_len);
        poly1305_pad16(&st, ct_len);
    }
    uint8_t lens[16];
    store64_le(lens, (uint64_t) aad_len);
    store64_le(lens + 8, (uint64_t) ct_len);
    poly1305_update(&st, lens, 16);
    poly1305_finish(&st, tag);
}

/* ---- JNI exports ---------------------------------------------------------------------- */

#define STACK_AAD_LIMIT 256

JNIEXPORT jstring JNICALL Java_com_shilapi_xcertplay_compat_LegacyNative_cryptoBackendName(
    JNIEnv *env,
    jclass clazz
) {
    (void) clazz;
#ifdef LEGACY_FAST_HAVE_ARM_NEON
    return (*env)->NewStringUTF(env, has_arm_neon() ? "jni-chacha20-neon" : "jni-chacha20-arm");
#else
    return (*env)->NewStringUTF(env, "jni-chacha20-c");
#endif
}

JNIEXPORT jint JNICALL Java_com_shilapi_xcertplay_compat_LegacyNative_chacha20Poly1305Open(
    JNIEnv *env,
    jclass clazz,
    jbyteArray jkey,
    jbyteArray jnonce,
    jbyteArray jct,
    jint ctOff,
    jint ctLen,
    jbyteArray jaad,
    jint aadOff,
    jint aadLen,
    jbyteArray jout,
    jint outOff
) {
    (void) clazz;
    if (!jkey || !jnonce || !jct || !jout) return -EINVAL;
    if (ctOff < 0 || ctLen < 16 || aadOff < 0 || aadLen < 0 || outOff < 0) return -EINVAL;

    jsize key_len = (*env)->GetArrayLength(env, jkey);
    jsize nonce_len = (*env)->GetArrayLength(env, jnonce);
    jsize ct_arr_len = (*env)->GetArrayLength(env, jct);
    jsize out_arr_len = (*env)->GetArrayLength(env, jout);
    if (key_len != 32 || nonce_len != 12) return -EINVAL;
    if (ctOff > ct_arr_len || ctLen > ct_arr_len - ctOff) return -EINVAL;
    jint pt_len = ctLen - 16;
    if (outOff > out_arr_len || pt_len > out_arr_len - outOff) return -EINVAL;

    jsize aad_arr_len = jaad ? (*env)->GetArrayLength(env, jaad) : 0;
    if (aadLen > 0 && (!jaad || aadOff > aad_arr_len || aadLen > aad_arr_len - aadOff)) return -EINVAL;

    uint8_t key[32];
    uint8_t nonce[12];
    (*env)->GetByteArrayRegion(env, jkey, 0, 32, (jbyte *) key);
    (*env)->GetByteArrayRegion(env, jnonce, 0, 12, (jbyte *) nonce);

    /* Copy typical small AAD (2B control / 8B audio / 128B video) on stack to avoid extra JNI pin. */
    uint8_t stack_aad[STACK_AAD_LIMIT];
    jbyte *aad_ptr = NULL;
    const uint8_t *aad = NULL;
    if (aadLen > 0) {
        if (aadLen <= STACK_AAD_LIMIT) {
            (*env)->GetByteArrayRegion(env, jaad, aadOff, aadLen, (jbyte *) stack_aad);
            aad = stack_aad;
        } else {
            aad_ptr = (*env)->GetByteArrayElements(env, jaad, NULL);
            if (!aad_ptr) return -ENOMEM;
            aad = (const uint8_t *) (aad_ptr + aadOff);
        }
    }

    const int in_place = ((*env)->IsSameObject(env, jct, jout) == JNI_TRUE) && (ctOff == outOff);
    jint result = 0;

    if (in_place) {
        jbyte *buf_ptr = (*env)->GetByteArrayElements(env, jct, NULL);
        if (!buf_ptr) {
            if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
            return -ENOMEM;
        }
        uint8_t *buf = (uint8_t *) (buf_ptr + ctOff);
        uint8_t expected_tag[16];
        aead_compute_tag(key, nonce, aad, (size_t) aadLen, buf, (size_t) pt_len, expected_tag);

        uint8_t diff = 0;
        const uint8_t *actual_tag = buf + pt_len;
        for (int i = 0; i < 16; i++) {
            diff |= expected_tag[i] ^ actual_tag[i];
        }
        if (diff != 0) {
            (*env)->ReleaseByteArrayElements(env, jct, buf_ptr, JNI_ABORT);
            result = -1; /* AEAD tag mismatch */
        } else {
            if (pt_len > 0) {
                chacha20_xor(key, nonce, 1, buf, buf, (size_t) pt_len);
            }
            (*env)->ReleaseByteArrayElements(env, jct, buf_ptr, 0);
        }
    } else if (ctLen <= 4096 && aad_ptr == NULL) {
        /* Short out-of-place packets (audio/control): use critical pointers to avoid Dalvik copies. */
        jbyte *ct_ptr = (jbyte *) (*env)->GetPrimitiveArrayCritical(env, jct, NULL);
        if (!ct_ptr) return -ENOMEM;
        jbyte *out_ptr = (pt_len > 0) ? (jbyte *) (*env)->GetPrimitiveArrayCritical(env, jout, NULL) : NULL;
        if (pt_len > 0 && !out_ptr) {
            (*env)->ReleasePrimitiveArrayCritical(env, jct, ct_ptr, JNI_ABORT);
            return -ENOMEM;
        }
        const uint8_t *ct = (const uint8_t *) (ct_ptr + ctOff);
        uint8_t expected_tag[16];
        aead_compute_tag(key, nonce, aad, (size_t) aadLen, ct, (size_t) pt_len, expected_tag);

        uint8_t diff = 0;
        const uint8_t *actual_tag = ct + pt_len;
        for (int i = 0; i < 16; i++) {
            diff |= expected_tag[i] ^ actual_tag[i];
        }
        if (diff != 0) {
            result = -1;
            if (out_ptr) (*env)->ReleasePrimitiveArrayCritical(env, jout, out_ptr, JNI_ABORT);
        } else {
            if (pt_len > 0) {
                chacha20_xor(key, nonce, 1, ct, (uint8_t *) (out_ptr + outOff), (size_t) pt_len);
                (*env)->ReleasePrimitiveArrayCritical(env, jout, out_ptr, 0);
            }
        }
        (*env)->ReleasePrimitiveArrayCritical(env, jct, ct_ptr, JNI_ABORT);
    } else {
        jbyte *ct_ptr = (*env)->GetByteArrayElements(env, jct, NULL);
        if (!ct_ptr) {
            if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
            return -ENOMEM;
        }
        const uint8_t *ct = (const uint8_t *) (ct_ptr + ctOff);
        uint8_t expected_tag[16];
        aead_compute_tag(key, nonce, aad, (size_t) aadLen, ct, (size_t) pt_len, expected_tag);

        uint8_t diff = 0;
        const uint8_t *actual_tag = ct + pt_len;
        for (int i = 0; i < 16; i++) {
            diff |= expected_tag[i] ^ actual_tag[i];
        }
        if (diff != 0) {
            result = -1; /* AEAD tag mismatch */
        } else if (pt_len > 0) {
            jbyte *out_ptr = (*env)->GetByteArrayElements(env, jout, NULL);
            if (!out_ptr) {
                result = -ENOMEM;
            } else {
                chacha20_xor(key, nonce, 1, ct, (uint8_t *) (out_ptr + outOff), (size_t) pt_len);
                (*env)->ReleaseByteArrayElements(env, jout, out_ptr, 0);
            }
        }
        (*env)->ReleaseByteArrayElements(env, jct, ct_ptr, JNI_ABORT);
    }

    if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
    return result;
}

JNIEXPORT jint JNICALL Java_com_shilapi_xcertplay_compat_LegacyNative_chacha20Poly1305Seal(
    JNIEnv *env,
    jclass clazz,
    jbyteArray jkey,
    jbyteArray jnonce,
    jbyteArray jpt,
    jint ptOff,
    jint ptLen,
    jbyteArray jaad,
    jint aadOff,
    jint aadLen,
    jbyteArray jout,
    jint outOff
) {
    (void) clazz;
    if (!jkey || !jnonce || !jpt || !jout) return -EINVAL;
    if (ptOff < 0 || ptLen < 0 || aadOff < 0 || aadLen < 0 || outOff < 0) return -EINVAL;

    jsize key_len = (*env)->GetArrayLength(env, jkey);
    jsize nonce_len = (*env)->GetArrayLength(env, jnonce);
    jsize pt_arr_len = (*env)->GetArrayLength(env, jpt);
    jsize out_arr_len = (*env)->GetArrayLength(env, jout);
    if (key_len != 32 || nonce_len != 12) return -EINVAL;
    if (ptOff > pt_arr_len || ptLen > pt_arr_len - ptOff) return -EINVAL;
    if (outOff > out_arr_len || ptLen + 16 > out_arr_len - outOff) return -EINVAL;

    jsize aad_arr_len = jaad ? (*env)->GetArrayLength(env, jaad) : 0;
    if (aadLen > 0 && (!jaad || aadOff > aad_arr_len || aadLen > aad_arr_len - aadOff)) return -EINVAL;

    uint8_t key[32];
    uint8_t nonce[12];
    (*env)->GetByteArrayRegion(env, jkey, 0, 32, (jbyte *) key);
    (*env)->GetByteArrayRegion(env, jnonce, 0, 12, (jbyte *) nonce);

    uint8_t stack_aad[STACK_AAD_LIMIT];
    jbyte *aad_ptr = NULL;
    const uint8_t *aad = NULL;
    if (aadLen > 0) {
        if (aadLen <= STACK_AAD_LIMIT) {
            (*env)->GetByteArrayRegion(env, jaad, aadOff, aadLen, (jbyte *) stack_aad);
            aad = stack_aad;
        } else {
            aad_ptr = (*env)->GetByteArrayElements(env, jaad, NULL);
            if (!aad_ptr) return -ENOMEM;
            aad = (const uint8_t *) (aad_ptr + aadOff);
        }
    }

    jbyte *pt_ptr = (ptLen > 0) ? (*env)->GetByteArrayElements(env, jpt, NULL) : NULL;
    if (ptLen > 0 && !pt_ptr) {
        if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
        return -ENOMEM;
    }
    jbyte *out_ptr = (*env)->GetByteArrayElements(env, jout, NULL);
    if (!out_ptr) {
        if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
        if (pt_ptr) (*env)->ReleaseByteArrayElements(env, jpt, pt_ptr, JNI_ABORT);
        return -ENOMEM;
    }

    uint8_t *out = (uint8_t *) (out_ptr + outOff);
    if (ptLen > 0) {
        chacha20_xor(key, nonce, 1, (const uint8_t *) (pt_ptr + ptOff), out, (size_t) ptLen);
    }
    aead_compute_tag(key, nonce, aad, (size_t) aadLen, out, (size_t) ptLen, out + ptLen);

    (*env)->ReleaseByteArrayElements(env, jout, out_ptr, 0);
    if (aad_ptr) (*env)->ReleaseByteArrayElements(env, jaad, aad_ptr, JNI_ABORT);
    if (pt_ptr) (*env)->ReleaseByteArrayElements(env, jpt, pt_ptr, JNI_ABORT);
    return 0;
}

/**
 * Configures TCP keepalive and user timeout on an existing socket fd without taking ownership.
 * Returns 0 on success (keepalive tuned; TCP_USER_TIMEOUT is best-effort), or -errno on failure.
 */
JNIEXPORT jint JNICALL Java_com_shilapi_xcertplay_compat_LegacyNative_tuneTcpLiveness(
    JNIEnv *env,
    jclass clazz,
    jint fd,
    jint idleSec,
    jint intvlSec,
    jint count,
    jint userTimeoutMs
) {
    (void) env;
    (void) clazz;
    if (fd < 0) return -EBADF;
    int one = 1;
    if (setsockopt(fd, SOL_SOCKET, SO_KEEPALIVE, &one, sizeof(one)) != 0) return -errno;
    int idle = (int) idleSec;
    int intvl = (int) intvlSec;
    int cnt = (int) count;
    if (setsockopt(fd, IPPROTO_TCP, TCP_KEEPIDLE, &idle, sizeof(idle)) != 0) return -errno;
    if (setsockopt(fd, IPPROTO_TCP, TCP_KEEPINTVL, &intvl, sizeof(intvl)) != 0) return -errno;
    if (setsockopt(fd, IPPROTO_TCP, TCP_KEEPCNT, &cnt, sizeof(cnt)) != 0) return -errno;
    if (userTimeoutMs > 0) {
        unsigned int ut = (unsigned int) userTimeoutMs;
        /* Best-effort: older kernels may lack TCP_USER_TIMEOUT. */
        (void) setsockopt(fd, IPPROTO_TCP, TCP_USER_TIMEOUT, &ut, sizeof(ut));
    }
    return 0;
}
