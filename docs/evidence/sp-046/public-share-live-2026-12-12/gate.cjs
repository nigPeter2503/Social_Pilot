const fs=require('node:fs'),net=require('node:net'),path=require('node:path');
const {sni}=require('../sp045-recheck/graph-proxy.cjs');
const root=__dirname;
const approved=JSON.parse(fs.readFileSync(path.join(root,'approval.json'),'utf8'));
const protocol=require('D:/CNTT/mobile/Social_Pilot-SP046-production/scripts/sp046-public-share-protocol.cjs');
protocol.validateApproval(approved);
const urls=Object.fromEntries(approved.phases.map(p=>[p.id,p.url]));
const ledgerFile=path.join(root,'ledger.json');
let ledger=fs.existsSync(ledgerFile)?JSON.parse(fs.readFileSync(ledgerFile)):[];
protocol.validateLedger(ledger);
function audit(event,extra={}){if(extra.target&&!['graph.facebook.com','sp045-probe.invalid','UNRECOGNIZED','EXCESS_LOCAL_PROXY_HOP'].includes(extra.target))extra.target='OTHER_HOST';if(extra.diagnosticAuthority&&!['graph.facebook.com:443','sp045-probe.invalid:443','127.0.0.1:18888','10.0.2.2:18888'].includes(extra.diagnosticAuthority))extra.diagnosticAuthority='OTHER_AUTHORITY';fs.appendFileSync(path.join(root,'audit.jsonl'),JSON.stringify({at:new Date().toISOString(),event,...extra})+'\n');}
function mode(){try{return JSON.parse(fs.readFileSync(path.join(root,'arm.json')))}catch{return {}}}
function valid(m){
 let passed=ledger.length===0;
 if(!passed)try{const r=JSON.parse(fs.readFileSync(path.join(root,ledger[ledger.length-1].phase+'.json')));passed=r.phasePassed===true&&r.sentRequests===1&&r.admittedOperations===1&&r.networkAttempts===1;}catch{}
 if(ledger.length)try{for(const row of ledger){const r=JSON.parse(fs.readFileSync(path.join(root,row.phase+'.json'))),ready=JSON.parse(fs.readFileSync(path.join(root,row.phase+'-ready.json')));if(r.phase!==row.phase||r.approvedUrl!==row.url||r.pid!==ready.pid||ready.nonce!==row.nonce||r.phasePassed!==true||r.sentRequests!==1||r.admittedOperations!==1||r.networkAttempts!==1||!Number.isSafeInteger(r.receivedAt))return false;row.receivedAt=r.receivedAt;}}catch{return false;}
 return protocol.canArm(m,ledger,approved,passed,Date.now());
}
fs.writeFileSync(path.join(root,'arm.json'),'{}');
net.createServer(client=>{
 client.on('error',()=>client.destroy());client.setTimeout(30000,()=>client.destroy());
 let header=Buffer.alloc(0),hello=Buffer.alloc(0),reservedMode,localHop=false;
 function reject(target){audit('CONNECT_REJECTED_403',{target});client.end('HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n');}
 function handshake(chunk){
  hello=Buffer.concat([hello,chunk]);if(hello.length>131072)return client.destroy();if(hello.length<5)return;
  const length=hello.readUInt16BE(3)+5;if(hello.length<length)return;
  const m=mode();if(!valid(m)||m.nonce!==reservedMode.nonce||sni(hello.subarray(0,length))!=='graph.facebook.com'){audit('TLS_DENIED');return client.destroy();}
  client.pause();client.off('data',handshake);ledger.push({phase:m.phase,url:m.url,nonce:m.nonce,at:new Date().toISOString()});fs.writeFileSync(ledgerFile,JSON.stringify(ledger,null,2));fs.writeFileSync(path.join(root,'arm.json'),'{}');
  audit('GRAPH_TLS_RESERVED',{phase:m.phase,url:m.url,nonce:m.nonce,total:ledger.length});
  const upstream=net.connect({host:'graph.facebook.com',port:443});upstream.setTimeout(30000,()=>upstream.destroy());upstream.on('error',()=>{audit('UPSTREAM_FAILED',{phase:m.phase});client.destroy()});client.on('close',()=>upstream.destroy());upstream.on('close',()=>client.destroy());
  upstream.on('connect',()=>{audit('UPSTREAM_CONNECTED',{phase:m.phase});upstream.write(hello);client.pipe(upstream);upstream.pipe(client);client.resume()});
 }
 function connect(chunk){
  header=Buffer.concat([header,chunk]);if(header.length>8192)return client.destroy();const end=header.indexOf('\r\n\r\n');if(end<0)return;
  client.pause();client.off('data',connect);const match=/^CONNECT ([A-Za-z0-9.:[\]-]+):443 HTTP\/1\.[01]$/.exec(header.subarray(0,end).toString('ascii').split('\r\n')[0]);
  const target=match?match[1]:'UNRECOGNIZED',m=mode(); const line=header.subarray(0,end).toString('ascii').split('\r\n')[0]; const authority=/^CONNECT ([A-Za-z0-9.:[\]-]+):(\d{1,5}) HTTP\/1\.[01]$/.exec(line); audit('CONNECT_OBSERVED',{target,diagnosticAuthority:authority?authority[1]+':'+authority[2]:'OTHER_METHOD_OR_FORMAT'});
  // Emulator -http-proxy wraps the explicit Android proxy socket. Terminate that
  // single local wrapper here; no upstream/socket is opened for this hop.
  if(authority && ['127.0.0.1:18888','10.0.2.2:18888'].includes(authority[1]+':'+authority[2])){
   if(localHop)return reject('EXCESS_LOCAL_PROXY_HOP');
   localHop=true; audit('LOCAL_PROXY_HOP_UNWRAPPED');
   const rest=header.subarray(end+4);header=Buffer.alloc(0);
   client.write('HTTP/1.1 200 Connection Established\r\n\r\n');
   client.on('data',connect);if(rest.length)connect(rest);client.resume();return;
  }
  if(target!=='graph.facebook.com'||!valid(m))return reject(target);
  reservedMode=m;client.write('HTTP/1.1 200 Connection Established\r\n\r\n');client.on('data',handshake);const rest=header.subarray(end+4);header=null;if(rest.length)handshake(rest);client.resume();
 }
 client.on('data',connect);
}).listen(18888,'127.0.0.1',()=>audit('LISTENING_DENY_DEFAULT'));
