"""Run trigger edits in sequence and exercise the packed GP-5 overlay cache."""
from arm_lab import *
import random
table=addr('frost_ovl_modules')
rows=[struct.unpack('<IIII',read(table+i*16,16)) for i in range(109)]
lookup={v[0]:v for v in rows[:101]}
assert tuple(lookup)[-3:]==(133,134,135)
load=addr('frost_load_cost_ram')
costs=struct.unpack('<136H',read(load,272))
assert costs[-3:]==(990,520,580)
assert sum(costs[-3:])+190<=2300
print('Combined estimated admission cost',(190+sum(costs[-3:]))*100,'/ 230000')
# Start all three on a held guitar note through parameter targets only.
for j,fx in enumerate(ids):
    slot=c+256*j
    call('frost_instance_init_workspace',slot,fx,0)
    values(slot+88,[1.,1.])
peaks=[0.0]*3
for frame in range(190):
    xs=[.12*math.sin((64*frame+k)*2*math.pi*110/44100) for k in range(64)]
    values(audio,xs)
    for j in range(3):
        slot=c+256*j
        if frame in [30,150]:values(slot+4,[1.])
        if frame in [36,155] and j:values(slot+4,[0.])
        if frame==100 and not j:values(slot+4,[0.])
        before=struct.unpack('<64f',read(audio,256))
        assert call('frost_instance_process',slot,audio,64)==64
        after=struct.unpack('<64f',read(audio,256))
        assert all(math.isfinite(v) and abs(v)<1.5 for v in after)
        peaks[j]=max(peaks[j],max(abs(l-r) for l,r in zip(before,after)))
        if frame<30:assert after==before
assert min(peaks)>.01,peaks
print('Actual simultaneous block chain and gate edits OK',peaks)
rng=random.Random(134)
routes=[[i] for i in lookup]
routes+=[rng.sample(list(lookup),rng.randint(2,7)) for _ in range(230)]
routes+=[[133,134,135],[135,133],[134,135],[133,134],[133,134,135]]
total=skipped=0
pools=[(addr('frost_ovl_pool'),10496),(addr('frost_ovl_pool2'),7008)]
for chain in routes:
    u.mem_write(c,bytes(0x5000))
    for j,fx in enumerate(chain+[255]*(9-len(chain))):
        store(c+256*j,fx)
        store(types+j*4,fx)
    if not call('frost_ovl_fits_cached',types):
        skipped+=1
        continue
    call('frost_ovl_plan_load',c)
    for j in range(18):
        if not call('frost_ovl_copy_step',1536):break
    else: raise AssertionError('bounded loader')
    assert not word(addr('frost_ovl_overflows')),chain
    ranges=[]
    for fx in chain:
        ks=word(addr('frost_ovl_kernel')+fx*4)
        assert ks&1, (chain,fx)
        found=False
        for typ,a,b,k in rows:
            if typ!=fx:continue
            ram=ks-(k-a)
            if not any(base<=ram and ram+b-a<=base+size for base,size in pools):continue
            if read(ram,b-a)==read(a,b-a):
                ranges.append((ram,ram+b-a))
                found=True
                break
        assert found,(chain,fx,hex(ks))
    ranges.sort()
    assert all(p[1]<=q[0] for p,q in zip(ranges,ranges[1:]))
    total+=1
print('Overlay memory checks only, excluding routing and cost. Verified',total,'sets. Refused',skipped,'sets. No RAM overlaps or copy mismatches.')
