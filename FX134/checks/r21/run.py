"""Run the R21 controller/DSP fixtures on a PC. No device access."""
from pathlib import Path
import argparse,os,sys,subprocess
p=argparse.ArgumentParser()
p.add_argument("frost",type=Path)
p.add_argument("out",type=Path)
p.add_argument("--storage",type=Path,help="optional 33-sector raw backup, read-only")
a=p.parse_args()
here=Path(__file__).resolve().parent
root,out=a.frost.resolve(),a.out.resolve()
out.mkdir(exist_ok=True,parents=True)
cc=os.environ.get('CC','gcc')
for path,name in [('storage.c','storage'),('edit/test.c','edit'),('actions/test.c','actions'),('actions/test.c','fast')]:
    exe=out/(name+'.exe')
    flags=['-DFROST_HOST_FAST_CONTROL'] if name=='fast' else []
    subprocess.run([cc,'-std=c99','-O1','-ffp-contract=off',*flags,'-I',str(root),'-I',str(root/'tests/stubs'),str(here/path),'-lm','-o',str(exe)],check=True)
    subprocess.run([str(exe)]+([str(a.storage)] if name=='storage' and a.storage else []),check=True)
subprocess.run([sys.executable,'-B',here/'display/screens.py',root,out,'--cc',cc],check=True)
