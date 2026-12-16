"""Run the actual ARM kernels on the Cortex-M emulator and compare to native C.
Usage: python tools/check_fx87_arm.py path/to/dsp.elf
Requires the pinned Cortex-M emulator and a native CC. No hardware access."""
import sys,struct,math,json
from pathlib import Path
from emulate_gp5_startup import Target
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tests'))
from test_blackpill import reference,run
c=reference()
for effect,mode in ((84,0),(84,1),(85,0),(86,0)):
    t=Target(Path(sys.argv[1]))
    assert t.boot()['reached_audio_poll']
    u=t.uc
    def call(name,*args):
        r=t.call(name,*args)
        assert r['returned'] and not r['invalid'],r
        return r['r0']
    def sym(name):return t.symbols[name]['address']
    slot=sym('frost_chain')
    # Scratch outside the image, stand-in for the caller's mono workspace.
    ring=0x90000
    audio=0xb0000
    u.mem_write(ring,b'\xa5'*72000)
    call('frost_instance_init_workspace',slot,effect,ring if effect!=85 else 0)
    assert struct.unpack('<I',u.mem_read(slot,4))[0]==effect
    call('frost_ovl_load',slot)
    assert struct.unpack('<I',u.mem_read(sym('frost_ovl_block')+4*effect,4))[0]!=0
    u.mem_write(slot+72,struct.pack('<ff',1,1))
    c.bp_init(effect)
    def param(i,v):
        c.bp_param(i,v)
        for a in (4,36):u.mem_write(slot+a+4*i,struct.pack('<f',v))
    if effect==84:param(6,mode)
    diffs=[];out=[]
    for n in range(420):
        if effect==86 and n==156:param(0,1)
        if effect==86 and n==356:param(0,0)
        x=[0.28*math.sin(0.051*k)+0.04*math.sin(0.127*k) for k in range(64*n,64*n+64)]
        if n>=160:x=[0.0]*64
        u.mem_write(audio,struct.pack('<64f',*x))
        assert call('frost_instance_process',slot,audio,64)==64
        arm=struct.unpack('<64f',u.mem_read(audio,256))
        host=run(c,x)
        diffs.extend(a-b for a,b in zip(arm,host))
        out.extend(arm)
    if effect!=85:assert max(map(abs,out[200*64:320*64]))>1e-5, "no wet tail"
    rms=(sum(d*d for d in diffs)/len(diffs))**0.5
    peak=max(map(abs,diffs))
    print(effect,mode,'frames',len(out),'max error',round(peak,7),'rms error',round(rms,7),flush=True)
    assert all(math.isfinite(v) for v in out) and max(out)>0.01
    assert rms<0.001 and peak<0.01
