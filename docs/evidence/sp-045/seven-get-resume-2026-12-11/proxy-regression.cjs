const fs=require('fs'),net=require('net'),cp=require('child_process'),assert=require('assert');
const root=__dirname;const gate=cp.spawn(process.execPath,[root+'/gate.cjs'],{windowsHide:true,stdio:'ignore'});
const pause=ms=>new Promise(r=>setTimeout(r,ms));
async function exchange(parts){return await new Promise((resolve,reject)=>{const c=net.connect(18888,'127.0.0.1');let out='';c.setTimeout(2000,()=>{c.destroy();reject(Error('Timeout'))});c.on('data',b=>out+=b.toString('ascii'));c.on('error',reject);c.on('end',()=>resolve(out));c.on('connect',async()=>{for(const part of parts){c.write(part);await pause(10)}});});}
const request=authority=>`CONNECT ${authority} HTTP/1.1\r\nHost: ${authority}\r\n\r\n`;
(async()=>{try{for(let i=0;i<40&&!fs.existsSync(root+'/audit.jsonl');i++)await pause(50);const cases=[
 ['direct invalid',[request('sp045-probe.invalid:443')],0],
 ['nested invalid',[request('127.0.0.1:18888')+request('sp045-probe.invalid:443')],1],
 ['fragmented nested invalid',[request('127.0.0.1:18888').slice(0,12),request('127.0.0.1:18888').slice(12),request('sp045-probe.invalid:443')],1],
 ['unarmed Graph',[request('127.0.0.1:18888')+request('graph.facebook.com:443')],1],
 ['excess local wrapper',[request('127.0.0.1:18888')+request('127.0.0.1:18888')],1],
 ['wrong inner port',[request('127.0.0.1:18888')+request('graph.facebook.com:8443')],1]
 ];for(const [name,parts,hops] of cases){const out=await exchange(parts);assert.equal((out.match(/200 Connection Established/g)||[]).length,hops,name);assert.equal((out.match(/403 Forbidden/g)||[]).length,1,name);console.log('PASS '+name);}const audit=fs.readFileSync(root+'/audit.jsonl','utf8');assert(!/GRAPH_TLS_RESERVED|UPSTREAM_CONNECTED/.test(audit));assert(!fs.existsSync(root+'/ledger.json'));console.log('6/6 PASS; only loopback sockets, zero upstream/Meta');}finally{gate.kill();}})().catch(e=>{console.error(e.message);process.exitCode=1});