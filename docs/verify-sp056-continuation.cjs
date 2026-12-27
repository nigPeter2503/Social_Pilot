const fs=require('fs'),path=require('path'),crypto=require('crypto');
const root=path.resolve(__dirname,'..');
const read=f=>fs.readFileSync(path.join(root,f),'utf8');
const check=(v,m)=>{if(!v)throw Error(m)};
const dir='docs/evidence/sp-056/continuation-2026-12-27';
const packet=JSON.parse(read(dir+'/packet.json'));
const index=JSON.parse(read('docs/evidence/sp-056/evidence-index.json')).evidence;
check(packet.acceptance===false&&packet.rc===null&&packet.locked===false&&packet.video==='NOT_RECORDED','acceptance boundary');
check(packet.required===44&&packet.B===33&&packet.N===11&&packet.optional===2,'requirement totals');
check(new Set(index.map(e=>e.id)).size===index.length,'duplicate evidence');
check(index.length===68&&packet.evidence.length===3,'historical plus continuation counts');
for(const id of packet.evidence){
 const e=index.find(e=>e.id===id);check(e,'missing evidence '+id);
 check(e.hashNormalization==='UTF8-LF','normalization '+id);
 const bytes=Buffer.from(read(e.capturedFile).replace(/\r\n/g,'\n'),'utf8');
 check(crypto.createHash('sha256').update(bytes).digest('hex')===e.contentSha256,'SHA256 '+id);
 check(crypto.createHash('sha1').update(Buffer.from('blob '+bytes.length+'\0')).update(bytes).digest('hex')===e.gitBlob,'Git blob '+id);
 check(e.url.endsWith('/blob/'+e.sourceSha+'/'+e.file)&&e.acceptance===false&&e.rc===null&&!e.sumWithOtherBranches,'source/boundary '+id);
}
check(packet.runs.every(r=>r.executionSource!==r.documentaryHead&&r.ci==='success'),'execution/documentary source');
check(packet.historicalAvd.initialInboxSkipAndSeedFailureRetained&&packet.historicalAvd.cleanQaRequired&&!packet.historicalAvd.sumAcrossSources,'historical QA preconditions');
for(const file of [dir+'/README.md','docs/handoffs/sp056-recipient-handoff-2026-12-18.md','docs/sp-056-working-matrix.md']){
 for(const m of read(file).matchAll(/\]\(([^)]+)\)/g)){
  if(!/^https?:/.test(m[1]))check(fs.existsSync(path.resolve(root,path.dirname(file),m[1].split('#')[0])),'missing link '+m[1]);
 }
}
console.log('Continuation packet: hashes, source links, local links, duplicates and acceptance guards PASS');
