import asyncio,subprocess,json,pathlib
from bleak import BleakClient,BleakScanner
char='7772e5db-3868-4112-a1a9-f2669d106bf3'
def probe(*args):
 return subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.Probe',*args],text=True).strip().splitlines()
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
 assert len(out)==10,out
 chain=bytes.fromhex(out[0]);assert chain[:3]==bytes((126,24,1)) and len(chain)==37
 for i,h in enumerate(out[1:]):
  a=bytes.fromhex(h);assert len(a)==24 and a[:4]==bytes((126,20,1,i)) and a[4]==chain[3+i],(i,h)
 print('OK, 9 slots checked, order',list(chain[12:21]),'types',list(chain[3:12]),'editable',chain[34])
 pathlib.Path('test/observed.json').write_text(json.dumps(dict(replies=out,packets=allpk)))
asyncio.run(main())
