from pathlib import Path as P
import ctypes as c,sys,os,subprocess
sys.path[:0]=['Frost/tools']
from host import build
try:
    lib=c.CDLL(str(build(P('checks/meters.dll' if os.name=='nt' else 'checks/meters.so').resolve(),P('checks/meters.c').resolve(),includes=[P('Frost/tests/stubs').resolve()])))
except subprocess.CalledProcessError as e:
    print(e.stderr[:1800])
    raise
lib.line_init()
f=lib.probe_slot_mask
f.argtypes=[c.c_float,c.c_float,c.c_uint,c.c_uint]
for mask in range(512):
    assert f(.999,0,mask,0)==0
    assert f(.5,.499,mask,0)==0
    assert f(-1,0,mask,0)==mask
    assert f(.625,-.375,mask,0)==mask
    assert f(-.625,-.375,mask,0)==mask
    assert f(-.625,-.375,mask,1)==0
lib.line_init()
lib.probe_levels.argtypes=[c.c_float]
lib.probe_levels.restype=c.c_uint
for i in range(1,258):
    v=lib.probe_levels(.75)
    # Four Q16 increments per sample, 64 samples per block at 0.5 peak.
    assert (v&65535)==min(i*64,16384),(i,v)
print('512 slot masks x 6 signal cases and output ramp, levels',hex(v))
assert v>>16==24576 and (v&65535)==16384
assert lib.probe_levels(1.2)>>16==32768 and lib.probe_levels(0)>>16==0
