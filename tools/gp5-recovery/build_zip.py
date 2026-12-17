"""Build the small Windows download from tracked text files only."""
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile, ZipInfo

HERE = Path(__file__).resolve().parent
TARGET = HERE.parents[1] / "docs/downloads/GP5-Recovery-Win64-RU-v1.0.zip"
FILES = ("START.cmd", "wizard.py", "sources.json", "README.txt")


def build():
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(TARGET, "w") as archive:
        for name in FILES:
            data = (HERE / name).read_text(encoding="utf-8")
            if name.endswith((".cmd", ".txt")):
                data = data.replace("\n", "\r\n")
            item = ZipInfo("GP5-Recovery/" + name, (2026, 12, 17, 0, 0, 0))
            item.create_system = 0
            item.external_attr = 32
            archive.writestr(item, data.encode("utf-8"))
    print(sha256(TARGET.read_bytes()).hexdigest() + "  " + TARGET.name)


if __name__ == "__main__":
    build()
