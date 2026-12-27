"""Compare the boot vectors and reset handler of two LARGE overlay builds.
The upstream flat layout comparator cannot read all banked overlay addresses.
This is a narrower check. It does not imply full function layout or timing parity.
"""
import sys,struct
from pathlib import Path as P
sys.path.insert(0,'Frost/tools')
from audit_gp5_layout import Elf
sys.path.insert(0,str((P(sys.argv[2])/'tools').resolve()))
import gp5tool
def inspect(d):
    e=Elf(P(d)/'build/audit/dsp.elf')
    s={x['name']:x['address'] for x in e.symbols}
    dsp=dict(gp5tool.inspect((P(d)/'dsp.bin').read_bytes())[0])[99]
    def data(addr,n):
        return dsp[addr-0x4000:addr-0x4000+n]
    assert s['reset_handler']==0x4574
    assert int.from_bytes(data(0x4404,4),'little')==s['reset_handler']+1
    # Thumb-2 B.W immediate. The last instruction of reset_handler jumps to c_start.
    pc=0x459a
    a,b=struct.unpack('<HH',data(pc,4))
    assert a&0xf800==0xf000 and b&0xd000==0x9000
    sign=a>>10&1
    i1=1^sign^(b>>13&1)
    i2=1^sign^(b>>11&1)
    disp=-(sign<<24)+(i1<<23)+(i2<<22)+((a&1023)<<12)+((b&2047)<<1)
    assert pc+4+disp==s['c_start']
    assert data(s['c_start'],16)==e.memory(s['c_start'],16)
    print(d,'c_start',hex(s['c_start']),'fw_process',hex(s['fw_process']))
    fixed={k:s[k] for k in ('reset_handler','audio_arm','tp_state','tp_reply','__lcode_end','frost_ovl_pool','frost_chain','__large_end')}
    return fixed,data(0x4400,pc-0x4400),data(pc+4,0x45b0-pc-4)
assert inspect(sys.argv[1])==inspect(sys.argv[2])
print('DSP vector table, reset code, branch target, stack constants and LARGE anchors OK')
