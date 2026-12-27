"""FX131 block DSP smoke test; pass --reference PATH to compare to an FX87 tree.

Builds only a host audio chain. No device, MIDI or preset I/O.
"""
import argparse
import ctypes as ct
import json
import math
import os
from pathlib import Path
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
BLOCK = 64
FRAMES = 512 * BLOCK
AUDIO = ct.c_float * BLOCK
U = ct.c_uint
F = ct.c_float
SIGNAL = [AUDIO(*(0.17 * math.sin(2 * math.pi * 220.0 * i / 44100)
                  + 0.09 * math.sin(2 * math.pi * 1203 * i / 44100)
                  + (0.25 if i % 221 == 0 else 0)
                  for i in range(j, j + BLOCK))) for j in range(0, FRAMES, BLOCK)]


def build(tree, name):
    target = ROOT / 'build' / (name + ('.dll' if sys.platform == 'win32' else '.so'))
    target.parent.mkdir(exist_ok=True)
    cmd = [os.getenv('CC', 'cc'), '-std=c99', '-O2', '-ffp-contract=off', '-shared']
    if sys.platform != 'win32':
        cmd += ['-fPIC']
    subprocess.run(cmd + ['-I.', 'tests/chain_host.c', '-o', str(target)], cwd=tree, check=True)
    dll = ct.CDLL(str(target))
    dll.chain_parameter_bound.restype = F
    dll.chain_parameter_bound.argtypes = [U, U, U]
    dll.chain_set.argtypes = [U, U, F]
    dll.chain_configure.argtypes = [ct.POINTER(U), U]
    dll.chain_process_block.argtypes = [ct.POINTER(F), ct.POINTER(F), U]
    return dll


def render(lib, idx, mode, preroll=0):
    lib.chain_init()
    assert lib.chain_configure(ct.byref(U(idx)), 1), idx
    assert lib.chain_enable(0, 1), idx
    if mode != 2:
        for p in range(lib.chain_parameter_count(idx)):
            assert lib.chain_set(0, p, lib.chain_parameter_bound(idx, p, mode)), (idx, p)
    out = AUDIO()
    for _ in range(preroll):
        assert lib.chain_process_block(AUDIO(), out, BLOCK), (idx, mode)
    data = bytearray()
    for part in SIGNAL:
        assert lib.chain_process_block(part, out, BLOCK), (idx, mode)
        assert all(math.isfinite(x) for x in out), (idx, mode)
        data.extend(bytes(out))
    assert lib.chain_faults() == 0
    if mode == 2:
        assert any(data[-BLOCK*4:]) and data != b''.join(bytes(x) for x in SIGNAL), idx
    return data


def main(reference=None):
    lib = build(ROOT, 'fx131_host')
    old = build(reference, 'fx87_reference') if reference else None
    assert lib.chain_effect_count() == 133
    metadata = json.loads((ROOT / 'web/effects.json').read_text(encoding='utf-8'))
    picker = [t for category in metadata['picker'] for t in category if t != 255]
    assert len(picker) == 131 and set(picker) == set(range(133)) - {38, 57}
    rendered = set()
    for idx in range(117, 133):
        info = metadata['effects'][str(idx)]
        assert lib.chain_parameter_count(idx) == len(info['params']) > 0
        assert lib.chain_type_workspace(idx) == info.get('room', 0)
        if old:
            assert old.chain_parameter_count(idx - 49) == len(info['params'])
            for p in range(len(info['params'])):
                for field in range(3):
                    assert lib.chain_parameter_bound(idx,p,field) == old.chain_parameter_bound(idx-49,p,field)
        for mode in (2, 0, 1):
            data = render(lib, idx, mode)
            if mode == 2:
                rendered.add(bytes(data))
            if old:
                reference_audio = render(old, idx - 49, mode)
                if mode == 0 and 126 <= idx <= 129:
                    # R16.2 applies the input ramp even at zero BITS/DEPTH.
                    # Require the new ramp and bit identity once it settles.
                    assert data != reference_audio, (idx, 'old FX87 tail gate')
                    assert render(lib, idx, mode, 192) == render(old, idx - 49, mode, 192), (idx, mode, 'settled delay')
                else:
                    assert data == reference_audio, (idx, mode, 'differs from FX87')
        print(idx, info['name'], 'OK')
    assert len(rendered) == 16
    print('16 distinct effects, default/min/max,', FRAMES, 'frames each',
          '(FX87 bit match after intentional 4-delay start ramps settle)' if old else '')


class FX131Tests(unittest.TestCase):
    def test_all_models(self):
        main()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--reference', type=Path)
    main(parser.parse_args().reference)
