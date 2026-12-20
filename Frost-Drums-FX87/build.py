from pathlib import Path as P
import argparse,json,sys,os,subprocess as sp,zipfile,hashlib
parser=argparse.ArgumentParser()
parser.add_argument('--ir2',type=P,help='Package a local IR2_Celestion_2048.zip for personal use')
options=parser.parse_args()
archive=options.ir2.resolve() if options.ir2 else None
base=P(__file__).resolve().parent
os.chdir(base)
sdk=P(os.getenv('ANDROID_HOME') or P.home()/'AppData/Local/Android/Sdk')
bt=sdk/'build-tools'/os.getenv('FROST_BT','33.0.2')
android=sdk/'platforms'/os.getenv('FROST_PLATFORM','android-33')/'android.jar'
if os.getenv('JAVA_HOME'):
 os.environ['PATH']=str(P(os.environ['JAVA_HOME'])/'bin')+os.pathsep+os.environ['PATH']
if not android.is_file() or not (bt/'aapt2.exe').is_file():sys.exit('Check ANDROID_HOME, FROST_PLATFORM and FROST_BT.')
def run(*args):
 sp.run(list(map(str,args)),check=True)
for d in ['assets','out','out/classes','out/dex','dist']:P(d).mkdir(exist_ok=True,parents=True)
if P('assets/ir2.bin').exists():sys.exit('Remove assets/ir2.bin and supply the private WAV archive via --ir2')
if archive:
 run(sys.executable,'-B','tools/pack_ir2.py',archive,'out/ir2.bin')
for f in P('out/classes').rglob('*.class'):f.unlink()
if P('../Frost-FX87/web/effects.json').exists():
 sys.path.insert(0,'../Frost-FX87/tools')
 import pedal_ru
 P('assets/effects.json').write_bytes(P('../Frost-FX87/web/effects.json').read_bytes())
 ru=dict(r.split('|',1) for r in pedal_ru.strings.splitlines())
 ru.update({'PATTERN':'Рисунок','SOFT':'Сглаживание','CRUSH':'Прореживание','BITS':'Потеря бит','TEMPO':'Темп','FUZZ':'Фузз','FREQ':'Частота'})
 P('assets/ru.json').write_text(json.dumps(ru,ensure_ascii=False,indent=1),encoding='utf8')
run(bt/'aapt2.exe','compile','--dir','res','-o','out/res.zip')
run(bt/'aapt2.exe','link','-I',android,'--manifest','AndroidManifest.xml','-A','assets','-o','out/base.apk','out/res.zip')
run('javac','-encoding','UTF-8','--release','8','-Xlint:-options','-classpath',android,'-d','out/classes',*P('src').rglob('*.java'))
run('jar','cf','out/java.jar','-C','out/classes','.')
run('java','-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--min-api','23','--lib',android,'--output','out/dex','out/java.jar')
with zipfile.ZipFile('out/base.apk','a') as a:
 a.write('out/dex/classes.dex','classes.dex',zipfile.ZIP_DEFLATED)
 if archive:a.write('out/ir2.bin','assets/ir2.bin',zipfile.ZIP_DEFLATED)
run(bt/'zipalign.exe','-f','4','out/base.apk','out/aligned.apk')
signer=bt/'lib/apksigner.jar'
apk=P('dist/Frost-Drums-1.4.0'+('-IR2' if archive else '')+'.apk')
local=P(os.getenv('FROST_SIGN_DIR','.local-signing'))
if os.getenv('FROST_SIGN_DIR') and not (local/'drums.p12').exists():
 sys.exit('Configured signing directory is missing the update key.')
local.mkdir(exist_ok=True)
ks=local/'drums.p12'
pw=local/'drums.pass'
if not ks.exists():
 import secrets
 if not pw.exists():pw.write_text(secrets.token_hex(28)+'\n',encoding='ascii')
 run('keytool','-genkeypair','-keystore',ks,'-alias','drums','-storetype','PKCS12',
     '-storepass:file',pw,'-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Frost Drums Local')
run('java','-jar',signer,'sign','--ks',ks,'--ks-key-alias','drums','--ks-pass','file:'+str(pw),'--v4-signing-enabled','false','--out',apk,'out/aligned.apk')
run('java','-jar',signer,'verify','--verbose',apk)
run(bt/'zipalign.exe','-c','4',apk)
with zipfile.ZipFile(apk) as a:
 assert not a.testzip()
 assert a.read('assets/virtuosity.fdk')==P('assets/virtuosity.fdk').read_bytes()
 assert ('assets/ir2.bin' in a.namelist())==bool(archive)
 if archive:assert a.read('assets/ir2.bin')==P('out/ir2.bin').read_bytes()
 assert a.read('assets/gp5-frost.png')==P('assets/gp5-frost.png').read_bytes()
 assert all(i in a.namelist() for i in ['classes.dex','AndroidManifest.xml','assets/ru.json','assets/effects.json','assets/converter.js','assets/Frost-LICENSE.txt'])
 cat=json.loads(a.read('assets/effects.json'))
 assert len(cat['effects'])==87
 print('catalog verified',len(cat['effects']))
print(apk,apk.stat().st_size,hashlib.sha256(apk.read_bytes()).hexdigest())

