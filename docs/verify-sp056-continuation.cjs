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
check(index.length===76&&packet.evidence.length===11,'historical plus continuation counts');
for(const id of packet.evidence){
 const e=index.find(e=>e.id===id);check(e,'missing evidence '+id);
 check(e.hashNormalization==='UTF8-LF','normalization '+id);
 const bytes=Buffer.from(read(e.capturedFile).replace(/\r\n/g,'\n'),'utf8');
 check(crypto.createHash('sha256').update(bytes).digest('hex')===e.contentSha256,'SHA256 '+id);
 check(crypto.createHash('sha1').update(Buffer.from('blob '+bytes.length+'\0')).update(bytes).digest('hex')===e.gitBlob,'Git blob '+id);
 check(e.url.endsWith('/blob/'+e.sourceSha+'/'+e.file)&&e.acceptance===false&&e.rc===null&&!e.sumWithOtherBranches,'source/boundary '+id);
}
check(packet.runs.every(r=>r.executionSource!==r.documentaryHead),'execution/documentary source');
check(packet.runs.length===9&&packet.runs.every(r=>['success','in_progress','queued','NOT_RUN_NO_PR'].includes(r.ci)),'explicit CI status');
check(packet.currentRoomVersion===11&&packet.runs.find(r=>r.task==='4').status==='DRAFT_NAVIGATION_GATE','release gates');
const followup=packet.followups.find(r=>r.task==='4b');
check(followup.executionSource!==followup.documentaryHead&&followup.ci==='success'&&followup.status==='OFFLINE_REVIEW_READY','latest Inbox CI/review gate');
check(packet.latestTaskStates['4'].status==='OFFLINE_REVIEW_READY'&&followup.initialCrashesRetained,'latest Inbox status');
const nav=JSON.parse(read(dir+'/inbox-navigation-receipt.json'));
const final=nav.logs.find(l=>l.file==='final-device.txt');
check(final.passed===13&&final.failed===0&&final.skipped===0&&nav.acceptance===false,'navigation final results');
check(['device.txt','nav-only.txt'].every(f=>nav.logs.some(l=>l.file===f&&l.processCrashed&&l.methods.length===0)),'pre-method crashes retained');
check(packet.runs.filter(r=>r.pr).every(r=>r.ci==='success'),'exact-head CI must be verified');
check(packet.actualHours==='chưa có số liệu'&&packet.runs.every(r=>r.sumAcrossSources!==true),'no inferred hours or totals');
check(packet.runs.every(r=>r.sp.every(sp=>/^SP-\d{3}$/.test(sp))),'canonical SP identifiers');
const schema=JSON.parse(read(dir+'/room12-receipt.json'));
check(schema.groups.some(g=>g.passed===51&&g.skipped===2)&&schema.groups.some(g=>g.passed===17&&g.skipped===0),'preserve actual Room12 method counts');
check(packet.historicalAvd.initialInboxSkipAndSeedFailureRetained&&packet.historicalAvd.cleanQaRequired&&!packet.historicalAvd.sumAcrossSources,'historical QA preconditions');
for(const file of [dir+'/README.md','docs/handoffs/sp056-recipient-handoff-2026-12-18.md','docs/sp-056-working-matrix.md']){
 for(const m of read(file).matchAll(/\]\(([^)]+)\)/g)){
  if(!/^https?:/.test(m[1]))check(fs.existsSync(path.resolve(root,path.dirname(file),m[1].split('#')[0])),'missing link '+m[1]);
 }
}
console.log('Continuation packet: hashes, source links, local links, duplicates and acceptance guards PASS');
