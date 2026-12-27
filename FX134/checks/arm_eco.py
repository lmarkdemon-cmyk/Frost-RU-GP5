"""Host-only Unicorn test of the linked Cortex-M4 eco dispatcher; no device I/O."""
from pathlib import Path
import sys, struct, math, hashlib

root = Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/"Frost/tools"))
from emulate_gp5_startup import Target
elf = root/"platform-r16/build/audit/dsp.elf"
t = Target(elf)
u = t.uc
init = t.boot()
assert init['reached_audio_poll'] and not init['error'] and not init['invalid'], init
print('ARM',hashlib.sha256(elf.read_bytes()).hexdigest(),'boot OK')
s,x,dry = 0x90000,0x91000,0x92000
PASS = 0xffffffff
F = lambda f: struct.pack('<f',f)
I = lambda i: struct.pack('<I',i)
read = lambda p,n=4: bytes(u.mem_read(p,n))
write = u.mem_write
def call(name,*args):
    r=t.call(name,*args)
    assert r['returned'] and not r['error'] and not r['invalid'],r
    return r['r0']
def prepare(k):
    write(s,bytes(256))
    call('frost_instance_init_workspace',s,k,0)
    assert read(s)==I(k) and read(s+88,8)==bytes(8) and read(s+248,8)==bytes(8)
def run():
    return call('frost_tail_process',s,x,64)
def wave(i):
    return struct.pack('<64f',*(.17*math.sin((i*64+j)*.21) for j in range(64)))
for k in (30,130,131,132):
    prepare(k)
    write(x,wave(0))
    write(s+88,F(.5))
    assert run()==PASS and read(s+252)==I(0)
    write(s+88,F(0))
    write(s+248,I(1))
    assert run()==PASS and read(s+252)==I(0)
    write(s+248,I(0))
    # Exercise the reset path with nonzero history, including an invalid old mode.
    write(s+96,F(.234))
    if k>=130:write(s+96+27*4,F(99))
    assert run()==64 and read(x,256)==wave(0) and read(s+252)==I(1)
    if k>=130:assert read(s+96+27*4)==F(k-130)
    before=read(s+44)
    write(s+4,F(77))
    frozen=read(s,256)
    for step in range(1,17):
        signal=wave(step)
        write(x,signal)
        assert run()==64 and read(x,256)==signal and read(s,256)==frozen
    assert before!=F(77)
    write(s+92,F(1))
    assert run()==PASS and read(s+252)==I(0) and read(s+44)==F(77) and read(s+88)==F(0)
    if k>=130:assert read(s+96+27*4)==F(k-130)
    print(k,'fade, CUT, sleep, dry, edit, wake, mode OK')
for k in (78,79,84):
    prepare(k)
    write(x,wave(1))
    write(dry,wave(2))
    write(t.symbols['frost_chain_dry']['address'],I(dry))
    write(t.symbols['frost_line_used']['address'],I(0))
    assert run()==64 and read(s+252)==I(0)
    if k==78:assert read(x,256)==bytes(256)
    if k==79:assert read(x,256)==wave(2)
    print(k,'selector dispatched OK')
print('All checks passed; timing and physical hardware not simulated.')
