#ifndef FROST_INTRO_DECODE_H
#define FROST_INTRO_DECODE_H
#include "intro_packed.h"

/* Boot-only decoder of the trusted, compiled-in stream from pack_intro.py.
 * Each frame starts on a byte boundary with a cleared predictor. No previous
 * frame, heap, persistent RAM, or extra full-size framebuffer is needed. */
typedef struct {
    const uint8_t *src;
    unsigned bits;
    uint8_t above[INTRO_W];
} IntroDecoder;

/* The caller supplies a frame number in [0, INTRO_FRAMES), then requests
 * exactly INTRO_H rows. Every call writes INTRO_W big-endian RGB565 pixels. */
static void intro_begin(IntroDecoder *d, unsigned frame)
{
    d->src = intro_bits + intro_offset[frame];
    d->bits = 1u;
    for (unsigned x = 0; x < INTRO_W; ++x) d->above[x] = 0;
}

#if defined(__nds32__) && defined(__GNUC__)
__attribute__((optimize("O2")))
#endif
static void intro_row(IntroDecoder *d, uint8_t *row_out)
{
    const uint8_t *src = d->src;
    unsigned bits = d->bits, left = 0, upper_left = 0;
    for (unsigned x = 0; x < INTRO_W; ++x) {
        unsigned up = d->above[x], pred = left == upper_left ? up : left;
        unsigned base = intro_base[2u * pred + (left == up)];
        unsigned node = 0;
        /* A high marker bit travels through the byte with its payload. */
        do {
            if (bits == 1u) bits = 256u | *src++;
            node = intro_nodes[base + 2u * node + (bits & 1u)];
            bits >>= 1;
        } while (node < 128u);
        unsigned index = node == 255u ? (left == upper_left ? left : up) : node - 128u;
        uint16_t color = intro_palette[index];
        d->above[x] = (uint8_t)index;
        upper_left = up;
        left = index;
        row_out[2u*x] = (uint8_t)(color >> 8);
        row_out[2u*x + 1u] = (uint8_t)color;
    }
    d->bits = bits;
    d->src = src;
}
#endif
