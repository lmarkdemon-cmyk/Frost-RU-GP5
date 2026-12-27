// Cross-check independent Java codec against the unmodified Frost Studio implementation.
import fs from 'node:fs';
const src=fs.readFileSync('test/chocolate.js','utf8');
const c=await import('data:text/javascript;base64,'+Buffer.from(src).toString('base64'));
const hex=a=>Buffer.from(a).toString('hex');
const rows=[], samples=[
 {kind:'none'},{kind:'prev'},{kind:'next'},{kind:'tuner',mode:'toggle'},{kind:'bypass',mode:'toggle'},
 {kind:'block',mode:'toggle',block:9},{kind:'block',mode:'on',block:6},
 {kind:'ctl'},{kind:'param',block:9,knob:7,value:42,value2:98},
 {kind:'scene',blocks:[1,3,4,6]},{kind:'scene',upper:true,blocks:[7,9]},
 {kind:'preset',preset:60},{kind:'midi',type:1,d1:91,d2:127}
];
for(let j=0;j<samples.length;j++){
 const actions=Array.from({length:13},(_,i)=>samples[(3*i+j)%samples.length]);
 const original=Uint8Array.from({length:417*4},(_,i)=>(i*197+37+j)%256), next=original.slice();
 const base=c.recordAddress(0,j%8);
 for(let i=0;i<4;i++){
  const r=c.gestureRecord(i,{tap:actions[3*i],double:actions[3*i+1],hold:actions[3*i+2],
    pair:i===1?actions[12]:null,joins:i===2&&actions[12].kind!=='none'});
  next.set(c.buildRecord(original.slice(i*417,(i+1)*417),r),417*i);
 }
 const group=j%8;
 rows.push([group,hex(actions.flatMap(c.actionBytes)),hex(original),hex(next),
    hex(c.whoRequest()),hex(c.readRequest(base,417)),hex(c.writeRequest(base,Array.from(next.slice(0,417))))].join(' '));
}
fs.mkdirSync('out',{recursive:true});fs.writeFileSync('out/chocolate.txt',rows.join('\n'));
fs.writeFileSync('out/chocolate.bin',c.defaultMemory());
