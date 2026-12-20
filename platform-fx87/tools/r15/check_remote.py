"""Run without a pedal or Android SDK. Only vendor header files are used."""
import argparse
from pathlib import Path
import os
import re
import subprocess
import tempfile
import uuid


HERE = Path(__file__).resolve().parent


def array(name, raw):
    return f"static const uint8_t {name}[] = {{{','.join(map(str, raw))}}};\n"


def run():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("project", type=Path, help="Frost-RU-GP5 root")
    p.add_argument("sdk", type=Path, help="BP1048 SDK root with MVsB1_Base_SDK")
    p.add_argument("--driver", type=Path, help="directory containing r15_gatt.c and r15_gatt.h")
    args = p.parse_args()
    nds = args.project.resolve() / "platform-fx87/platform/nds32"
    remote = args.project.resolve() / "Frost-Remote-FX87"
    java = remote / "src/ru/frost/remote"
    mw = args.sdk.resolve() / "MVsB1_Base_SDK/middleware"
    driver = args.driver.resolve() if args.driver else nds / "bt"
    if not args.driver and not (driver / "r15_gatt.c").is_file():
        driver = HERE.parent

    with tempfile.TemporaryDirectory(prefix="gp5-r15-") as temp:
        work = Path(temp)
        link = (java / "Link.java").read_text(encoding="utf8")
        ids = dict(re.findall(r'(SVC|CHAR|CCC)\s*=\s*UUID.fromString\("([0-9a-f-]+)"\)', link))
        name = re.search(r'"([^"]+)"\.equalsIgnoreCase\(name\)', link).group(1)
        assert ids["CCC"] == "00002902-0000-1000-8000-00805f9b34fb"
        contract = array("local_name", name.encode("ascii"))
        contract += array("service_id", uuid.UUID(ids["SVC"]).bytes[::-1])
        contract += array("char_id", uuid.UUID(ids["CHAR"]).bytes[::-1])
        (work / "expected.h").write_text(contract, encoding="ascii")
        if not (driver / "bt_config.h").is_file():
            (work / "bt_config.h").write_text("", encoding="ascii")
        # Retain the production GP-5 frame parser and serializer. Leave out the
        # NDS32 hardware reset routine and the weak default second-port stubs.
        src = (nds / "proto.c").read_text(encoding="utf8")
        proto = '#include "proto.h"\nint usb_midi_write(uint8_t *,unsigned);\n'
        proto += src[src.index("volatile uint32_t proto_frames"):src.index("__attribute__((weak))")]
        proto += src[src.index("static int port_write"):src.index("void loader_handover(void)")]
        (work / "codec.c").write_text(proto, encoding="utf8")
        exe = work / ("gatt_host.exe" if os.name == "nt" else "gatt_host")
        include = [work, driver, nds, mw / "bluetooth/inc", mw / "mv_utils/inc"]
        subprocess.run(["gcc", "-std=gnu99", "-Wall", "-Wextra", "-Werror", "-O2",
                        "-DR15_GATT_TEST", "-DR15_DUAL_BT", *["-I"+str(d) for d in include],
                        driver / "r15_gatt.c",
                        HERE / "gatt_host.c", "codec.c", "-o", exe], cwd=work, check=True)
        subprocess.run(["javac", "--release", "8", "-Xlint:-options", "-encoding", "UTF-8",
                        "-d", work, java / "Wire.java", java / "Telemetry.java",
                        HERE / "RemoteVectors.java"], cwd=work, check=True)
        cmd = ["java", "-cp", work, "ru.frost.remote.RemoteVectors"]
        vectors = subprocess.check_output([*cmd, remote / "test/presets87.txt"], cwd=work, timeout=15)
        result = subprocess.check_output([exe], input=vectors, cwd=work, timeout=15)
        subprocess.run(cmd, input=result, cwd=work, timeout=15, check=True)


if __name__ == "__main__":
    run()
