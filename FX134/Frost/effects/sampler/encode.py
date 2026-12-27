"""Build an IMA 4-bit mono bank from an existing Fart Lab audio directory.
Run with python encode.py path/to/assets/audio (requires NumPy). The checked-in
bank is sufficient to compile the player without the original library."""
from pathlib import Path
import sys, wave, hashlib, json, numpy as np
here = Path(__file__).resolve().parent
root = Path(sys.argv[1])
manifest = json.loads((root/'manifest.json').read_bytes())
step = [7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767]
words=[]; offsets=[]; info=[]
t=np.arange(-49,50);fir=.43*np.sinc(t*.43)*np.blackman(t.size);fir/=sum(fir)
for group,take,title in [(1,0,'Басовый'),(0,0,'Хлопок'),(0,1,'Тягучий'),(0,3,'Короткий'),(1,1,'Урчащий'),(1,2,'Лягушка')]:
    v=manifest['presets'][group]['variants'][take]
    assert len(v['parts'])==1 and v['parts'][0]['speed']==1
    original=next(s for s in manifest['sources'] if s['file']==v['parts'][0]['source'])
    assert original['license']=='CC0-1.0'
    assert hashlib.sha256((root/'source'/original['file']).read_bytes()).hexdigest()==original['sha256']
    with wave.open(str(root/v['file']),'rb') as w:
        assert (w.getsampwidth(),w.getnchannels(),w.getframerate())==(2,1,44100)
        pcm=w.readframes(w.getnframes())
    assert hashlib.sha256(pcm).hexdigest()==v['sha256Pcm']
    signal=np.frombuffer(pcm,'<i2').astype(float)/32768
    # Anti-alias before decimation. Keep a short lead and fade at both ends.
    x=np.convolve(signal,fir,'same')[::2]
    active=np.where(abs(x)>.018*max(abs(x)))[0]
    x=x[max(0,int(active[0])-62):int(active[-1])+1+260]
    x-=np.mean(x); x[:50]*=np.linspace(0,1,50);x[-120:]*=np.linspace(1,0,120)
    x*=min(.73/max(abs(x)),.144/np.sqrt(np.mean(x*x)))
    data=np.rint(x*32767).astype(int)
    offsets.append((len(words),len(data)))
    pred=idx=0;decoded=[]
    for i,a in enumerate(data):
        if i%8==0:words.append(0)
        dist=int(a)-pred; sign=8 if dist<0 else 0
        base=step[idx]
        q=min(7,abs(dist)*4//base)
        d=(base>>3)+(base if q&4 else 0)+(base>>1 if q&2 else 0)+(base>>2 if q&1 else 0)
        pred=max(-32768,min(32767,pred+(-d if sign else d)))
        idx=max(0,min(88,idx+(-1 if q<4 else 2*(q-3))))
        words[-1]|=(q|sign)<<(4*(i%8));decoded.append(pred)
    dec=np.array(decoded,dtype='<i2')
    snr=10*np.log10(np.mean(data**2)/np.mean((data-dec)**2))
    assert snr>11 and max(abs(dec.astype(int)))<32500 and len(data)<65536
    env=np.array([np.sqrt(np.mean(r.astype(float)**2)) for r in np.array_split(dec,40)])
    info.append(dict(name=title,frames=len(data),wave=np.rint(25*np.sqrt(env/max(env))).astype(int).tolist(),
        sha256=hashlib.sha256(dec.tobytes()).hexdigest(),file=original['file']))
    print(title,original['file'],round(len(data)/22.05),'ms',round(snr,2),'dB')
assert len(words)<11520
lines=['/* Six 22.05 kHz IMA streams. Lengths in frames, offsets in packed words. */',
       'static const unsigned short sample_info[6][2] FX_BANK_DATA = {'+','.join('{%du,%du}'%p for p in offsets)+'};',
       'static const unsigned short sample_steps[89] FX_BANK_DATA = {'+','.join(map(str,step))+'};',
       'static const unsigned int sample_words[%d] FX_BANK_DATA = {'%len(words)]
lines+=[''.join('0x%08xu,'%n for n in words[j:j+8]) for j in range(0,len(words),8)]+['};']
(here/'bank.h').write_text('\n'.join(lines)+'\n',encoding='ascii')
(here/'bank.json').write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf8')
print('Packed samples',len(words)*4,'bytes, plus',24+178,'bytes for tables.')
