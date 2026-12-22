import asyncio,subprocess
from bleak import BleakClient,BleakScanner
char='7772e5db-3868-4112-a1a9-f2669d106bf3'
def probe(*args):
 return subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.MeterProbe',*args],text=True).strip().splitlines()
async def main():
 req=probe()
 d=await BleakScanner.find_device_by_filter(lambda d,a:a.local_name=='Frost' and '03b80e5a-ede8-4b33-a751-6ce34ec4c700' in a.service_uuids,timeout=7)
 if not d:print("No advertising Frost, may already be connected");return
 async with BleakClient(d,timeout=12) as c:
  q=asyncio.Queue()
  await c.start_notify(char,lambda _,p:q.put_nowait(bytes(p)))
  await asyncio.sleep(.35)
  for _ in range(3):
   packets=[]
   for row in req:
    for h in row.split():
     await c.write_gatt_char(char,bytes.fromhex(h),response=False)
     await asyncio.sleep(.036)
    while True:
     a=await asyncio.wait_for(q.get(),2);packets.append(a.hex())
     if a[-1]==247:break
   print(probe(*packets),flush=True)
   await asyncio.sleep(.3)
  await c.stop_notify(char)
asyncio.run(main())
