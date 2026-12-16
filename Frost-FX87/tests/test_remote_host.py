import ctypes as C,sys,struct,zlib,os,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
from host import build
def crc(b):return struct.pack('<I',zlib.crc32(b))
def record(kind,name):
 b=bytearray(396 if kind==1 else 1044)
 b[:len(name)]=name
 if kind==2:struct.pack_into('<fh',b,16,0.00001,10000)
 return b+crc(b)
class Remote(unittest.TestCase):
 @classmethod
 def setUpClass(cls):
  cls.lib=C.CDLL(str(build(ROOT/('build/remote.dll' if os.name=='nt' else 'build/remote.so'),ROOT/'tests/slot_editor_host.c',includes=[ROOT/'tests/stubs'])))
 def setUp(self):
  self.lib.ge_init()
  for _ in range(400):self.lib.ge_pump(1)
 def ask(self,cmd,body=b'',ok=1):
  q=bytes([126,cmd])+bytes(body)
  a=C.create_string_buffer(100);n=self.lib.ge_host(q,len(q),a)
  r=a.raw[:n];self.assertEqual(r[:3],bytes([126,cmd,ok]),(q,r));return r
 def test_live_sync(self):
  def pump():
   for _ in range(500):self.lib.ge_pump(1)
   self.assertTrue(self.lib.ge_ready())
  def snapshot():
   p=self.ask(28,[2]);c=self.ask(24);slot=self.ask(20,[0])
   self.assertEqual(len(self.ask(28)),10)
   self.assertEqual(len(p),31);self.assertEqual(p[:15],self.ask(28,[1]))
   self.assertEqual(p[14],87);self.assertEqual(p[10:14],c[30:34])
   self.assertEqual((p[5],p[9]),(0,1))
   return p,c,slot
  self.assertEqual(self.lib.ge_flash_save(4),1);pump()
  a=snapshot();self.assertEqual(a[0][3],4)
  old=bytes([4])+a[0][10:14]
  self.ask(22,bytes([0,int(not a[1][21])])+old);pump()
  self.assertEqual(self.lib.ge_flash_save(5),1);pump()
  b=snapshot();self.assertEqual(b[0][3],5)
  self.assertNotEqual(a[1][21],b[1][21])
  self.assertEqual(self.lib.ge_flash_load(4),1)
  self.assertTrue(self.ask(28,[1])[5]);pump()
  c=snapshot();self.assertEqual(c[0][3],4)
  self.assertEqual(c[1][21],a[1][21]);self.assertNotEqual(c[0][10:14],a[0][10:14])
  self.ask(22,bytes([0,b[1][21]])+old,0)
  self.ask(23,bytes([0,85,5])+c[0][10:14],0)
  self.ask(21,bytes([0,0,10,0])+old,0)
  self.assertEqual(c,snapshot())
  (ROOT/'build/sync87.txt').write_text(''.join(' '.join(v.hex() for v in t)+'\n' for t in [a,b,c]))
 def test_globals(self):
  r=self.ask(48);self.assertEqual(crc(r[4:24]),r[24:])
  x=bytearray(r[4:24]);x[0]=41;self.ask(49,r[24:]+x,0)
  x[0]=15;x[8]=6;x[12]=10
  y=self.ask(49,r[24:]+x);self.assertEqual(y[4:24],x);self.assertEqual(self.ask(48),y[:1]+bytes([48])+y[2:])
  self.ask(49,r[24:]+x,3);self.assertEqual(self.lib.ge_backlight(),60)
 def send(self,k,s,b,ok=1):
  r=self.ask(50,[k,s]);self.ask(51,r[3:10]+b'Q')
  for i in range(0,len(b),32):
   a=self.ask(52,b'Q'+struct.pack('<H',i)+b[i:i+32]);self.assertEqual(int.from_bytes(a[4:],'little'),min(len(b),i+32))
  self.ask(53,b'Q',ok)
 def test_siblings(self):
  for k,s in [(1,1),(1,63),(2,1),(2,42)]:
   t=s+1 if s==1 else s-1
   self.send(k,s,record(k,b'FIRST'));r=self.ask(50,[k,s])
   self.send(k,t,record(k,b'SIBLING'));other=self.ask(50,[k,t])
   self.assertEqual(r,self.ask(50,[k,s]));self.assertEqual(r[10:15],b'FIRST')
   self.send(k,s,record(k,b'NEXT'));self.assertEqual(other,self.ask(50,[k,t]))
   self.ask(51,r[3:10]+b'Q',3)
 def test_cut(self):
  self.send(1,8,record(1,b'ORIGINAL'))
  old=self.ask(50,[1,8])
  self.lib.ge_flash_cut(1,24)
  self.send(1,8,record(1,b'INCOMPLETE'),4)
  self.lib.ge_flash_cut(0,0);self.lib.ge_reboot()
  self.assertEqual(old,self.ask(50,[1,8]))
 def test_converted_records(self):
  files=[ROOT.parent/'Frost-Remote-FX87/out'/('check.'+ext) for ext in ['nam','wav']]
  if not all(p.exists() for p in files):self.skipTest('run node test/converter.cjs first')
  for k,f in enumerate(files,1):
   r=f.read_bytes();self.send(k,1,r)
   self.assertEqual(self.ask(50,[k,1])[6:10],r[-4:])
  self.lib.ge_reboot()
  for k,f in enumerate(files,1):self.assertEqual(self.ask(50,[k,1])[6:10],f.read_bytes()[-4:])
 def test_reject(self):
  for k,s in [(1,0),(2,0),(1,64),(3,2)]:self.ask(50,[k,s],0)
  r=self.ask(50,[1,2]);self.ask(51,r[3:10]+b'Q');self.ask(52,b'Q\x01\0bad',0)
  self.ask(53,b'Q',0)
  b=record(1,b'BROKEN');b[100]=1;self.send(1,2,b,0)
  self.assertEqual(r,self.ask(50,[1,2]))
if __name__=='__main__':unittest.main()
