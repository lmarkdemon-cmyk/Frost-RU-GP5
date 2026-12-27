const fs=require('fs'),assert=require('assert'),z=require('zlib');
let output;
global.self={postMessage(x){if(x.progress%10===0)console.log(x.progress);if(x.error||x.record)output=x;}};
require('../assets/converter.js');
async function run(data,ext,sz){
 output=null;await self.onmessage({data:{ext,full:process.argv.includes('--full'),name:'TEST',file:Buffer.from(data).toString('base64')}});
 if(!sz)return assert(output.error);
 assert(output.record,JSON.stringify(output));
 let r=Buffer.from(output.record,'base64');assert.equal(r.length,sz);assert.equal(r.readUInt32LE(sz-4),z.crc32(r.subarray(0,-4)));
 assert.equal(r.subarray(0,4).toString(),'TEST');console.log(ext,sz,'OK');fs.writeFileSync('out/check.'+ext,r);return r;
}
(async()=>{
 // Independent mono 48 kHz test impulse. No third-party cabinet file is needed.
 const pcm=Buffer.alloc(2048),wav=Buffer.alloc(44);
 pcm.writeInt16LE(28000,2);pcm.writeInt16LE(-4000,20);
 wav.write('RIFF');wav.writeUInt32LE(36+pcm.length,4);wav.write('WAVEfmt ',8);
 wav.writeUInt32LE(16,16);wav.writeUInt16LE(1,20);wav.writeUInt16LE(1,22);
 wav.writeUInt32LE(48000,24);wav.writeUInt32LE(96000,28);wav.writeUInt16LE(2,32);
 wav.writeUInt16LE(16,34);wav.write('data',36);wav.writeUInt32LE(pcm.length,40);
 fs.mkdirSync('out',{recursive:true});
 await run(Buffer.concat([wav,pcm]),'wav',1048);
 await run(Buffer.alloc(400),'fcm',0);await run('{}','nam',0);await run('broken','wav',0);
 let model={sample_rate:44100,architecture:'WaveNet',config:{layers:[{channels:1,activation:'LeakyReLU',dilations:[1],kernel_sizes:[2]}]},weights:[1,0.1,0.5,0,0.05,0.4,0,0.8,0,1]};
 let r=await run(JSON.stringify(model),'nam',400);await run(r,'fcm',400);
})().catch(e=>{console.error(e);process.exitCode=1});
