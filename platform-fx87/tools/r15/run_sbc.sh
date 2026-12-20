#!/usr/bin/env bash
# Linux/WSL. Set BP1048_SDK to the MVsB1_Base_SDK directory of SDK 0.1.12.
# Put nds32le-elf-gcc and nds32le-elf-run on PATH. NDS32_RUN can name
# a wrapper for the simulator if a separate 32-bit runtime is required.
# No hardware, firmware image, serial port or radio is accessed.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
bt=$(cd "$here/../../platform/nds32/bt" && pwd)
mw=$(cd "${BP1048_SDK:?Set BP1048_SDK to MVsB1_Base_SDK}/middleware" && pwd)
sim=${NDS32_RUN:-nds32le-elf-run}
cc=${HOST_CC:-cc}
command -v nds32le-elf-gcc >/dev/null
command -v "$sim" >/dev/null
for lib in libsbcenc.a libAudioDecoderLibrary.a; do
    [[ -s "$mw/audio/$lib" ]] || { echo "Missing $mw/audio/$lib" >&2; exit 2; }
done
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
common=(-std=gnu99 -Wall -Werror -I"$bt" -I"$mw/bluetooth/inc"
        -I"$mw/audio/inc" -I"$mw/mv_utils/inc")
target=(-mcpu=d1088-spu -mext-dsp -mext-zol -mcmodel=medium -Os
        -fsingle-precision-constant -ffunction-sections -fdata-sections)
run_iss() {
    "$sim" --memory-region 0x0,0x3000000 --memory-region 0x40000000,0x100000 "$1"
}

# Exercise callback timing, adverse packet boundaries and mixer backpressure.
# Prefer native tests. An Andes-only installation runs the same cases in ISS.
for mode in events mixer; do
    sources=("$bt/r15_a2dp.c" "$here/test_r15_a2dp.c")
    if [[ "$mode" == mixer ]]; then sources+=(-DWITH_PCM "$bt/bt_pcm.c"); fi
    if command -v "$cc" >/dev/null; then
        "$cc" "${common[@]}" -Wextra -O2 "${sources[@]}" -o "$work/$mode"
        "$work/$mode"
    else
        nds32le-elf-gcc "${common[@]}" "${target[@]}" "${sources[@]}" -o "$work/$mode.elf"
        run_iss "$work/$mode.elf"
    fi
done

# Source an actual SBC stream from the SDK encoder. Inject callbacks at
# the A2DP boundary and check the real decoder, rate converter and mixer.
nds32le-elf-gcc "${common[@]}" "${target[@]}" \
    "$here/test_sbc_iss.c" "$bt/r15_a2dp.c" "$bt/bt_pcm.c" "$bt/safe_bits.c" \
    -Wl,--wrap=get_bits25 "$mw/audio/libsbcenc.a" "$mw/audio/libAudioDecoderLibrary.a" \
    -lm -ldsp -o "$work/sbc.elf"
run_iss "$work/sbc.elf" | tee "$work/sbc.log"
grep -qx 'SIM status=0' "$work/sbc.log"
