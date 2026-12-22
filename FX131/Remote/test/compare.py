from pathlib import Path
import subprocess,sys
sys.path.insert(0,'../OpenGP5/tools')
import gp5tool
rows=subprocess.check_output(['java','-cp','test/classes','ru.frost.remote.WireTest'],text=True).splitlines()
print(rows[0])
for row,p in zip(rows[1:],[[126,21,3,1,186,255],[126,22,3,1],[126,23,3,68]],strict=True):
 raw,*packets=row.split()
 assert bytes.fromhex(raw)==bytes(gp5tool.build_sysex(1,0,p))
 out=[]
 for packet in packets:
  after=False
  for b in bytes.fromhex(packet)[1:]:
   if b>=128 and not after:after=True;continue
   after=False;out.append(b)
 assert bytes(out)==bytes.fromhex(raw) and len(packets)==2
 print('Command',hex(p[1]),'matches OpenGP5 and BLE parser')
