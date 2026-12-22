"""Offline checks for FX131 R19. Optionally supply the release downloads directory."""
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile

root = Path(__file__).resolve().parent
platform = root / "platform-r16"
frost = root / "Frost"
remote = root / "Remote"


def check(value, name):
    if not value:
        raise ValueError(name)


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def sources():
    m = json.loads((platform / "frost-input.json").read_bytes())
    for group, folder in [("inputs", frost), ("staging_tools", frost / "tools")]:
        for name, digest in m[group].items():
            check(sha(folder / name) == digest, name)
    check(sha(frost / "firmware/version.h") ==
          sha(platform / "firmwares/frost/nds32/firmware/version.h"), "model version")
    for name in ("slot_editor.h", "ru_table.h", "levels.h", "chain_view.h", "lcd_spectrum.h", "spectrum.h", "ir_link.h"):
        check(sha(frost / "firmware/controller" / name) ==
              sha(platform / "firmwares/frost/nds32" / name), name)
    for name in ("engine/effect.c", "effects/gain/gain.c", "effects/point/point.c", "effects/common/frost_dsp.h"):
        check(sha(frost / name) == sha(platform / "firmwares/frost/dsp" / name), name)
    catalog = json.loads((frost / "web/effects.json").read_bytes())
    check(catalog == json.loads((remote / "assets/effects.json").read_bytes()), "catalog")
    ids = [i for row in catalog["picker"] for i in row if i != 255]
    check(len(ids) == 131 and set(ids) == set(range(133)) - {38, 57}, "picker")
    check(catalog["effects"]["102"]["code"] == [102, 648], "PICK SHAPER")
    check(not (remote / "assets/ir2.bin").exists(), "private bank")
    print("Source hashes, controller, DSP and Android catalog OK")


def release(folder):
    listed = (root / "SHA256SUMS").read_text("ascii").splitlines()
    for line in listed:
        digest, name = line.split("  ", 1)
        check(sha(folder / name) == digest, name)
    sys.path.insert(0, str(platform / "tools"))
    import gp5tool
    full, _ = gp5tool.inspect((folder / "Frost-RU-FX131-R19-full-limin.bin").read_bytes())
    dsp, _ = gp5tool.inspect((folder / "Frost-RU-FX131-R19-DSP-limin.bin").read_bytes())
    controller, _ = gp5tool.inspect((folder / "Frost-RU-FX131-R19-controller-limin.bin").read_bytes())
    check(controller == full[2:] and len(controller) == 1, "controller section")
    check([k for k, _ in full] == [0x63, 0x67, 0x62] and full[:2] == dsp, "HTFW sections")
    check(b"FX131 RU R19" in full[-1][1], "controller")
    with ZipFile(folder / "Frost-Remote-1.4.0.apk") as apk:
        check(apk.testzip() is None and "assets/ir2.bin" not in apk.namelist(), "APK")
        for item in (remote / "assets").iterdir():
            if item.is_file():
                check(apk.read("assets/" + item.name) == item.read_bytes(), item)
    print("Release digests, firmware sections and public APK assets OK")


if __name__ == "__main__":
    sources()
    if len(sys.argv) > 1:
        release(Path(sys.argv[1]))
