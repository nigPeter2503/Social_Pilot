const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');
const dir=__dirname,root=path.resolve(dir,'../../../..');
const read=p=>JSON.parse(fs.readFileSync(p,'utf8').replace(/^\uFEFF/,''));
const hash=p=>crypto.createHash('sha256').update(fs.readFileSync(p)).digest('hex');
const final=dir+'/final-f8ccd529';
const e=read(final+'/execution.json');
const earlier=read(dir+'/execution.json');
assert.equal(earlier.source,'19942265e2d9ff15b07ed1d8027a04d4447cf072');
assert.equal(e.source,'f8ccd529a4048d566d0613ff3816e9a05072d096');
assert.equal(e.acceptance,false);assert.equal(e.rc,null);assert.equal(e.locked,false);assert.equal(e.auto,'OFF');
assert.equal(e.required,44);assert.equal(e.optional,2);assert.equal(e.accepted,0);assert.equal(e.metaCalls+e.aiCalls+e.spend,0);
function verifyUnit(receipt,base){
 const totals={tests:0,failures:0,errors:0,skipped:0};
 assert.equal(receipt.unit.source,receipt.source);
 assert.equal(receipt.unit.raw.length,92);
 const paths=new Set();
 for(const s of receipt.unit.raw){
  const file=path.resolve(base,s.file);
  assert.ok(file.startsWith(path.resolve(final)+path.sep),'raw must resolve to retained set');
  assert.ok(!paths.has(file),'duplicate suite reference');paths.add(file);
  assert.equal(hash(file),s.sha256);
  const tag=fs.readFileSync(file,'utf8').match(/<testsuite\b[^>]*>/)[0];
  for(const k of Object.keys(totals)){
   assert.equal(Number(tag.match(new RegExp(`\\b${k}="(\\d+)"`))[1]),s[k],'raw XML count '+s.file);
   totals[k]+=s[k];
  }
 }
 for(const k of Object.keys(totals))assert.equal(receipt.unit[k],totals[k]);
 assert.equal(receipt.unit.suites,paths.size);
 return totals;
}
const totals=verifyUnit(e,final);
assert.deepEqual(verifyUnit(earlier,dir),totals);
assert.equal(earlier.unit.rawStorage.kind,'SHARED_IDENTICAL_BYTES');
assert.deepEqual(earlier.unit.raw.map(s=>s.sha256),e.unit.raw.map(s=>s.sha256));
assert.ok(!fs.existsSync(dir+'/junit'),'duplicate JUnit directory returned');
assert.ok(!fs.existsSync(dir+'/lint-results-debug.xml'),'duplicate lint returned');
for(const [receipt,base] of [[earlier,dir],[e,final]]){
 assert.equal(path.resolve(base,receipt.lint.rawFile),path.resolve(final,'lint-results-debug.xml'));
 assert.equal(hash(path.resolve(base,receipt.lint.rawFile)),receipt.lint.sha256);
}
assert.equal(totals.tests,999);assert.equal(totals.failures+totals.errors+totals.skipped,0);assert.equal(e.unit.suites,92);
assert.equal(e.lint.errors,0);assert.equal(e.artifact.productionReady,false);assert.equal(e.artifact.publishedUrl,null);
assert.notEqual(e.device.status,'PENDING_FINAL_BOOT_CHECK');
const packet=read(root+'/docs/handoffs/tv4-source-inputs-2026-12-22.json');
assert.equal(packet.schemaVersion,1);assert.equal(packet.runtimeAuthority,'BLOCKED');assert.equal(packet.collector.runtimeReady,false);
const g=packet.goal.proposal;assert.equal(g.status,'PROPOSED_UNAPPROVED');assert.equal(g.baseline,null);assert.equal(g.progress,'UNKNOWN');
assert.deepEqual(g.baselineIds,[]);assert.deepEqual(g.currentSampleIds,[]);assert.equal(g.currentAuthorityRevision,null);
assert.equal(g.channelId,packet.channels.find(x=>x.platform==='FACEBOOK').channelId);
assert.equal(g.accountId,packet.channels.find(x=>x.platform==='FACEBOOK').accountId);
assert.equal(g.zoneId,'Asia/Ho_Chi_Minh');assert.equal(g.target,'10');
assert.equal(Date.parse(g.start),Date.parse(g.startLocal));assert.equal(Date.parse(g.end),Date.parse(g.endLocal));
for(const [i,p] of packet.reports.periods.entries()){
 assert.equal(p.zoneId,undefined); // Existing period shape uses the shared report zone.
 assert.equal(Date.parse(p.start),[1795971600000,1796576400000][i]);
 assert.equal(Date.parse(p.end),[1796576400000,1797181200000][i]);
 assert.equal(p.status,'BLOCKED');assert.equal(p.sourceIds,null);assert.equal(p.coverage,null);assert.deepEqual(p.citations,[]);
}
assert.deepEqual(packet.reports.businessDependencies,['SP-046','SP-029']);
const files=read(dir+'/files.json');
assert.equal(files.length,115);
assert.equal(new Set(files.map(f=>f.file)).size,files.length);
for(const f of files){assert.equal(hash(dir+'/'+f.file),f.sha256,'changed evidence '+f.file);}
const actual=[];
function walk(folder,rel=''){
 for(const entry of fs.readdirSync(folder,{withFileTypes:true})){
  const name=rel+entry.name;
  if(entry.isDirectory())walk(folder+'/'+entry.name,name+'/');
  else if(name!=='files.json'&&name!=='verify.cjs')actual.push(name);
 }
}
walk(dir);assert.deepEqual(actual.sort(),files.map(f=>f.file).sort(),'manifest must cover retained files exactly');
const groups=new Set();
for(const s of e.unit.raw){assert.ok(!groups.has(s.sha256),'duplicate raw XML bytes');groups.add(s.sha256);}
const index=read(root+'/docs/evidence/sp-056/evidence-index.json');
assert.equal(index.supplementaryCaptures.runtimePorts20261222.sha256,hash(final+'/execution.json'));
for(const name of ['README.md','runtime-proposal.md','ai-runtime-audit.md']){
 const file=dir+'/'+name;
 for(const m of fs.readFileSync(file,'utf8').matchAll(/\]\(([^)]+)\)/g)){
  if(/^https?:/.test(m[1]))continue;
  assert.ok(fs.existsSync(path.resolve(dir,m[1].split('#')[0])),'missing relative link '+m[1]);
 }
}
console.log(JSON.stringify({status:'PASS',source:e.source,unit:totals,suites:92,sharedRawReceipts:2,removedDuplicateFiles:93,device:e.device,files:files.length,goal:g.status,periods:'P1/P2 BLOCKED',accepted:0,rc:null}));
