"""After build.py, exercise the same Java classes as the APK. Optional WAV exports."""
from pathlib import Path
import os, sys, subprocess, tempfile, wave
root = Path(__file__).resolve().parents[1]
os.chdir(root)
if os.getenv("JAVA_HOME"):
    os.environ["PATH"] = str(Path(os.environ["JAVA_HOME"])/"bin")+os.pathsep+os.environ["PATH"]
sdk = Path(os.getenv("ANDROID_HOME") or Path.home()/"AppData/Local/Android/Sdk")
jar = sdk/"platforms"/os.getenv("FROST_PLATFORM","android-33")/"android.jar"
out = root/"out"/"musictest"
out.mkdir(parents=True,exist_ok=True)
cp = os.pathsep.join(map(str,[root/"out"/"classes",out,jar]))
tests = ["DrumTest","StylesTest","MixerTest","LoopTest","SongTest","FootTest","FretNotesTest"]
def run(*args):
    subprocess.run(list(map(str,args)),check=True)
run("javac","-encoding","UTF-8","--release","8","-Xlint:-options","-cp",cp,"-d",out,
    *["test/"+name+".java" for name in tests+["StudioDemos","DrumDemo"]])
for t in tests:
    run("java","-Xmx128m","-cp",cp,"ru.frost.remote."+t)
if "--demos" in sys.argv:
    folder = Path(tempfile.mkdtemp(prefix="demo-",dir=out))
    run("java","-Xmx128m","-cp",cp,"ru.frost.remote.StudioDemos",folder)
    for name,seconds in [("Frost-1.4-Rock-Am-100.wav",96),("Frost-1.4-Blues-A-12-8.wav",112)]:
        with wave.open(str(folder/name),"rb") as f:
            assert f.getnframes()==seconds*44100 and (f.getsampwidth(),f.getframerate(),f.getnchannels())==(2,44100,2)
            f.setpos(f.getnframes()-1)
            assert f.readframes(1)==bytes(4)
    print(folder)
