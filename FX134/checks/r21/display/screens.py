"""Compile R21 against Frost's simulated pedal, test LCD and export 6x PNGs.

Run python screens.py path/to/Frost path/to/output [--cc gcc]
Only the specified output folder is written. No hardware is accessed.
"""
import argparse
from pathlib import Path
import struct
import subprocess
import zlib


def png(raw, out, scale=6):
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

    pixels = struct.unpack("<12800H", raw.read_bytes())
    rows = []
    for y in range(80):
        row = bytearray(b'\x00')
        for v in pixels[160*y:160*(y+1)]:
            row.extend(bytes([(v >> 11)*255//31, ((v >> 5) & 63)*255//63, (v & 31)*255//31])*scale)
        rows.append(bytes(row)*scale)
    ihdr = struct.pack('>IIBBBBB', 160*scale, 80*scale, 8, 2, 0, 0, 0)
    out.write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', ihdr) +
                    chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b''))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("frost", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--cc", default="gcc")
    args = parser.parse_args()
    root, out = args.frost.resolve(), args.output.resolve()
    out.mkdir(parents=True, exist_ok=True)
    exe = out / "lcd-check.exe"
    subprocess.run([args.cc, "-std=c99", "-O0", "-ffp-contract=off", "-I", str(root/"tests/stubs"),
                    "-I", str(root), str(Path(__file__).resolve().with_name("screens.c")),
                    "-lm", "-o", str(exe)], check=True, cwd=out)
    subprocess.run([str(exe)], cwd=out, check=True)
    for name in ("preset", "swapped", "stomp", "chain", "groups", "dense", "assign","example-on","example-off"):
        png(out / f"{name}.rgb565", out / f"R21-{name}.png")
