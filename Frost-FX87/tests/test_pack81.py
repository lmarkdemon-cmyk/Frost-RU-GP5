from test_blackpill import reference,run,ROOT
from test_openfx import play,R
import json,wave,array,math,unittest
catalog=json.loads((ROOT/'web/effects.json').read_bytes())
def process(c,i,x,params=()):
 c.bp_init(i)
 for j,v in enumerate(params):c.bp_param(j,v)
 return run(c,x)
class Pack(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.c=reference()
 def test_menu(self):
  allids=[]
  for cat,ids in enumerate(catalog['picker']):
   for i in ids:
    allids.append(i)
    if i!=255:self.assertEqual(catalog['effects'][str(i)]['category'],cat)
  self.assertEqual(sorted(allids),[*range(87),255])
 def test_bounds(self):
  x=[math.sin(.0551*j)*.96 for j in range(R)]
  for i in range(73,81):
   params=catalog['effects'][str(i)]['params']
   for field in ['min','initial','max']:
    controls=[p[field]/p['scale'] for p in params]
    y=process(self.c,i,x,controls)
    self.assertTrue(all(math.isfinite(v) and abs(v)<1.1 for v in y),(i,field))
    self.c.bp_reset()
    self.assertEqual(run(self.c,[0.]*23000),[0.]*23000)
 def test_delay(self):
  for i in range(77,81):
   x=[math.sin(.05*k) for k in range(2000)]+[0.]*26000
   y=process(self.c,i,x,[500,0,100])
   self.assertFalse(any(y[:22048]))
   self.assertGreater(max(map(abs,y[22048:])),.01)
   self.assertEqual(process(self.c,i,x,[50,80,0]),list(array.array('f',x)))
 def test_chop(self):
  y=process(self.c,75,[.5]*12000,[120,0,100,0])
  self.assertGreater(y[2000],.49);self.assertLess(y[8000],.001)
def demo():
 c=reference();x=play()+[0.]*R;audio=array.array('h')
 out=ROOT/'demo81';out.mkdir(exist_ok=True)
 def write(path,a):
  with wave.open(str(path),'wb') as w:w.setparams((1,2,R,0,'NONE',''));w.writeframes(a.tobytes())
 for j,i in enumerate([0,73,74,75,76,77,78,79,80]):
  opts={73:[45,72,45],74:[65,80,45],75:[126,3,100,20],77:[240,55,60,75,92],78:[290,47,57,310,88],79:[340,50,56,.55,82],80:[310,50,56,1.8,95]}
  y=process(c,i,x,opts.get(i,())) if i else x
  scale=min(28500/max(map(abs,y)),2450/math.sqrt(sum(v*v for v in y)/len(y)))
  a=array.array('h',(round(v*scale*min(1,(len(y)-k)/1600)) for k,v in enumerate(y)))
  label=catalog['effects'][str(i)]['short'].replace(' ','-') if i else 'CLEAN'
  write(out/(str(j)+'-'+label+'.wav'),a);audio.extend(a)
 write(out/'GP5-FX81.wav',audio)
 assert len(audio)==45*R
if __name__=='__main__':demo()
