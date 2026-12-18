"""Offline Remote 0.8 checks. Uses the memory-backed controller fixture only."""
import ctypes as c,struct,sys,os,unittest,zlib
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
from host import build
from test_remote_host import record

def le(n):return struct.pack('<I',n)
def fnv(b):
    h=2166136261
    for u in b:h=((h^u)*16777619)&0xffffffff
    return le(h)

class Remote8(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.lib=c.CDLL(str(build(ROOT/('build/remote8.dll' if os.name=='nt' else 'build/remote8.so'),ROOT/'tests/slot_editor_host.c',includes=[ROOT/'tests/stubs'],flags=['-DFROST_IR_FFT_PARTS=8u'])))
    def pump(self):
        for _ in range(540):self.lib.ge_pump(1)
    def setUp(self):self.lib.ge_init();self.pump();self.lib.ge_paint();self.pump()
    def q(self,cmd,*args,ok=1):
        x=bytes([126,cmd,*args]);b=c.create_string_buffer(100);n=self.lib.ge_host(x,len(x),b)
        r=b.raw[:n];self.assertEqual(r[:3],bytes([126,cmd,ok]),(x,r));return r
    def state(self):return self.q(54)
    def op(self,k,*args,ok=1):
        self.q(55,*self.state()[4:9],k,*args,ok=ok);self.pump()
    def entry(self,i):return self.q(56,i)[5:10]
    def save(self,i):
        self.op(8,i,*self.entry(i),*b'SAVED')
        self.assertEqual(self.q(32)[3:6],bytes([0,0,i]))
    def read(self,i):
        p=self.q(58,i,0,0);key=p[4:9]
        if not p[4]:return key,None
        v=p[11:]
        while len(v)<[4004,4000,3144,4032][(i>=6)+(i>=13)+(i>=27)]:
            r=self.q(58,i,len(v)&255,len(v)>>8)
            self.assertEqual(r[4:9],key);v+=r[11:]
        return key,v
    def write(self,i,v,ok=1):
        key=self.read(i)[0]
        self.q(59,i,17,*key,*fnv(v))
        for offset in range(0,len(v),48):
            r=self.q(60,17,offset&255,offset>>8,*v[offset:offset+48])
            self.assertEqual(int.from_bytes(r[4:6],'little'),min(len(v),offset+48))
        self.q(61,17,ok=ok);self.pump()
        if ok==1:self.assertEqual(self.read(i)[1],v)
    def test_ctl_presets(self):
        t=self.q(24)[3:12]
        i=next(j for j,v in enumerate(t) if v!=255)
        mask=(1<<i).to_bytes(2,'little')
        self.op(1,0,0,*mask)
        self.op(1,0,0,0,0,ok=3)
        self.assertEqual(self.state()[9:11],mask)
        self.save(0)
        self.op(1,*mask,0,0);self.save(1)
        self.op(7,0,*self.entry(0))
        self.assertEqual(self.state()[4],0)
        self.assertEqual(self.state()[9:11],mask)
        self.q(57,0,*self.entry(0),59,*self.entry(59),*b'COPY');self.pump()
        self.assertEqual(self.q(56,59)[10:14],b'COPY')
        self.q(57,59,*self.entry(59),59,*self.entry(59),*b'RENAME');self.pump()
        self.assertEqual(self.q(56,59)[10:16],b'RENAME')
        self.op(8,59,0,0,0,0,0,ok=3)
        a=self.q(24)[21+i];self.op(9);self.assertNotEqual(a,self.q(24)[21+i])
    def test_ctl_dirty_tracks_the_latest_save_order_and_ir(self):
        row=record(2,b'CAB')
        self.write(13,row+bytes(2096))
        self.op(1,0,0,1,0)
        self.save(2)
        def toggle(dirty):
            self.op(9)
            self.assertEqual(self.state()[11],dirty)
        toggle(1)
        self.save(2)                  # overwrite the same slot with CTL reversed
        toggle(1);toggle(0)
        self.op(2,1,0,*range(2,9))    # same slot IDs, different signal order
        toggle(1);toggle(1)
        self.op(2,*range(9))
        self.assertEqual(self.state()[11],0)
        self.op(4,3,1,0,*row[-4:])
        toggle(1);toggle(1)
        self.op(4,3,0,1,0,0,0,0)
        self.assertEqual(self.state()[11],0)
    def test_chain(self):
        self.op(2,*[0]*9,ok=0)
        order=list(reversed(range(9)))
        self.op(2,*order);self.assertEqual(self.q(24)[12:21],bytes(order))
        self.op(3,0,0);self.assertFalse(any(self.q(24)[21:30]))
        self.op(3,0,1);self.assertEqual(self.q(24)[21],1)
        self.op(5,1);self.assertEqual(self.state()[12],1)
        self.op(5,0);self.op(6,244,1)
        self.op(10,17);self.assertEqual(self.state()[27],17)
    def test_ir_guard(self):
        row=record(2,b'CAB')
        self.write(13,row+bytes(2096))
        self.save(4);old=self.state()[4:9];self.save(5)
        self.q(55,*old,4,3,1,0,*row[-4:],ok=3)
        self.assertEqual(self.q(25,3)[4],0)
        self.op(4,3,1,0,0,0,0,0,ok=3)
        self.op(4,3,1,0,*row[-4:])
        self.assertEqual(self.q(25,3)[4:8],bytes([1,0,0,1]))
        self.assertEqual(self.lib.ge_ir_taps(3),512)
        self.op(4,3,0,0,0,0,0,0,ok=3)
        self.op(4,3,0,1,0,0,0,0)
        self.assertEqual(self.q(25,3)[4],0)
    def test_storage(self):
        v=bytes(400)+record(1,b'AMP')+bytes(3200)
        self.write(6,v)
        self.assertEqual(self.q(62,1,1)[6],1)
        self.write(6,v[:-1]+b'x',ok=5)
        self.assertEqual(self.read(6)[1],v)
        key=self.read(6)[0];self.write(6,bytes(4000))
        self.q(59,6,17,*key,*fnv(v),ok=3)
        self.q(59,6,17,*self.read(6)[0],*fnv(v))
        self.q(60,17,1,0,1,ok=0)
        self.q(61,17,ok=0)
        self.assertEqual(self.read(6)[1],bytes(4000))
        self.q(58,28,0,0,ok=4)
    def test_set(self):
        self.save(2)
        v=bytearray(self.read(27)[1]);v[64:71]=b'FSET\1\1\1';v[160:162]=bytes([0,1]);v[194]=2
        v[-4:]=le(zlib.crc32(v[64:-4]))
        self.write(27,v);self.assertEqual(self.q(27)[4],1)
        v[194]=60;v[-4:]=le(zlib.crc32(v[64:-4]));self.write(27,v,ok=5)
        self.assertEqual(self.q(27)[4],1)
if __name__=='__main__': unittest.main()
