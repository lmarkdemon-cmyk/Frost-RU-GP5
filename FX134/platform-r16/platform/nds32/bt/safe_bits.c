/* The SDK bit reader performs unaligned word loads. The simulator traps
 * these even with MMU_CTL[23]. Use byte reads for old NDS32 targets. */
#include <stdint.h>
#include "typedefine.h"
uint32_t __wrap_get_bits25(BufferContext *bc, unsigned width)
{
    const uint8_t *src;
    uint32_t bits;
    unsigned at, left;
    if (!width || width > 25u || bc->p < 0 || bc->buffer_len < 0 ||
        bc->buffer_len > bc->buffer_capacity) return 0;
    at = (unsigned)bc->p;
    if (at + width > (unsigned)bc->buffer_len * 8u) return 0;
    bc->p += (int32_t)width;
    left = (unsigned)bc->buffer_len - (at >> 3);
    src = bc->buffer + (at >> 3);
    bits = (uint32_t)src[0] << 24;
    if (left > 1) bits |= (uint32_t)src[1] << 16;
    if (left > 2) bits |= (uint32_t)src[2] << 8;
    if (left > 3) bits |= src[3];
    return (bits << (at & 7u)) >> (32u - width);
}
