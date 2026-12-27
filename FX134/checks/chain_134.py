"""Render each accessible model and a few mixed chains on the host. No preset I/O."""
import sys,math,json,ctypes as ct
sys.path.insert(0,'Frost/tests')
from test_fx131 import ROOT,build,U,AUDIO,SIGNAL,BLOCK
lib=build(ROOT,'all134')
metadata=json.loads((ROOT/'web/effects.json').read_text(encoding='utf8'))
ids=[idx for group in metadata['picker'] for idx in group if idx!=255]
assert len(ids)==len(set(ids))==134
def run(types):
    lib.chain_init()
    assert lib.chain_configure((U*len(types))(*types),len(types)),('config',types)
    for i,t in enumerate(types):
        assert lib.chain_parameter_count(t)==len(metadata['effects'][str(t)]['params']),t
        assert lib.chain_enable(i,1),(i,t)
    out=AUDIO()
    peak=0.
    for block in SIGNAL:
        assert lib.chain_process_block(block,out,BLOCK),('block',types)
        assert all(math.isfinite(x) for x in out),types
        peak=max(peak,max(abs(x) for x in out))
    assert lib.chain_faults()==0,('faults',types,lib.chain_faults())
    return peak
fails=[]
for idx in ids:
    try:run([idx])
    except AssertionError as e:fails.append(str(e))
print('single',len(ids)-len(fails),fails)
for types in [[133,134,135],[1,130,37,117,121],[30,131,31,120,18],[1,132,2,29,128],[122,87,129,35],[1,30,123,37,124,2,0,17,36]]:
    cost=metadata['dsp']['base']+sum(metadata['effects'][str(t)]['load'] for t in types)
    assert cost<=metadata['dsp']['limit'],(types,cost)
    try:print(types,'peak',run(types))
    except AssertionError as e:fails.append(str(e))
assert not fails,fails
