# Opt-in transient hardware check. Always issue OFF when we issued ON.
import sys,struct,time
sys.path.insert(0,'../ru-build/stage-bp/tools')
import gp5_link as g,mido
from bleak import BleakClient,BleakScanner
import asyncio,subprocess
char='7772e5db-3868-4112-a1a9-f2669d106bf3'
def probe(*args):
 return subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.MeterProbe',*args],text=True).strip().splitlines()
def usb():
 l=g.open_link()
 try:
  time.sleep(.12)
  r=g.raw(l,struct.pack('<HHIII',0x7f4b,16,1,0x3baad301,0),wait_ms=80)
  assert r and r[0]==1
  return struct.unpack('<HHIIIIIff',bytes(r[1]))[5]
 finally:l.close()
async def main():
 assert sys.argv[1:]==['--toggle'] and usb()==0
 req=probe();start,stop=map(bytes.fromhex,probe('cc'))
 d=await BleakScanner.find_device_by_filter(lambda d,a:a.local_name=='Frost' and '03b80e5a-ede8-4b33-a751-6ce34ec4c700' in a.service_uuids,timeout=8)
 assert d
 sent=False
 try:
  async with BleakClient(d,timeout=12) as c:
   q=asyncio.Queue()
   await c.start_notify(char,lambda _,p:q.put_nowait(bytes(p)))
   async def observe():
    packets=[]
    for row in req:
     for h in row.split():
      await c.write_gatt_char(char,bytes.fromhex(h),response=False)
      await asyncio.sleep(.036)
     while True:
      a=await asyncio.wait_for(q.get(),2);packets.append(a.hex())
      if a[-1]==247:break
    r=probe(*packets);print(r,flush=True);return r[1]
   await asyncio.sleep(.3)
   assert 'active=false' in await observe()
   try:
    sent=True
    await c.write_gatt_char(char,start,response=False)
    await asyncio.sleep(.45)
    assert 'active=true' in await observe()
   finally:
    await c.write_gatt_char(char,stop,response=False)
    await asyncio.sleep(.5)
   assert 'active=false' in await observe()
   await c.stop_notify(char)
 finally:
  if sent:
   if usb()!=0:
    with mido.open_output(next(i for i in mido.get_output_names() if 'GP-5 Open FW' in i)) as out:
     out.send(mido.Message('control_change',channel=0,control=86,value=0));time.sleep(.65)
   assert usb()==0;print('USB confirmed OFF')
asyncio.run(main())
