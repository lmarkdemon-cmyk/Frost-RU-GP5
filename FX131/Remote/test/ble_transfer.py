import asyncio,subprocess,json,pathlib
from bleak import BleakClient,BleakScanner
char='7772e5db-3868-4112-a1a9-f2669d106bf3'
def probe(*args):
 return subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.RemoteProbe',*args],text=True).strip().splitlines()
async def main():
 req=subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.TransferTest'],text=True).strip().splitlines()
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
    await asyncio.sleep(.036)
   received=[]
   while True:
    a=await asyncio.wait_for(q.get(),3); received.append(a.hex())
    if a[-1]==247:break
   allpk.extend(received)
   if j%10==0:print('ACK',j,flush=True)
  await c.stop_notify(char)
 out=probe(*allpk)
 assert len(out)==48,len(out)
 it=iter(map(bytes.fromhex,out))
 for kind,size in [(1,400),(2,1048)]:
  assert next(it)==bytes([126,51,1,20+kind])
  for i in range(0,size,32):
   r=next(it)
   assert r==bytes([126,52,1,20+kind])+min(size,i+32).to_bytes(2,'little'),(i,r)
  print('Confirmed RAM only, bytes:',size)
asyncio.run(main())
