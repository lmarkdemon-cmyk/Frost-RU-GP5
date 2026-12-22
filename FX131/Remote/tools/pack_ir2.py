"""Build a local GP-5 cabinet bank from IR2_Celestion_2048.zip, without extracting WAVs."""
import argparse
import base64
import hashlib
import json
import math
from pathlib import Path
import struct
import subprocess
from zipfile import ZipFile
import zlib


ROOT = Path(__file__).resolve().parents[1]
# Original IR-2 slot order. The two aliases must match before and after conversion.
SLOTS = (
    ("CLEAN", "IR2 V-Type 112"),
    ("TWN", "IR2 A-Type 212"),
    ("TWEED", "IR2 G10Gold 410"),
    ("DIAMOND", "IR2 Blue 212"),
    ("CRUNCH", "IR2 G12-65 212"),
    ("BRIT", "IR2 G12M 412"),
    ("HI-GAIN", "IR2 Creambk 412"),
    ("SLDN", "IR2 V30 412"),
    ("BROWN", "IR2 G12M 412"),
    ("MODDED", "IR2 G12K100 412"),
    ("RFIER", "IR2 V30 412"),
)
# Exact Float32 WAV layout produced for the 2048-sample IR-2 archive.
HEADER = (struct.pack("<4sI8sIHHIIHHH", b"RIFF", 8250 - 8, b"WAVEfmt ", 18,
                      3, 1, 48000, 192000, 4, 32, 0)
          + struct.pack("<4sII4sI", b"fact", 4, 2048, b"data", 8192))
CONVERT = """
const fs = require('fs');
let reply;
global.self = {postMessage(msg) { if (msg.record || msg.error) reply = msg; }};
require('./assets/converter.js');
(async () => {
    for (const data of JSON.parse(fs.readFileSync(0, 'utf8'))) {
        reply = null;
        await self.onmessage({data});
        if (!reply || !reply.record) throw new Error(reply?.error || 'Missing IR record');
        process.stdout.write(Buffer.from(reply.record, 'base64'));
    }
})().catch(error => {console.error(error); process.exitCode = 1;});
"""


def check_bank(items):
    if items[5] != items[8] or items[7] != items[10] or len(set(items)) != 9:
        raise ValueError("Expected nine distinct cabinets with 06=09 and 08=11")


def pack(archive):
    with ZipFile(archive) as z:
        files = sorted((f for f in z.infolist() if f.filename.startswith("Float32/")
                        and f.filename.lower().endswith(".wav")), key=lambda f: f.filename)
        if len(files) != len(SLOTS):
            raise ValueError("Expected 11 Float32 WAVs in IR2_Celestion_2048.zip")
        waves = []
        for i, (entry, (slot, _)) in enumerate(zip(files, SLOTS), 1):
            if not entry.filename.startswith(f"Float32/{i:02d} {slot} - ") or entry.file_size != 8250:
                raise ValueError(f"Expected a 2048-sample WAV for {slot}")
            wav = z.read(entry)  # ZipFile checks CRC on read.
            if not wav.startswith(HEADER) or not all(map(math.isfinite, struct.unpack("<2048f", wav[58:]))):
                raise ValueError(f"Invalid 48 kHz mono Float32 WAV for {slot}")
            waves.append(wav)
    check_bank(waves)
    jobs = [dict(ext="wav", name=name, file=base64.b64encode(wav).decode("ascii"))
            for wav, (_, name) in zip(waves, SLOTS)]
    raw = subprocess.check_output(["node", "-e", CONVERT], cwd=ROOT,
                                  input=json.dumps(jobs).encode("ascii"), timeout=30)
    if len(raw) != 1048 * len(SLOTS):
        raise ValueError("Unexpected converter output size")
    records = [raw[i:i + 1048] for i in range(0, len(raw), 1048)]
    for (_, name), record in zip(SLOTS, records):
        if len(name) > 15 or record[:16] != name.encode("ascii").ljust(16, b"\0"):
            raise ValueError(f"Invalid GP-5 cabinet name {name}")
        if record[-4:] != struct.pack("<I", zlib.crc32(record[:-4])):
            raise ValueError(f"Invalid GP-5 CRC for {name}")
    check_bank([r[16:-4] for r in records])
    return b"".join(r for i, r in enumerate(records, 1) if i not in (9, 11))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    if args.output.resolve() == args.archive.resolve():
        parser.error("Choose a separate output file")
    bank = pack(args.archive)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_bytes(bank)
    print("IR-2:", len(bank) // 1048, "cabinets,", len(bank), "bytes,", hashlib.sha256(bank).hexdigest())
