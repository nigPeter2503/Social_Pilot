const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto'),assert=require('node:assert/strict');
const cp=require('node:child_process');
const root=path.resolve(__dirname,'..'),dir='docs/evidence/sp-056/execution-2026-12-29';
const normalize=s=>s.replace(/^\uFEFF/,'').replace(/\r\n/g,'\n');
const read=f=>fs.readFileSync(path.join(root,f),'utf8'),json=f=>JSON.parse(normalize(read(f)));
const p=json(dir+'/packet.json'),index=json('docs/evidence/sp-056/evidence-index.json'),matrix=json('docs/evidence/sp-056/matrix.json');
assert.equal(p.acceptance,false);assert.equal(p.rc,null);assert.equal(p.locked,false);assert.equal(p.video,'NOT_RECORDED');assert.equal(p.actualHours,null);
assert.deepEqual([p.required,p.B,p.N,p.optional],[44,33,11,2]);
assert.deepEqual(p.statusCounts,{accepted:0,partial:19,blocked:5,unconcluded:20});
assert.equal(matrix.rows.filter(x=>!x.optional).length,44);assert.equal(matrix.rows.filter(x=>x.optional).length,2);
assert.equal(index.evidence.length,76);assert.equal(new Set(index.evidence.map(x=>x.id)).size,76);
assert.equal(p.mainRoomVersionAtLastFetch,12);assert.equal(p.tasks.length,9);
assert.equal(new Set(p.tasks.map(x=>x.task)).size,9);assert(p.tasks.every(x=>!x.acceptance&&!x.sumAcrossSources));
for(const t of p.tasks){if(t.executionSource)assert.match(t.executionSource,/^[a-f0-9]{40}$/);if(t.documentaryHead)assert.notEqual(t.executionSource,t.documentaryHead);}
assert.equal(p.captures.length,15);
function validateCaptures(captures,transform=s=>s){
 assert.equal(new Set(captures.map(x=>x.capturedFile)).size,captures.length,'duplicate captured file');
 for(const c of captures){
  assert.equal(c.hashNormalization,'UTF8-LF');assert.equal(c.acceptance,false);assert.equal(c.rc,null);assert.equal(c.sumAcrossSources,false);
  assert.match(c.sourceSha,/^[a-f0-9]{40}$/);
  if(c.file)assert.equal(c.url,`https://github.com/nigPeter2503/Social_Pilot/blob/${c.sourceSha}/${c.file}`);
  const bytes=Buffer.from(normalize(transform(read(c.capturedFile))));
  assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),c.contentSha256,'content SHA256 '+c.capturedFile);
  assert.equal(crypto.createHash('sha1').update(Buffer.from(`blob ${bytes.length}\0`)).update(bytes).digest('hex'),c.gitBlob,'Git blob '+c.capturedFile);
  if(c.file){const source=normalize(cp.execFileSync('git',['show',c.sourceSha+':'+c.file],{cwd:root,encoding:'utf8'}));assert.equal(source,bytes.toString('utf8'),'pinned source object '+c.capturedFile);}
 }
}
validateCaptures(p.captures);validateCaptures(p.captures,s=>normalize(s).replace(/\n/g,'\r\n'));
assert.throws(()=>validateCaptures([...p.captures,p.captures[0]]),/duplicate captured file/);
assert.throws(()=>validateCaptures(p.captures,s=>s+'actual content mutation\n'),/content SHA256/);
for(const c of p.ci){assert.equal(c.lastReadChecks.length,4);assert(c.lastReadChecks.every(x=>x.conclusion==='success'&&x.head===c.head));}
const receipt4=json(dir+'/t4-goal13-receipt.json'),receipt5=json(dir+'/t5-review-receipt.json'),receipt6=json(dir+'/t6-composition-receipt.json');
assert.equal(receipt4.checks.device.passed,82);assert.equal(receipt4.checks.device.skipped,3);
assert.equal(receipt5.checks.deviceOriginal.passed,20);assert.equal(receipt5.checks.probe.expectedRegressionFailure,1);
assert.equal(receipt6.checks.device.passed,44);assert.equal(receipt6.checks.device.skipped,0);
const follow3=json(dir+'/t3-reapproval-followup.json'),follow4=json(dir+'/t4-retirement-followup.json'),follow6=json(dir+'/t6-dependency-followup.json');
assert.equal(follow3.checks.red.failed,5);assert.equal(follow3.checks.green.passed,39);assert.equal(follow3.checks.testApkByteIdenticalRedGreen,true);
assert.equal(follow4.checks.red.failed,4);assert.equal(follow4.checks.green.passed,86);assert.equal(follow4.checks.green.skipped,3);
assert.equal(follow6.checks.device.passed,50);assert.equal(follow6.factoryProductionChanged,false);
assert.equal(p.avdCleanup.stopped,true);assert.equal(p.avdCleanup.argsVerified,true);
const source=json('docs/handoffs/tv4-source-binding-2026-12-29/packet.json');
for(const key of ['goalId','goalRevision','start','end','concreteRuntimeInputs','draftsSelectionToPrepared','committedUpdateBinding'])assert.equal(source.goal[key],null);
for(const row of [source.goal.baseline,source.goal.current])assert(Object.values(row).every(x=>x===null));
assert.equal(source.schemaStatus.report14Registered,false);assert.equal(source.report.ai.paidCallsRun,0);assert.equal(source.report.ai.taskPermit,null);
assert.equal(p.publication.snapshotBeforeContainingCommit,true);
assert.equal(p.publication.status,'VALIDATED_PUBLICATION_SNAPSHOT');
assert.equal(p.publication.fullValidator,'PASS');assert.equal(p.publication.portability,'PASS');
assert.equal(index.supplementaryCaptures.execution20261229.sha256,crypto.createHash('sha256').update(normalize(read(dir+'/packet.json'))).digest('hex'));
for(const file of [dir+'/README.md','docs/handoffs/tv4-source-binding-2026-12-29/README.md','docs/handoffs/sp056-recipient-handoff-2026-12-18.md','docs/sp-056-working-matrix.md'])
 for(const match of read(file).matchAll(/\]\(([^)]+)\)/g))if(!/^https?:/.test(match[1]))assert(fs.existsSync(path.resolve(root,path.dirname(file),match[1].split('#')[0])),'missing local link '+match[1]);
console.log('Execution followup PASS:15 pinned source/hash/link/count/null/gate captures;LF+CRLF;real edits and duplicates rejected;exact-head CI and publication boundary.');
