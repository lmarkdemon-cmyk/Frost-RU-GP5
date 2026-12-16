"""Read-only queries via the Android app's BLE-MIDI codec. Requires bleak and compiled Java tests."""
import asyncio, subprocess, os
from bleak import BleakClient, BleakScanner

CHAR='7772e5db-3868-4112-a1a9-f2669d106bf3'
SVC='03b80e5a-ede8-4b33-a751-6ce34ec4c700'

def probe(rows=None):
    cmd=['java','-cp',os.pathsep.join(['out/classes','out/test-classes']),'ru.frost.remote.Ble8Probe']
    return subprocess.check_output(cmd+(['decode'] if rows else []), text=True,input=' '.join(rows or [])).splitlines()

async def main():
    req=probe()
    d=await BleakScanner.find_device_by_filter(lambda d,a:a.local_name=='Frost' and SVC in a.service_uuids,timeout=9)
    assert d,'No Frost BLE MIDI advertisement'
    packets=[]
    async with BleakClient(d,timeout=14) as c:
        q=asyncio.Queue()
        await c.start_notify(CHAR,lambda _,p:q.put_nowait(bytes(p)))
        await asyncio.sleep(.35)
        for j,row in enumerate(req):
            for h in row.split():
                await c.write_gatt_char(CHAR,bytes.fromhex(h),response=False)
                await asyncio.sleep(.045)
            while True:
                a=await asyncio.wait_for(q.get(),4)
                packets.append(a.hex())
                if a[-1]==247:break
            if j in [0,15,17,19,21]: print(j+1,'requests,',len(packets),'notifications',flush=True)
        await c.stop_notify(CHAR)
    replies=[bytes.fromhex(s) for s in probe(packets)]
    assert len(replies)==len(req)==22 and replies[0]==replies[-1]
    assert replies[0][3]==8
    saved=0
    for i,r in enumerate(replies[1:16]):
        assert len(r)==89 and r[:5]==bytes([126,56,1,i*4,4])
        saved+=sum(r[5::21])
    for kind,b in enumerate(replies[16:18],1):
        assert len(b)==90 and b[3:6]==bytes([kind,1,4])
    assert replies[20][1]==34
    print("Verified R8 over BLE. Presets:",saved,"/ 60. State:",replies[0].hex(),"Backup fragments:",[len(b) for b in replies[18:20]])
if __name__=='__main__':asyncio.run(main())
