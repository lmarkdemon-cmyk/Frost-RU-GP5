"""FX131 regression checks on the host, using only in-memory audio."""
import ctypes as ct
import math
import os
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'tools'))
from host import build

BLOCK = ct.c_float * 64
QUIET = BLOCK()
NOTE = BLOCK(*(.3 * math.sin(2 * math.pi * i / 64) for i in range(64)))


class BoostTailTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        name = 'boost_tails.dll' if os.name == 'nt' else 'boost_tails.so'
        cls.c = ct.CDLL(str(build(ROOT / 'build' / name, ROOT / 'tests/chain_host.c')))
        cls.c.chain_set.argtypes = [ct.c_uint, ct.c_uint, ct.c_float]

    def setup_fx(self, kind, params):
        c = self.c
        c.chain_init()
        self.assertEqual(c.chain_configure((ct.c_uint * 1)(kind), 1), 1)
        self.assertEqual(c.chain_enable(0, 1), 1)
        for k, value in params.items():
            self.assertEqual(c.chain_set(0, k, value), 1)
        for _ in range(420):
            self.block(QUIET)

    def block(self, x):
        y = BLOCK()
        self.assertTrue(self.c.chain_process_block(x, y, 64))
        self.assertEqual(self.c.chain_faults(), 0)
        return max(map(abs, y))

    def test_gain_and_point_bound_large_transients(self):
        for kind in (0, 102):
            with self.subTest(kind=kind):
                self.setup_fx(kind, {0: 24, 1: 1} if kind == 0 else {0: 100, 1: 100, 2: 100})
                peak = self.block(BLOCK(*(.95 if i & 1 else -.95 for i in range(64))))
                self.assertLessEqual(peak, 16)
                self.assertGreater(peak, 15.9)
                self.assertLess(self.block(NOTE), 16)

    def test_zero_bits_or_depth_does_not_cut_tails(self):
        for kind in range(126, 130):
            for ms in (10, 120, 500):
                with self.subTest(kind=kind, time=ms):
                    self.setup_fx(kind, {0:ms, 1:45, 2:65, 4:0})
                    for _ in range(10):
                        self.block(NOTE)
                    self.assertEqual(self.c.chain_enable(0, 0), 1)
                    peak = 0
                    for i in range(9000):
                        v = self.block(QUIET)
                        if i >= 10:
                            peak = max(peak, v)
                        if self.c.chain_suspended(0) == 1:
                            break
                    self.assertEqual(self.c.chain_suspended(0), 1)
                    self.assertGreater(peak, 1e-3)
                    self.assertLess(max(self.block(QUIET) for _ in range(350)), 1e-6)
                    self.assertEqual(self.c.chain_enable(0, 1), 1)
                    self.assertGreater(max(self.block(NOTE) for _ in range(400)), 1e-3)


if __name__ == '__main__':
    unittest.main()
