"""Assemble and verify an offline HTFW. Never accesses GP-5 or writes presets."""
from pathlib import Path as P
import sys,re,struct,hashlib,zipfile,json,shutil
if not __debug__:sys.exit('Run without -O to enable verification')
stage=P(sys.argv[1])
out=stage/'platform/nds32/out'
sys.path.insert(0,str((stage/'tools').resolve()))
import gp5tool as g
dest=P("Release")
dest.mkdir(exist_ok=True)
app=(out/'app.bin').read_bytes()
assert dict(g.inspect((out/'gp5-standalone-app.bin').read_bytes())[0])=={0x62:app}
assert b'FX134 RU R21.1' in app and b'Frost Audio' in app and b'FX87 RU R14' not in app
syms={k:int(v,16) for v,k in re.findall(r'^([a-fA-F\d]{8}) [a-zA-Z] (\S+)$',(out/'app.sym').read_text(),re.M)}
for name in ('gp5_bt_start gp5_bt_irq gp5_ble_irq BT_Interrupt BLE_Interrupt '
            'BTStackRunInit InitBleStack r15_ble_start gp5_midi_port_write '
            'r15_a2dp_poll sbc_frame_decoder_decode __wrap_get_bits25 '
            'bt_pcm_mix64 r15_radio_status intro_bits').split():
    assert name in syms,name
for name in ('_write','flash_erase','flash_write','intro_pixels'):
    assert name not in syms,name
assert syms['_start']==0x10000
assert syms['_stack']==syms['__data_start']==0x20007000
assert syms['_edata']<=syms['__bss_start']<=syms['_end']<=0x20038000
assert syms['__data_lmastart']+syms['_edata']-syms['__data_start']==0x10000+len(app)<=0x13f000
if (out/'app.dis').exists():
    assert not re.search(r'break\s+#0x7f',(out/'app.dis').read_text(errors='replace'))
else:assert (out/'dis.ok').read_bytes()==b'DISOK'
print(f"Controller application flash free {0x12f000-len(app)}, RAM to EM free {0x20038000-syms['_end']}")
for symbol in ('fs_an','fs_magnitude','fs_sine','gp5_link_irq'):
    assert symbol in syms
for f in ('lcd_spectrum.h','spectrum.h','ir_link.h','slot_editor.h'):
    assert (P('Frost/firmware/controller')/f).read_bytes()==(stage/'firmwares/frost/nds32'/f).read_bytes()
ctl=dest/'Frost-RU-FX134-R21.1-controller-limin.bin'
ctl.write_bytes((out/'gp5-standalone-app.bin').read_bytes())
assert [(k,len(b)) for k,b in g.inspect(ctl.read_bytes())[0]]==[(98,len(app))]
print(ctl,len(app),hashlib.sha256(ctl.read_bytes()).hexdigest())
if '--controller-only' in sys.argv:sys.exit(0)
parts=dict(g.inspect((stage/'dsp.bin').read_bytes())[0])
assert set(parts)=={0x63}
parts[0x67]=(stage/'dsp.bin.dsp-data').read_bytes()
parts[0x62]=app
assert all(0<(len(b)+18)//19<=65535 for b in parts.values())
dsp=parts[0x63]
assert struct.unpack_from('<I',dsp,12)[0]==0x4400
assert struct.unpack_from('<I',dsp,0x404)[0]==0x4575
if len(sys.argv)>2 and sys.argv[2]!='--firmware-only':
    old=dict(g.inspect(P(sys.argv[2]).read_bytes())[0])[0x63]
    assert len(old)==len(dsp) and old[0x400:0x408]==dsp[0x400:0x408]
    print('Previous working firmware stack pointer and reset match')
(dest/'Frost-RU-FX134-R21.1-DSP-limin.bin').write_bytes(g.make_image({k:v for k,v in parts.items() if k!=98}))
full=g.make_image(parts)
actual,report=g.inspect(full)
assert len(actual)==3 and dict(actual)==parts
print(*report,sep='\n')
damaged=bytearray(full)
damaged[-1]^=1
try:g.inspect(bytes(damaged))
except g.Problem as exc:
    assert 'CRC' in str(exc)
else:raise ValueError('Expected CRC failure for damaged copy')
print('Negative CRC test passed')
for flavor in ('-IR2',''):
    if '--firmware-only' in sys.argv:break
    src=P('Remote/dist')/('Frost-Remote-1.4.0'+flavor+'.apk')
    if not src.exists():continue
    with zipfile.ZipFile(src) as z:
        assert z.testzip() is None
        assert ('assets/ir2.bin' in z.namelist())==bool(flavor)
        assert json.loads(z.read('assets/effects.json'))==json.loads(P('Frost/web/effects.json').read_bytes())
        assert 'assets/effects87.json' in z.namelist()
    shutil.copyfile(src,dest/src.name)
image=dest/'Frost-RU-FX134-R21.1-full-limin.bin'
image.write_bytes(full)
assert g.inspect(image.read_bytes())[0]==actual
print(image,len(full),hashlib.sha256(full).hexdigest())
