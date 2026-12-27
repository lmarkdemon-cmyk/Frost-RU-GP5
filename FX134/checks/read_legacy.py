"""Run at the root of the FX131 workspace. In-memory read-only fixtures."""
from pathlib import Path as P
import ctypes as c,sys,json,struct,subprocess,os
sys.path.insert(0,'Frost/tools')
from host import build
try:
    lib=c.CDLL(str(build(P('checks/read_legacy.dll' if os.name=='nt' else 'checks/read_legacy.so').resolve(),P('checks/read_legacy.c').resolve(),includes=[P('Frost/tests/stubs').resolve()])))
except subprocess.CalledProcessError as e:
    print(e.stderr[:2100])
    raise
old=json.loads(P('checks/old_counts.json').read_text())
new=json.loads(P('Frost/web/effects.json').read_text(encoding='utf8'))
picker=[i for row in new['picker'] for i in row if i!=255]
assert len(picker)==len(set(picker))==134 and set(picker)==set(range(136))-{38,57}
def read(v,kind,n,slot=0,values=(),bad=False):
    slots=6 if v==1 else 9
    stride=36 if v<3 else 44
    rec=bytearray(32+slots*stride+8)
    rec[:4]=b'FP'+bytes([v,slots if v>1 else 0])
    rec[21:21+slots]=bytes(reversed(range(slots)))
    if bad:rec[21]=253
    if v==1:rec[27]=0x23
    else:rec[30:32]=bytes([0x55,1])
    for i in range(slots):rec[32+stride*i]=255
    pos=32+stride*slot
    rec[pos:pos+4]=bytes([kind,1,0,n])
    for i,x in enumerate(values):struct.pack_into('<f',rec,pos+4+4*i,x)
    t=(c.c_uint8*9)()
    o=(c.c_uint8*9)()
    p=(c.c_float*90)()
    assert lib.read_slots(bytes(rec),t,o,p)==(0x23 if v==1 else 0x155)
    assert list(o)==(list(range(9)) if bad else list(reversed(range(slots)))+list(range(slots,9)))
    assert all(i==slot or x==255 for i,x in enumerate(t))
    return t[slot],list(p)[10*slot:10*slot+10]
cases=0
for v in (1,2,3):
    for i in range(87 if v<3 else 136):
        n=old[i] if v<3 else len(new['effects'][str(i)]['params'])
        expect={38:37,57:0}.get(i,i)
        if v<3:
            if 68<=i<=83:expect=i+49
            if 84<=i<=86:expect=i-16
        for slot in range(6 if v==1 else 9):
            real,val=read(v,i,n,slot)
            assert real==expect,(v,i,n,slot,real,expect)
            cases+=1
for i,n in [(68,7),(69,5),(70,6)]:
    assert read(2,i,n)[0]==i
assert read(2,31,8,0,range(1,9))[1]==[0,1,2,3,4,5,6,7,0,8]
assert read(3,31,10,8,range(1,11))[1]==list(range(1,11))
assert read(2,225,2,bad=True)[0]==255
assert lib.ge_flash_ops()==0
print('OK',cases,'slot/ID combinations, CTL and order, 0.2.1, GE9, 134 selectable IDs. Flash operations = 0')
