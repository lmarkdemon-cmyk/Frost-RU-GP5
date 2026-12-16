from test_blackpill import reference,run,ROOT
import math,random,wave,array,json,unittest
R=44100
def play():
 x=[0.]*(4*R);rng=random.Random(41)
 for t,notes in [(0,[82,123,165]),(.7,[110,165]),(1.4,[147,220]),(2.1,[196]),(2.5,[247]),(2.9,[294,440])]:
  for j,f in enumerate(notes):
   n=round(R/f);q=[rng.uniform(-1,1) for _ in range(n)]
   for i in range(int(R*(1 if t==2.9 else .65))):
    k=i%n;v=q[k];q[k]=.997*(.55*v+.45*q[(k+1)%n])
    x[int(t*R)+j*360+i]+=v*min(1,i/80,(int(R*(1 if t==2.9 else .65))-i)/500)
 return [v*.55/maxamp for maxamp in [max(map(abs,x))] for v in x]
def fx(c,k,x,d=35,m=70,l=45):
 c.bp_init(k)
 for i,v in enumerate([d,m,l]):c.bp_param(i,v)
 return run(c,x)
class Lab(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.c=reference()
 def test_bounds(self):
  for k in [73,74]:
   for d in (0,35,100):
    self.assertEqual(fx(self.c,k,[0.]*129,d),[0.]*129)
    x=[math.sin(i*.035) for i in range(8193)]
    self.assertEqual(fx(self.c,k,x,d,0,100),[float(__import__('ctypes').c_float(a).value) for a in x])
    y=fx(self.c,k,x,d,100,100)
    self.assertTrue(all(abs(a)<=1.000001 for a in y))
    self.assertEqual(y,fx(self.c,k,x,d,100,100))
 def test_shapes(self):
  for k in (73,74):
   for i in range(-50,51):
    x=i/50;a=x*(16 if k==73 else 9)
    if k==73:
     n=math.floor((a+1)/2);ref=(-1)**n*(a-2*n)
    else:
     a=max(-1.253314137,min(1.253314137,a));ref=math.sin(a*abs(a))/abs(a) if a else 0
    self.assertAlmostEqual(fx(self.c,k,[x]*4,100,100,100)[-1],ref,delta=.00001)
 def test_catalog(self):
  e=json.loads((ROOT/'web/effects.json').read_bytes())['effects']
  old=json.loads((ROOT.parent/'verification/fx84-effects.json').read_bytes())['effects']
  self.assertEqual(len(e),87)
  self.assertEqual(old['33']['params'][6]['labels'],['2X','LITE'])
  old['33']['params'][6]['labels']=['ENHANCED','STANDARD']
  for k,v in old.items():self.assertEqual(e[k],v,k)
 def test_demo(self):
  x=play();y=fx(self.c,74,x,65);z=fx(self.c,73,x,45)
  self.assertNotEqual(x,y);self.assertNotEqual(y,z)
  audio=array.array('h')
  for a in (x,y,z):
   scale=min(28000/max(map(abs,a)),2400/math.sqrt(sum(v*v for v in a)/len(a)))
   audio.extend(round(v*scale) for v in a)
  with wave.open(str(ROOT/'Clean-Spiral-Fold.wav'),'wb') as w:
   w.setparams((1,2,R,0,'NONE',''));w.writeframes(audio.tobytes())
if __name__=='__main__':unittest.main()
