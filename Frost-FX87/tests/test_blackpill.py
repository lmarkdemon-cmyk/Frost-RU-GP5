"""Black Pill kernels through the real Frost instance and workspace callbacks."""
import ctypes as ct, json, math, os, sys, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
from host import build

from functools import lru_cache
@lru_cache(maxsize=1)
def reference():
    c=ct.CDLL(str(build(ROOT/'build'/('blackpill.dll' if os.name=='nt' else 'blackpill.so'),ROOT/'tests/blackpill_host.c')))
    c.bp_param.argtypes=[ct.c_uint,ct.c_float]
    c.bp_integral.argtypes=c.bp_shape.argtypes=[ct.c_float]
    c.bp_integral.restype=c.bp_shape.restype=ct.c_float
    return c

def run(c,x):
    data=(ct.c_float*len(x))(*x)
    for i in range(0,len(x),64):
        n=min(64,len(x)-i)
        assert c.bp_run(ct.byref(data,4*i),n)==n
    return list(data)

class BlackPill(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.c=reference()
    def test_curve(self):
        for i in range(-900,901):
            x=i*0.01
            self.assertAlmostEqual(self.c.bp_integral(x),math.log(math.cosh(x)),delta=0.000008)
            self.assertAlmostEqual(self.c.bp_shape(x),math.tanh(x),delta=0.00005)
    def test_echo_time_and_reverse(self):
        for mode in (0,1):
            c=self.c;c.bp_init(72);c.bp_param(1,0);c.bp_param(2,100);c.bp_param(3,mode)
            x=[0.0]*8900;x[0]=0.5;x[4409]=-0.25
            y=run(c,x)
            self.assertEqual([(i,v) for i,v in enumerate(y) if v],[(4410,-0.25),(8819,0.5)] if mode else [(4410,0.5),(8819,-0.25)])
    def test_tremolo_hz(self):
        for wave in range(3):
            c=self.c;c.bp_init(71);c.bp_param(2,wave)
            y=run(c,[1]*44100)
            self.assertEqual(sum(a>=0.75>b for a,b in zip(y,y[1:])),4)
            # A triangle peak can fall between samples by half a frame.
            tol=0.5*4/44100+1e-6
            self.assertAlmostEqual(max(y),1,delta=tol)
            self.assertAlmostEqual(min(y),0.5,delta=tol)
    def test_modes_and_history(self):
        c=self.c
        for t in range(68,73):
            c.bp_init(t)
            self.assertEqual(run(c,[0]*23000),[0]*23000)
            x=[0.13*math.sin(0.043*i) for i in range(1600)]
            for k in range(21 if t in [68,69] else 1):
                if t in [68,69]:
                    c.bp_param(6,k%7);c.bp_param(3,k//7)
                    c.bp_param(1,10);c.bp_param(2,6);c.bp_param(5,90 if k%2 else -90)
                y=run(c,x)
                self.assertTrue(all(math.isfinite(v) and abs(v)<1.01 for v in y))
                self.assertNotEqual(y,x)
            c.bp_reset()
            self.assertEqual(run(c,[0]*23000),[0]*23000)
    def test_controls_and_extremes(self):
        c=self.c
        cat=json.loads((ROOT/'web/effects.json').read_text())['effects']
        for t in range(68,73):
            c.bp_init(t)
            for v in ('min','max','initial'):
                for j,p in enumerate(cat[str(t)]['params']):c.bp_param(j,p[v]/p['scale'])
                y=run(c,[10.0,-10.0]*12000)
                self.assertTrue(all(math.isfinite(a) and abs(a)<=10.01 for a in y))
if __name__=='__main__':unittest.main()

