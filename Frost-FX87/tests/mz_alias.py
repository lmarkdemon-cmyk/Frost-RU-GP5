"""Single-tone illustration only. Output frequencies at 44.1 kHz."""
import math,cmath,json
from test_mz import lib,process,ROOT
c=lib()
fs=44100
x=[.25*math.sin(2*math.pi*6000*n/fs) for n in range(2*fs)]
def db(y,f):
 a=cmath.exp(-2j*math.pi*f/fs)
 z=0j
 for v in y[-fs:]:z=z*a+v
 return 20*math.log10(max(abs(z)/fs,1e-15))
result={}
for i in [81,82,83]:
 y=process(c,i,x,(80,0,0,1000,0,50))
 # harmonic 5 of 6 kHz folds to 14.1 kHz when processed at 44.1 kHz.
 result[i]=round(db(y,14100)-db(y,6000),2)
print(result)
(ROOT/'build'/'alias84.json').write_text(json.dumps(result))

