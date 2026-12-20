"""Check an R15 controller package against the local build. No USB access."""
from pathlib import Path
import hashlib
import re
import sys
tools = Path(__file__).resolve().parent.parent
out = tools.parent/'platform/nds32/out'
sys.path.insert(0, str(tools))
import gp5tool
def check(ok, msg):
    if not ok:
        raise ValueError(msg)

def verify(image):
    blob = image.read_bytes()
    sections, report = gp5tool.inspect(blob)
    check([k for k,v in sections] == [0x62], 'expected controller 0x62 only')
    raw = sections[0][1]
    check(raw == (out/'app.bin').read_bytes(), 'payload differs from build')
    end = 0x10000 + len(raw)
    check(end <= 0x13f000, 'controller overlaps preset storage')
    check(b'FX87 RU R15.1' in raw and b'Frost Audio' in raw and b'FX87 RU R14' not in raw, 'revision')
    check((out/'app.sym').exists(), 'build symbols missing')
    syms = {name:int(addr,16) for addr,name in re.findall(
        r'^([a-fA-F\d]{8}) [a-zA-Z] (\S+)$', (out/'app.sym').read_text(), re.M)}
    for sym in ('gp5_bt_start gp5_bt_irq gp5_ble_irq BT_Interrupt BLE_Interrupt '
                'BTStackRunInit InitBleStack r15_ble_start gp5_midi_port_write '
                'r15_a2dp_poll sbc_frame_decoder_decode __wrap_get_bits25 '
                'bt_pcm_mix64 r15_radio_status intro_bits').split():
        check(sym in syms, 'missing ' + sym)
    for sym in ('_write', 'flash_erase', 'flash_write', 'intro_pixels'):
        check(sym not in syms, 'unexpected ' + sym)
    check(syms['_start']==0x10000, 'flash base')
    check(syms['_stack']==syms['__data_start']==0x20007000, 'stack')
    check(syms['_edata']<=syms['__bss_start']<=syms['_end']<=0x20038000, 'EM overlap')
    check(syms['__data_lmastart']+syms['_edata']-syms['__data_start']==end, 'data image')
    dis = (out/'app.dis').read_text(errors='replace')
    check(not re.search(r'break\s+#0x7f',dis), 'debug system call')
    print(*report, sep='\n')
    print(f'OK {len(blob)} bytes, data end {end:#x} exclusive, {0x13f000-end} bytes before storage')
    print(f"RAM end {syms['_end']:#x} exclusive, {0x20038000-syms['_end']} bytes before radio memory")
    print(hashlib.sha256(blob).hexdigest(), image.name)

if __name__ == '__main__':
    verify(Path(sys.argv[1]) if len(sys.argv)>1 else out/'gp5-standalone-app.bin')
