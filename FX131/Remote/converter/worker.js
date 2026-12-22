import {convert} from '../../Frost-RU/web/converter/convert.js';
import {convertIr} from '../../Frost-RU/web/ir.js';
import {crc32} from '../../Frost-RU/web/converter/record.js';
let last=-1;
function progress(v){v=Math.floor(v);if(v!==last){last=v;self.postMessage({progress:v})}}
self.onmessage=async ({data:{file,ext,name,full}})=>{
 try {
  const raw=atob(file), bytes=new Uint8Array(raw.length);
  for(let i=0;i<raw.length;i++)bytes[i]=raw.charCodeAt(i);
  let r;
  if(ext==='wav'){
    if(bytes.length<44)throw Error('Неверный формат WAV');
    r=convertIr(bytes,name).record;
  }else if(ext==='nam'){
    let d=JSON.parse(new TextDecoder().decode(bytes));
    let model=d;
    if(d.architecture==='SlimmableContainer'){
      let subs=d.config.submodels;model=(subs.find(s=>s.max_value>1)||subs[subs.length-1]).model;
    }
    const l=model.config?.layers?.[0], rate=model.sample_rate||d.sample_rate||48000;
    if(!l||!Number.isInteger(l.channels)||l.channels<1||l.channels>32||!Array.isArray(l.dilations)||l.dilations.length>64||
       l.dilations.some(x=>!Number.isInteger(x)||x<1||x>32768)||!Array.isArray(l.kernel_sizes)||l.kernel_sizes.some(x=>!Number.isInteger(x)||x<1||x>64)||
       !Number.isFinite(rate)||!(rate>=8000&&rate<=96000)||!Number.isInteger(l.head?.kernel_size??1)||(l.head?.kernel_size??1)<1||(l.head?.kernel_size??1)>64||l.dilations.reduce((n,d,j)=>n+d*((l.kernel_sizes[j]||1)-1),0)*l.channels>2000000||!(model.weights||[]).every(Number.isFinite))throw Error('Нужен совместимый NAM A2 WaveNet.');
    r=(await convert(d,name,{steps:full?1500:120,trainSeconds:full?90:18},e=>progress(e.stage==='teacher'?40*e.progress:e.stage==='baseline'?41:e.stage==='refine'?42+56*e.step/e.steps:99))).record;
  }else if(ext==='fcm'){
    if(bytes.length!==400||crc32(bytes.subarray(0,396))!==new DataView(bytes.buffer).getUint32(396,true))throw Error('Повреждён FCM или неверная длина файла.');
    r=bytes;
  }else throw Error('Выбери .nam, .fcm или .wav');
  const dv=new DataView(r.buffer,r.byteOffset,r.length);
  if(r.length===400){
    for(let i=16;i<28;i+=4)if(dv.getUint32(i,true)>4)throw Error('Неверная структура FCM');
    for(let i=28;i<396;i+=4)if(!Number.isFinite(dv.getFloat32(i,true)))throw Error('Неверные коэффициенты FCM');
  }
  r.fill(0,0,16);r.set(new TextEncoder().encode(name).subarray(0,15));
  dv.setUint32(r.length-4,crc32(r.subarray(0,-4)),true);
  self.postMessage({record:btoa(String.fromCharCode(...r))});
 }catch(e){self.postMessage({error:(ext==='nam'?'Ожидается NAM A2 WaveNet. ':'')+String(e.message||e).slice(0,190)})}
};
