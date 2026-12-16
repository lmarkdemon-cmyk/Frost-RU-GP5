import sys,zlib
sys.path.insert(0,'../OpenGP5/tools')
import gp5tool as g
ports=g.MidiPorts()
ns=[n for n in ports.names() if g.is_pedal_port(n)]
assert len(ns)==1,ns
link=ports.open(ns[0])
try:
 for q in [[126,48],[126,50,1,1],[126,50,1,63],[126,50,2,1],[126,50,2,42],[126,24]]:
  r=bytes(g.ask(link,q,q[:2],2));print(q,r.hex())
  assert r[2]==1 and len(r)=={48:28,50:26,24:37}[q[1]]
  if q[1]==48:assert zlib.crc32(r[4:24])==int.from_bytes(r[24:],'little')
finally:link.close()
