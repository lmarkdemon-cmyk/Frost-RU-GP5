"""Run from any directory. Pass SDK checkout root (parent of MVsB1_Base_SDK).
Requires Python 3.10+, GCC and JDK 17+. Never opens a physical port.
"""
from pathlib import Path
import sys, os, subprocess, tempfile
here = Path(__file__).resolve().parent
tools = here.parent
root = tools.parent.parent
app = tools.parent / 'platform/nds32'
bt = app/'bt'
def run(*args):
    subprocess.run(args, check=True, cwd=root)

if __name__ == "__main__":
    if len(sys.argv) != 2 or not (Path(sys.argv[1])/'MVsB1_Base_SDK').is_dir():
        sys.exit("Pass the SDK checkout directory containing MVsB1_Base_SDK")
    sdk = Path(sys.argv[1]).resolve()
    py = sys.executable
    run(py, '-B', root/'verify.py')
    with tempfile.TemporaryDirectory(prefix='r15-') as tmp:
        tmp = Path(tmp)
        run(py, '-B', tools/'pack_intro.py', app/'intro.h', tmp/'intro.h')
        if (tmp/'intro.h').read_bytes() != (app/'intro_packed.h').read_bytes():
            sys.exit('R15 intro does not match source')
        for name, sources in [('intro', []), ('bt_pcm', [bt/'bt_pcm.c'])]:
            exe = tmp/(name + ('.exe' if os.name == 'nt' else ''))
            run('gcc', '-std=c99', '-O2', '-Wall', '-Wextra', '-Werror',
                '-I'+str(app), '-I'+str(bt), tools/('test_'+name+'.c'), *sources, '-o', exe)
            run(exe)
    run(py, '-B', tools/'test_r15_status.py', '-v')
    run(py, '-B', here/'check_radio.py', root, sdk)
    run(py, '-B', here/'check_remote.py', root, sdk)
    print('All R15 host tests passed')
