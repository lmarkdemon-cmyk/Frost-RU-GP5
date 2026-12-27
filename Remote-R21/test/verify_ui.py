"""Offline regression suite for the Android editor. Run after build.py."""
import os
from pathlib import Path
import subprocess,sys
os.chdir(Path(__file__).resolve().parents[1])
def run(*args,log=None):
    if log:
        with Path("out",log).open("w",encoding="utf8") as f:
            subprocess.run(args,check=True,stdout=f)
    else:subprocess.run(args,check=True)
run(sys.executable,'-B','test/replay.py')
run("node","test/chocolate-vectors.mjs")
run("node","test/converter.cjs",log="converter-test.log")
output=Path('out/test-classes')
classpath=os.pathsep.join(['out/classes',str(output)])
tests=['SpectrumTest','Fx131Test','Fx134Test','CpGroupsTest','ChocolateTest','TelemetryTest','PresetSyncTest','WireTest','TransferTest']
run("javac","--release","8","-Xlint:-options","-encoding","UTF-8","-cp",classpath,"-d",str(output),*[f"test/{t}.java" for t in tests+["Probe","CabinetBankTest"]])
if len(sys.argv)==2:
    run('java','-cp',classpath,'ru.frost.remote.CabinetBankTest',sys.argv[1])
for test in tests:
    args=['assets/northern-lights.bin'] if test in ('Fx134Test','CpGroupsTest') else []
    run('java','-cp',classpath,'ru.frost.remote.'+test,*args,log=test+'.log')
    print(test, 'passed')
