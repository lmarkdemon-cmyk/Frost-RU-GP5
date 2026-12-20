#!/usr/bin/env bash
# NDS32 controller only. No USB access, no DSP rebuild.
set -euo pipefail
cd "$(dirname "$0")"
export GP5_FIRMWARE=frost
unset GP5_FIRMWARE_DIR
pins="$PWD/tools/r15/sdk.sha256"
(cd "${BP1048_SDK:?Set BP1048_SDK to MVsB1_Base_SDK}" && sha256sum -c "$pins")
python3 -B ../verify.py
bash platform/nds32/build.sh
python3 -B platform/nds32/pack.py
image=platform/nds32/out/Frost-RU-FX87-R15.1-BT-experimental-controller.bin
cp platform/nds32/out/gp5-standalone-app.bin "$image"
python3 -B tools/gp5tool.py check "$image"
python3 -B tools/r15/verify_image.py "$image"
