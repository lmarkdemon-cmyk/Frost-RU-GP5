from test_blackpill import run,ROOT,build
from test_openfx import play
import ctypes as ct, math, array, wave, unittest, json, os
from pathlib import Path as P
def lib():
 c=ct.CDLL(str(build(ROOT/'build'/('mztest.dll' if os.name=='nt' else 'mztest.so'),ROOT/'tests/mz_count.c')))
 c.bp_param.argtypes=[ct.c_uint,ct.c_float]
 return c
def process(c,i,x,p=(60,0,0,1000,0,50)):
 c.bp_init(i);c.mz_zero()
 for j,v in enumerate(p):c.bp_param(j,v)
 return run(c,x)
class MZ(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.c=lib()
 def test_rates(self):
  for i,r in enumerate([44100,88200,96000],81):
   self.assertEqual(process(self.c,i,[0.]*44100),[0.]*44100)
   self.assertEqual(self.c.mz_total(),r)
   print(i,r,'nonlinear samples in 44100 frames')
 def test_blocks(self):
  x=[.33*math.sin(.17*j) for j in range(10001)]
  for i in range(81,84):
   y=process(self.c,i,x)
   self.c.bp_reset();self.c.mz_zero()
   self.assertEqual(y,run(self.c,x[:31])+run(self.c,x[31:317])+run(self.c,x[317:]))
   self.assertEqual(self.c.mz_total(),len(x)*[1,2,320][i-81]//[1,1,147][i-81])
 def test_extremes(self):
  x=[.62*math.sin(j*.211)+.33*math.cos(j*.017) for j in range(8000)]
  for i in range(81,84):
   for p in [(100,15,15,200,15,100),(0,-15,-15,5000,-15,100),(100,0,0,1200,0,0)]:
    y=process(self.c,i,x,p)
    self.assertTrue(all(abs(v)<=1 for v in y))
    self.assertEqual(any(y),bool(p[-1]))
    self.assertLess(max(map(abs,run(self.c,[0.]*24000)[-200:])),.00005)
 def test_catalog(self):
  d=json.loads((ROOT/'web/effects.json').read_bytes())['effects']
  for i in range(81,84):self.assertEqual(d[str(i)]['params'],d['63']['params'])
def demo():
 c=lib();x=[a*.45 for a in play()]
 tracks=[x]+[process(c,i,x) for i in [63,81,82,83]]
 rms=lambda t:math.sqrt(sum(a*a for a in t)/len(t))
 factor=min(.08,min(.88*rms(t)/max(map(abs,t)) for t in tracks))
 audio=array.array('h')
 for a in tracks:
  g=32767*factor/rms(a);audio.extend(round(v*g) for v in a)
 assert len(audio)==44100*20 and len({bytes(array.array('f',a)) for a in tracks})==5
 with wave.open(str(ROOT/'build'/'GP5-MZ84.wav'),'wb') as w:
  w.setparams((1,2,44100,0,'NONE',''));w.writeframes(audio.tobytes())
if __name__=='__main__':demo()
