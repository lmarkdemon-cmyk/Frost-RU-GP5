#!/usr/bin/env bash
# As for run_sbc.sh, set BP1048_SDK and use an Andes toolchain on PATH.
# This checks synchronous vendor host initialization only. No radio hardware.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
app=$(cd "$here/../../platform/nds32" && pwd)
bt=$app/bt
sdk=$(cd "${BP1048_SDK:?Set BP1048_SDK to MVsB1_Base_SDK}" && pwd)
mw=$sdk/middleware
drv=$sdk/driver/driver
sim=${NDS32_RUN:-nds32le-elf-run}
command -v nds32le-elf-gcc >/dev/null
command -v "$sim" >/dev/null
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
common=(-std=gnu99 -Wall -Werror -DR15_DUAL_BT=1 -DR15_GATT_TEST -DR15_RADIO_TEST
        -I"$app" -I"$app/start" -I"$bt" -I"$mw/bluetooth/inc" -I"$mw/audio/inc"
        -I"$mw/mv_utils/inc" -I"$drv/inc")
target=(-mcpu=d1088-spu -mext-dsp -mext-zol -mcmodel=medium -Os
        -fsingle-precision-constant -ffunction-sections -fdata-sections)
nds32le-elf-gcc "${common[@]}" "${target[@]}" "$here/test_host_iss.c" \
    "$bt/r15_radio.c" "$bt/r15_gatt.c" "$bt/r15_a2dp.c" "$bt/bt_pcm.c" "$bt/safe_bits.c" \
    -Wl,--wrap=Bt_init -Wl,--wrap=SetRfTxPwrMaxLevel -Wl,--wrap=BTStackMemAlloc \
    -Wl,--wrap=BTStackRunInit -Wl,--wrap=get_bits25 -Wl,--gc-sections \
    -Wl,--start-group "$mw/bluetooth/libBtStack_Std.a" "$mw/audio/libAudioDecoderLibrary.a" \
    "$drv/libDriver.a" -lm -ldsp -Wl,--end-group -o "$work/host.elf"
"$sim" --memory-region 0x0,0x3000000 --memory-region 0x40000000,0x100000 \
       --memory-region 0x80000000,0x8000 "$work/host.elf" | tee "$work/host.log"
grep -qx 'host ISS status=0' "$work/host.log"
