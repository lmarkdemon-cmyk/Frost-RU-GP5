"""Run the actual GP-5 linked ARM ELF and all three relocated Lab modules.
Requires Unicorn and R19's Frost/tools/emulate_gp5_startup.py. The numbers
reported are instructions, NOT hardware cycles or a measured timing budget.
"""
from pathlib import Path
import argparse
import math
import struct
import sys

here = Path(__file__).resolve().parents[1]
args = argparse.ArgumentParser(description=__doc__)
args.add_argument("elf", type=Path, nargs="?", default=here/"platform-r16/build/audit/dsp.elf")
args.add_argument("--tools", type=Path, default=here/"Frost/tools")
opts = args.parse_args()
sys.path[:0] = [str(here/"armtools"),str(opts.tools)]
from emulate_gp5_startup import Target
if not __debug__:
    raise RuntimeError("Do not disable assertions")
t = Target(opts.elf)
u = t.uc
def addr(name):
    return t.symbols[name]["address"]
def read(a,n):
    return bytes(u.mem_read(a,n))
def word(a):
    return struct.unpack("<I",read(a,4))[0]
def store(a,k):
    u.mem_write(a,struct.pack("<I",k))
def values(a,data):
    u.mem_write(a,struct.pack(f"<{len(data)}f",*data))
def call(name,*args):
    r=t.call(name,*args)
    assert r["returned"] and not r["error"] and not r["invalid"],r
    return r["r0"]

boot=t.boot()
assert boot["reached_audio_poll"] and not boot["error"] and not boot["invalid"],boot
print("Emulated Cortex-M4 reached first audio poll.")
ids=[133,134,135]
modules=["labarp","labfart","labsample"]
stems=["arp","fart","sampler"]
# Use mapped scratch in this emulator (R19 arm_eco.py ABI). A FrostChain
# starts with nine contiguous 256-byte slots. No workspace for these IDs.
c,types,audio=0x90000,0xa0000,0xa1000
u.mem_write(c,bytes(0x5000))
for j,fx in enumerate(ids+[255]*6):
    store(types+4*j,fx)
    call("frost_instance_init_workspace",c+256*j,fx,0)
    assert word(c+256*j)==fx,(j,fx)
assert call("frost_ovl_fits_cached",types)==1
store(addr("frost_ovl_defer"),1)
call("frost_ovl_plan_load",c)
for i in range(15):
    if not call("frost_ovl_copy_step",2048):
        break
else:
    raise AssertionError("Copy did not finish")
assert word(addr("frost_ovl_overflows"))==0
print("Combined overlay loading passed in",i+1,"bounded copy calls.")

delta={}
for fx,module,stem in zip(ids,modules,stems):
    ks=word(addr("frost_ovl_kernel")+fx*4)
    kb=word(addr("frost_ovl_block")+fx*4)
    delta[fx]=(ks&~1)-addr("frost_lab_"+stem+"_sample")
    assert ks&1 and kb&1 and (kb&~1)==addr("frost_lab_"+stem+"_block")+delta[fx]
    start=addr("__ovl_"+module+"_start")
    length=addr("__ovl_"+module+"_end")-start
    loaded=start+delta[fx]
    assert 0x10000000<=loaded<loaded+length<=0x10020000
    assert read(loaded,length)==read(start,length)
    print(f"{module}: {length} bytes, relocated to 0x{loaded:08x}, sample and block entries OK")

steps=addr("sample_steps")
loaded_steps=steps+delta[135]
words=addr("sample_words")
length=t.symbols["sample_words"]["size"]
assert read(loaded_steps,178)==read(steps,178)
assert words%4==0 and length%4==0
events=[0,0,0]
errors=[]
def read_hook(uc,access,a,size,value,k):
    events[k]+=1
    if k==0 and (size!=4 or a%4):
        errors.append((hex(a),size))
hooks=[u.hook_add(t.unicorn.UC_HOOK_MEM_READ,read_hook,k,base,base+n-1)
       for k,(base,n) in enumerate(((words,length),(loaded_steps,178),(steps,178)))]
def count(uc,a,n,counts):
    counts[0]+=1

# Keep a single hook active while translated blocks are cached by Unicorn.
n=[0]
h_count=u.hook_add(t.unicorn.UC_HOOK_CODE,count,n)
u.ctl_flush_tb()

def run(index,p,blocks,variant):
    inst=c+256*index
    fx=ids[index]
    call("frost_instance_init_workspace",inst,fx,0)
    assert word(inst)==fx
    values(inst+88,[1.,1.])
    peak=0.
    counts=[]
    for j in range(blocks):
        # A short pulse starts FART and SAMPLE. ARP gate remains on.
        p[0]=int((index==0 and j>=23) or (index!=0 and j==1))
        values(inst+4,p)
        values(inst+44,p)
        signal=[.12*math.sin((64*j+k)*2*math.pi*110/44100) for k in range(64)]
        values(audio,signal)
        frames=struct.unpack("<64f",read(audio,256))
        n[0]=0
        assert call("frost_instance_process",inst,audio,64)==64
        counts.append(n[0])
        ys=struct.unpack("<64f",read(audio,256))
        assert all(math.isfinite(y) and abs(y)<2. for y in ys)
        if j==0:
            assert ys==frames
        peak=max(peak,max(abs(x-y) for x,y in zip(frames,ys)))
    assert peak>.01,(fx,variant,peak)
    print(f"{fx} {variant}: peak wet={peak:.5f}, sampled max {max(counts)} instructions per 64 frames")
    return max(counts)

maxima=[
    max(run(0,[0,120,0,1,85,0,voice,83,100],65,f"voice={voice}") for voice in range(2)),
    max(run(1,[0,style,800,50,65],20,f"style={style}") for style in range(5)),
    max(run(2,[0,clip,12,100,80],20,f"clip={clip}") for clip in range(6)),
]
u.hook_del(h_count)
for h in hooks:
    u.hook_del(h)
assert not errors and events[0]>0 and events[1]>0 and events[2]==0,(events,errors[:5])
print("Sample reads (packed, relocated steps, flash steps)",events)
print("Sampled maxima",maxima,"ARM instructions, excluding real hardware flash/cache costs. NOT pedal measurements.")
