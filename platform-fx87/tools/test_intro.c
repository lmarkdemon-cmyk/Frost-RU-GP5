/* Host-only test. Point -I at the directory containing R14 intro.h.
 * gcc -std=c99 -O2 -Iplatform/nds32 test_intro.c -o test_intro */
#include <stdint.h>
#include <assert.h>
#include <stdio.h>
#include <string.h>
#include <time.h>

#define intro_palette original_palette
#include "intro.h"
#undef intro_palette
#include "intro_decode.h"

static void check_frame(unsigned f)
{
    IntroDecoder decoder;
    uint8_t row[2 * INTRO_W + 2];
    row[0] = 0x42;
    row[2 * INTRO_W + 1] = 0x78;
    intro_begin(&decoder, f);
    for (unsigned y = 0; y < INTRO_H; ++y) {
        intro_row(&decoder, row + 1);
        assert(row[0] == 0x42 && row[2 * INTRO_W + 1] == 0x78);
        for (unsigned x = 0; x < INTRO_W; ++x) {
            unsigned idx = intro_pixels[(2 * f * INTRO_H + y) * INTRO_W + x];
            uint16_t c = original_palette[idx];
            assert(decoder.above[x] == idx);
            assert(row[1 + 2*x] == (uint8_t)(c >> 8));
            assert(row[2 + 2*x] == (uint8_t)c);
        }
    }
    assert(decoder.src == intro_bits + intro_offset[f+1]);
    assert((decoder.bits & (decoder.bits - 1u)) == 0);
}

int main(void)
{
    assert(INTRO_W == 160 && INTRO_H == 80 && INTRO_FRAMES == 39);
    assert(sizeof original_palette == sizeof intro_palette);
    assert(memcmp(original_palette, intro_palette, sizeof intro_palette) == 0);
    assert(sizeof intro_pixels == INTRO_W * INTRO_H * INTRO_FRAMES * 2);
    assert(intro_offset[INTRO_FRAMES] == sizeof intro_bits);
    clock_t start = clock();
    for (unsigned f = 0; f < INTRO_FRAMES; ++f) check_frame(f);
    clock_t elapsed = clock() - start;
    for (unsigned f = INTRO_FRAMES; f > 0; --f) check_frame(f - 1);
    printf("%u frames, %u palette indices and %u LCD bytes identical, forward and reverse.\n",
           INTRO_FRAMES, (unsigned)sizeof intro_pixels/2, (unsigned)sizeof intro_pixels);
    printf("Host validation, forward pass: %.3f ms/frame. No target timing claim.\n",
           (double)elapsed * 1000. / (CLOCKS_PER_SEC * (double)INTRO_FRAMES));
    return 0;
}
