from pathlib import Path as P
import argparse,json,sys,os,subprocess as sp,zipfile,hashlib,zlib
parser=argparse.ArgumentParser()
bank=parser.add_mutually_exclusive_group()
bank.add_argument('--ir2',type=P,help='Package a local IR2_Celestion_2048.zip for personal use')
bank.add_argument('--ir2-apk',type=P,help='Reuse the nine IR2 records in an earlier personal APK')
options=parser.parse_args()
source=options.ir2 or options.ir2_apk
archive=source.resolve() if source else None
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
if options.ir2_apk:
 with zipfile.ZipFile(archive) as old:
  entry=old.getinfo('assets/ir2.bin')
  if entry.file_size!=9*1048:sys.exit('Invalid IR2 bank length')
  data=old.read(entry)
 records=[data[i:i+1048] for i in range(0,len(data),1048)]
 if len({r[16:-4] for r in records})!=9 or any(zlib.crc32(r[:-4])!=int.from_bytes(r[-4:],'little') for r in records):
  sys.exit('Invalid IR2 record or duplicate cabinet')
 P('out/ir2.bin').write_bytes(data)
elif archive:
 run(sys.executable,'-B','tools/pack_ir2.py',archive,'out/ir2.bin')
for f in P('out/classes').rglob('*.class'):f.unlink()
def verify_cat(blob,n,hidden):
 obj=json.loads(blob)
 assert set(obj['effects'])==set(map(str,range(n)))
 ids=[i for group in obj['picker'] for i in group if i!=255]
 assert set(ids)==set(range(n))-hidden and len(ids)==len(set(ids))
 assert max(len(e['params']) for e in obj['effects'].values())<=(10 if n>=133 else 8)
for name,n in [('effects.json',136),('effects131.json',133),('effects87.json',87)]:
 verify_cat(P('assets',name).read_bytes(),n,{38,57} if n>87 else set())
# Mobile labels also cover the legacy catalog and full-length parameter names.
assert json.loads(P('assets/ru.json').read_text('utf8'))['VOWEL']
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
apk=P('dist/Frost-Remote-R21-1.5.0'+('-IR2' if archive else '')+'.apk')
local=P(os.getenv('FROST_SIGN_DIR','.local-signing'))
if os.getenv('FROST_SIGN_DIR') and not (local/'remote-r21.p12').exists():
 sys.exit('Configured signing directory is missing the update key.')
local.mkdir(exist_ok=True)
ks=local/'remote-r21.p12'
pw=local/'remote-r21.pass'
if not ks.exists():
 import secrets
 if not pw.exists():pw.write_text(secrets.token_hex(28)+'\n',encoding='ascii')
 run('keytool','-genkeypair','-keystore',ks,'-alias','remote-r21','-storetype','PKCS12',
     '-storepass:file',pw,'-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Frost Remote R21 Local')
run('java','-jar',signer,'sign','--ks',ks,'--ks-key-alias','remote-r21','--ks-pass','file:'+str(pw),'--v4-signing-enabled','false','--out',apk,'out/aligned.apk')
run('java','-jar',signer,'verify','--verbose',apk)
run(bt/'zipalign.exe','-c','4',apk)
with zipfile.ZipFile(apk) as a:
 assert not a.testzip()
 assert ('assets/ir2.bin' in a.namelist())==bool(archive)
 if archive:assert a.read('assets/ir2.bin')==P('out/ir2.bin').read_bytes()
 assert a.read('assets/gp5-frost.png')==P('assets/gp5-frost.png').read_bytes()
 assert all(i in a.namelist() for i in ['classes.dex','AndroidManifest.xml','assets/ru.json','assets/effects.json','assets/converter.js','assets/Frost-LICENSE.txt'])
 cat=json.loads(a.read('assets/effects.json'))
 verify_cat(a.read('assets/effects.json'),136,{38,57})
 verify_cat(a.read('assets/effects131.json'),133,{38,57})
 assert len(a.read('assets/northern-lights.bin'))==3924
 assert a.read('assets/northern-lights.bin')==P('assets/northern-lights.bin').read_bytes()
 verify_cat(a.read('assets/effects87.json'),87,set())
 print('FX134 + FX131 + FX87 catalogs verified')
print(apk,apk.stat().st_size,hashlib.sha256(apk.read_bytes()).hexdigest())

