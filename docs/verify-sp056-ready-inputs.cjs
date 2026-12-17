const fs=require('fs'),path=require('path'),crypto=require('crypto'),cp=require('child_process'),assert=require('assert/strict');
const root=path.resolve(__dirname,'..'),folder='docs/evidence/sp-056/updates-2026-12-17';
const read=f=>fs.readFileSync(path.join(root,f),'utf8').replace(/\r\n/g,'\n');
const json=f=>JSON.parse(read(f)),hash=text=>crypto.createHash('sha256').update(text).digest('hex');
const capture=json(folder+'/capture.json'),matrix=json('docs/evidence/sp-056/matrix.json'),index=json('docs/evidence/sp-056/evidence-index.json');
assert.equal(matrix.rc,null);assert.equal(matrix.locked,false);assert.equal(capture.acceptance,false);assert.equal(capture.sumAcrossBranches,false);
const oldMatrix=JSON.parse(cp.execFileSync('git',['show',capture.sourceBaseSha+':docs/evidence/sp-056/matrix.json'],{cwd:root,encoding:'utf8'}));
const oldIndex=JSON.parse(cp.execFileSync('git',['show',capture.sourceBaseSha+':docs/evidence/sp-056/evidence-index.json'],{cwd:root,encoding:'utf8'}));
assert.deepEqual(matrix.rows,oldMatrix.rows);assert.equal(hash(JSON.stringify(matrix.rows)),capture.initialRowsHash);
assert.deepEqual(index.evidence.slice(0,oldIndex.evidence.length),oldIndex.evidence);assert.equal(hash(JSON.stringify(oldIndex.evidence)),capture.initialEvidenceHash);
assert.equal(capture.artifacts.length,6);assert.equal(new Set(index.evidence.map(e=>e.id)).size,index.evidence.length);
for(const a of capture.artifacts){const text=read(a.capturedFile),entry=index.evidence.find(e=>e.id===a.id),r=JSON.parse(text);
 assert.equal(hash(text),a.contentSha256);assert.equal(entry.contentSha256,a.contentSha256);assert.equal(entry.sourceSha,a.sourceSha);
 assert.equal(a.remoteBytesVerified,true);assert.equal(a.acceptance,false);assert.equal(a.runtime,'NOT_RUN');assert.equal(a.sumWithOtherRuns,false);
 assert(a.url.endsWith('/blob/'+a.sourceSha+'/'+a.file));assert(/^[a-f0-9]{40}$/.test(a.gitBlob));
 if(a.id==='E050'){assert.equal(r.counts.tests,865);assert.equal(r.roomRun,false);assert.equal(r.runtimeBinding,false);}
 else {assert.equal(r.actual,'PASS');assert.equal(r.jvm.failures+r.jvm.errors+r.jvm.skipped,0);assert.equal(r.device,'NOT_RUN_TESTS_FIXTURES_ONLY');assert.equal(r.realAi,'NOT_RUN');assert.equal(hash(JSON.stringify(r.workingTreeManifest)),r.workingTreeManifestSha256);}
 assert(matrix.readyInputMappings.some(m=>m.evidence===a.id&&m.acceptance===false&&m.runtime==='NOT_RUN'));
}
const storyboard=json(folder+'/storyboard-steps.json'),manifest=json(folder+'/handoff-manifest.json');
assert.equal(storyboard.video,'NOT_RECORDED');assert.equal(storyboard.steps.length,44);
assert.deepEqual(storyboard.steps.map(s=>s.requirement).sort(),matrix.rows.filter(r=>!r.optional).map(r=>r.id).sort());
for(const s of storyboard.steps){assert(s.clickSteps.length&&s.input&&s.expected&&s.provider&&s.sourceKind);assert.equal(s.status,'PREPARED_NOT_RECORDED_WAIT_RC_OR_GATE');assert.equal(s.evidenceToCapture.actual,null);assert.equal(s.rc,null);assert.equal(s.ownerSignoff,null);assert(s.rerecordOn.length);}
assert.equal(manifest.products.length,8);assert.equal(manifest.rc,null);assert.equal(manifest.locked,false);assert.equal(manifest.video.status,'NOT_RECORDED');assert.equal(manifest.video.url,null);assert.equal(manifest.video.openedBy,null);
assert(Object.values(manifest.ownerSignoff).every(v=>v===null));assert.equal(manifest.android.apkSha256,null);assert.equal(manifest.backend.httpsEndpoint,null);
for(const file of [folder+'/README.md','docs/sp-056-storyboard.md','docs/sp-056-working-matrix.md'])for(const match of read(file).matchAll(/\]\(([^)]+)\)/g)){const target=match[1];if(!/^https?:/.test(target))assert(fs.existsSync(path.resolve(root,path.dirname(file),target.split('#')[0])),file+' missing '+target);}
console.log(JSON.stringify({status:'PASS',sources:6,preservedEvidence:oldIndex.evidence.length,totalEvidence:index.evidence.length,storyboardSteps:44,products:8,rc:null,locked:false,video:'NOT_RECORDED',accepted:0}));
