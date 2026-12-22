"""Pipe between Robolectric and the GP-5 C fixture. No device I/O."""
import base64
import ctypes
import json
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[2] / 'Frost-FX87'
sys.path.insert(0, str(root / 'tests'))
from test_remote8 import Remote8

device = Remote8('test_chain')
device.lib = ctypes.CDLL(str(root / 'build' / ('remote8.dll' if sys.platform == 'win32' else 'remote8.so')))
device.setUp()
if len(sys.argv) > 1 and sys.argv[1]:
    for item in json.loads(Path(sys.argv[1]).read_bytes())['files']:
        key = {'pst': 0, 'amp': 6, 'ir': 13, 'glb': 27}[item['kind']] + item['g']
        device.write(key, base64.b64decode(item['data'], validate=True))
    device.op(7, 4, *device.entry(4))
else:
    device.save(4)

# Two synthetic records in otherwise empty groups, on the host fixture only.
from test_remote_host import record
device.write(6, bytes(400) + record(1, b'Test amp') + bytes(3200))
device.write(13, record(2, b'Test cab') + bytes(2096))

for request in sys.stdin:
    packet = bytes.fromhex(request.strip())
    assert packet[0] == 126
    buf = ctypes.create_string_buffer(100)
    n = device.lib.ge_host(packet, len(packet), buf)
    if packet[1] == 1 and n == 0:  # Host fixture has no audio load probe.
        print("7e0100", flush=True)
        continue
    assert n > 0, packet.hex()
    if packet[1] in (21, 22, 23, 54, 55, 57, 61):
        device.pump()
    print(buf.raw[:n].hex(), flush=True)
