"""Host test of the shared BP1048 loop. No SDK binaries, BLE dongle or pedal."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project", type=Path, help="Frost-RU-GP5 root")
    parser.add_argument("sdk", type=Path, help="BP1048 SDK root with MVsB1_Base_SDK")
    args = parser.parse_args()
    nds = args.project.resolve() / "platform-fx87/platform/nds32"
    bt = nds / "bt"
    base = args.sdk.resolve() / "MVsB1_Base_SDK"
    mw = base / "middleware"
    includes = [nds / "start", bt, nds, mw / "bluetooth/inc", mw / "audio/inc",
                mw / "mv_utils/inc", base / "driver/driver/inc"]
    with tempfile.TemporaryDirectory(prefix="r15-radio-") as temp:
        exe = Path(temp) / ("radio.exe" if os.name == "nt" else "radio")
        subprocess.run(["gcc", "-std=gnu99", "-Wall", "-Wextra", "-Werror", "-O2",
                        "-DR15_DUAL_BT", "-DR15_RADIO_TEST", "-DR15_GATT_TEST",
                        *["-I" + str(i) for i in includes], here / "test_radio.c",
                        bt / "r15_gatt.c", bt / "r15_a2dp.c", bt / "bt_pcm.c", "-o", exe],
                       check=True, cwd=temp)
        for scenario in ([], ["mem"], ["stack"], ["ble"]):
            subprocess.run([exe, *scenario], check=True, cwd=temp, timeout=15)


if __name__ == "__main__":
    main()
