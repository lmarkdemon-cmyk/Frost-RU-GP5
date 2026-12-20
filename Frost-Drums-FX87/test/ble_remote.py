import asyncio,subprocess,json,pathlib
from bleak import BleakClient,BleakScanner
char='7772e5db-3868-4112-a1a9-f2669d106bf3'
def probe(*args):
 return subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.RemoteProbe',*args],text=True).strip().splitlines()
async def main():
 req=probe()
 d=await BleakScanner.find_device_by_filter(lambda d,a:a.local_name=='Frost' and '03b80e5a-ede8-4b33-a751-6ce34ec4c700' in a.service_uuids,timeout=10)
 assert d,'Frost not found'
 allpk=[];out=[]
 async with BleakClient(d,timeout=15) as c:
  q=asyncio.Queue()
  await c.start_notify(char,lambda _,p:q.put_nowait(bytes(p)))
  await asyncio.sleep(.35)
  for j,row in enumerate(req):
   for h in row.split():
    await c.write_gatt_char(char,bytes.fromhex(h),response=False)
    await asyncio.sleep(.045)
   received=[]
   while True:
    a=await asyncio.wait_for(q.get(),3); received.append(a.hex())
    if a[-1]==247:break
   allpk.extend(received)
   print(j,len(received),'packets',flush=True)
  await c.stop_notify(char)
 out=probe(*allpk)
 assert len(out)==5,out
 import zlib
 a,b,c,d,e=map(bytes.fromhex,out)
 print('BLE',out)
 assert len(a)==28 and a[:4]==bytes([126,48,1,1]) and zlib.crc32(a[4:24])==int.from_bytes(a[24:],'little')
 assert b[:5]==bytes([126,50,1,1,1]) and c[:5]==bytes([126,50,1,2,42])
 assert d==bytes([126,51,1,31]) and e==bytes([126,52,1,31,32,0])
 print('Remote BLE globals, slot lookup, RAM-only chunk OK. No commit.')
asyncio.run(main())
