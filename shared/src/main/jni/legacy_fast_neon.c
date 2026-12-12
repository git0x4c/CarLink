#include <stddef.h>
#include <stdint.h>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>

static inline uint32x4_t neon_rotl16(uint32x4_t v) {
    return vreinterpretq_u32_u16(vrev32q_u16(vreinterpretq_u16_u32(v)));
}

static inline uint32x4_t neon_rotl12(uint32x4_t v) {
    return vsriq_n_u32(vshlq_n_u32(v, 12), v, 20);
}

static inline uint32x4_t neon_rotl8(uint32x4_t v) {
    return vsriq_n_u32(vshlq_n_u32(v, 8), v, 24);
}

static inline uint32x4_t neon_rotl7(uint32x4_t v) {
    return vsriq_n_u32(vshlq_n_u32(v, 7), v, 25);
}

#define NEON_QUARTERROUND(a, b, c, d)          \
    do {                                       \
        a = vaddq_u32(a, b);                   \
        d = neon_rotl16(veorq_u32(d, a));      \
        c = vaddq_u32(c, d);                   \
        b = neon_rotl12(veorq_u32(b, c));      \
        a = vaddq_u32(a, b);                   \
        d = neon_rotl8(veorq_u32(d, a));       \
        c = vaddq_u32(c, d);                   \
        b = neon_rotl7(veorq_u32(b, c));       \
    } while (0)

/* Transpose four 4-lane vectors (word group g of blocks 0..3) and XOR into 4 block outputs. */
static inline void neon_transpose_xor_group(
    uint32x4_t r0,
    uint32x4_t r1,
    uint32x4_t r2,
    uint32x4_t r3,
    const uint8_t *in,
    uint8_t *out,
    size_t group_byte_offset
) {
    uint32x4x2_t t01 = vtrnq_u32(r0, r1);
    uint32x4x2_t t23 = vtrnq_u32(r2, r3);

    uint8x16_t b0 = vreinterpretq_u8_u32(vcombine_u32(vget_low_u32(t01.val[0]), vget_low_u32(t23.val[0])));
    uint8x16_t b1 = vreinterpretq_u8_u32(vcombine_u32(vget_low_u32(t01.val[1]), vget_low_u32(t23.val[1])));
    uint8x16_t b2 = vreinterpretq_u8_u32(vcombine_u32(vget_high_u32(t01.val[0]), vget_high_u32(t23.val[0])));
    uint8x16_t b3 = vreinterpretq_u8_u32(vcombine_u32(vget_high_u32(t01.val[1]), vget_high_u32(t23.val[1])));

    vst1q_u8(out + 0 * 64 + group_byte_offset, veorq_u8(vld1q_u8(in + 0 * 64 + group_byte_offset), b0));
    vst1q_u8(out + 1 * 64 + group_byte_offset, veorq_u8(vld1q_u8(in + 1 * 64 + group_byte_offset), b1));
    vst1q_u8(out + 2 * 64 + group_byte_offset, veorq_u8(vld1q_u8(in + 2 * 64 + group_byte_offset), b2));
    vst1q_u8(out + 3 * 64 + group_byte_offset, veorq_u8(vld1q_u8(in + 3 * 64 + group_byte_offset), b3));
}

/**
 * Processes as many full 256-byte (4-block) ChaCha20 chunks as fit in `len`.
 * Advances `state[12]` by 4 per chunk and returns the total number of bytes processed.
 * Safe for in-place operation (`in == out`).
 */
size_t legacy_fast_chacha20_xor_neon(
    uint32_t state[16],
    const uint8_t *in,
    uint8_t *out,
    size_t len
) {
    const uint32x4_t s0 = vdupq_n_u32(state[0]);
    const uint32x4_t s1 = vdupq_n_u32(state[1]);
    const uint32x4_t s2 = vdupq_n_u32(state[2]);
    const uint32x4_t s3 = vdupq_n_u32(state[3]);
    const uint32x4_t s4 = vdupq_n_u32(state[4]);
    const uint32x4_t s5 = vdupq_n_u32(state[5]);
    const uint32x4_t s6 = vdupq_n_u32(state[6]);
    const uint32x4_t s7 = vdupq_n_u32(state[7]);
    const uint32x4_t s8 = vdupq_n_u32(state[8]);
    const uint32x4_t s9 = vdupq_n_u32(state[9]);
    const uint32x4_t s10 = vdupq_n_u32(state[10]);
    const uint32x4_t s11 = vdupq_n_u32(state[11]);
    const uint32x4_t s13 = vdupq_n_u32(state[13]);
    const uint32x4_t s14 = vdupq_n_u32(state[14]);
    const uint32x4_t s15 = vdupq_n_u32(state[15]);

    const uint32_t init_ctr[4] = {
        state[12],
        state[12] + 1u,
        state[12] + 2u,
        state[12] + 3u,
    };
    uint32x4_t s12 = vld1q_u32(init_ctr);
    const uint32x4_t four = vdupq_n_u32(4u);

    size_t offset = 0;
    while (offset + 256u <= len) {
        uint32x4_t x0 = s0, x1 = s1, x2 = s2, x3 = s3;
        uint32x4_t x4 = s4, x5 = s5, x6 = s6, x7 = s7;
        uint32x4_t x8 = s8, x9 = s9, x10 = s10, x11 = s11;
        uint32x4_t x12 = s12, x13 = s13, x14 = s14, x15 = s15;

        for (int round = 0; round < 10; round++) {
            NEON_QUARTERROUND(x0, x4, x8, x12);
            NEON_QUARTERROUND(x1, x5, x9, x13);
            NEON_QUARTERROUND(x2, x6, x10, x14);
            NEON_QUARTERROUND(x3, x7, x11, x15);
            NEON_QUARTERROUND(x0, x5, x10, x15);
            NEON_QUARTERROUND(x1, x6, x11, x12);
            NEON_QUARTERROUND(x2, x7, x8, x13);
            NEON_QUARTERROUND(x3, x4, x9, x14);
        }

        x0 = vaddq_u32(x0, s0);
        x1 = vaddq_u32(x1, s1);
        x2 = vaddq_u32(x2, s2);
        x3 = vaddq_u32(x3, s3);
        x4 = vaddq_u32(x4, s4);
        x5 = vaddq_u32(x5, s5);
        x6 = vaddq_u32(x6, s6);
        x7 = vaddq_u32(x7, s7);
        x8 = vaddq_u32(x8, s8);
        x9 = vaddq_u32(x9, s9);
        x10 = vaddq_u32(x10, s10);
        x11 = vaddq_u32(x11, s11);
        x12 = vaddq_u32(x12, s12);
        x13 = vaddq_u32(x13, s13);
        x14 = vaddq_u32(x14, s14);
        x15 = vaddq_u32(x15, s15);

        const uint8_t *cur_in = in + offset;
        uint8_t *cur_out = out + offset;
        neon_transpose_xor_group(x0, x1, x2, x3, cur_in, cur_out, 0u);
        neon_transpose_xor_group(x4, x5, x6, x7, cur_in, cur_out, 16u);
        neon_transpose_xor_group(x8, x9, x10, x11, cur_in, cur_out, 32u);
        neon_transpose_xor_group(x12, x13, x14, x15, cur_in, cur_out, 48u);

        s12 = vaddq_u32(s12, four);
        state[12] += 4u;
        offset += 256u;
    }

    return offset;
}
#endif
