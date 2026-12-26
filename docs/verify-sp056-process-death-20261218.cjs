// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = '6f68ac933b5eff2c0d327d7661285652acd935d5';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto'),assert=require('assert/strict');
const root=path.resolve(__dirname,'..'),folder='docs/evidence/sp-056/process-death-2026-12-18',bytes=f=>fs.readFileSync(path.join(root,f)),read=f=>bytes(f).toString('utf8').replace(/\r\n/g,'\n'),json=f=>JSON.parse(read(f)),hash=b=>crypto.createHash('sha256').update(b).digest('hex'),c=json(folder+'/index-delta.json');
for(const file of ['docs/evidence/sp-056/evidence-index.json','docs/evidence/sp-056/matrix.json','docs/evidence/sp-056/handoff-2026-12-18/index-delta.json','docs/evidence/sp-056/continue-2026-12-18/index-delta.json'])assert.equal(read(file),cp.execFileSync('git',['show',c.historicalBase+':'+file],{cwd:root,encoding:'utf8'}).replace(/\r\n/g,'\n'));
assert.equal(json('docs/evidence/sp-056/evidence-index.json').evidence.length,65);assert.equal(json('docs/evidence/sp-056/matrix.json').rows.length,46);assert.deepEqual(c.evidence.map(e=>e.id),['E073','E074','E075','E076','E077','E078']);
for(const e of c.evidence){assert.equal(hash(bytes(e.capturedFile)),e.contentSha256);const r=json(e.capturedFile);assert.equal(r.actual,'PASS');assert.equal(r.jvm.failures+r.jvm.errors+r.jvm.skipped,0);assert.equal(r.lint.errors,0);assert.equal(r.liveMetaCalls+r.realAiCalls,0);assert.equal(r.acceptance,false);
 if(e.id!=='E078'){assert.equal(hash(JSON.stringify(r.workingTreeManifest)),r.workingTreeManifestSha256);assert.equal(r.productionCodeChanged,false);assert.equal(e.remoteBytesVerified,true);assert.equal(e.devices.length,2);for(const d of e.devices){assert.equal(d.forceStopped,true);assert.notEqual(d.seedPid,d.recoverPid);assert.equal(d.seedPid,d.persistedSeedPid);assert.equal(hash(bytes(d.capturedLog)),d.logSha256);const log=read(d.capturedLog);assert(log.includes('Recover needs persisted seed DB'));assert(log.includes('FAILURES!!!'));assert.equal((log.match(/OK \(1 test\)/g)||[]).length,2);assert(log.includes('qaPid='+d.seedPid));assert(log.includes('qaPid='+d.recoverPid));}}
 else{assert.equal(hash(JSON.stringify(r.manifest)),r.manifestSha256);assert.equal(r.sharedReplyStoreIdentical,true);assert.equal(r.defaultPortsUnavailable,true);assert.equal(r.newMigration,false);for(const d of r.devices){assert.equal(d.passed,31);assert.equal(d.skipped,5);assert.equal(hash(bytes(d.capturedLog)),d.logSha256);const log=read(d.capturedLog);assert(!log.includes('FAILURES!!!'));assert(log.includes('OK (36 tests)'));}assert.equal(r.jvm.tests,1035);}
}
assert.equal(c.rc,null);assert.equal(c.locked,false);assert.equal(c.video,'NOT_RECORDED');console.log(JSON.stringify({status:'PASS',historicalEvidence:65,rows:46,newDelta:6,twoProcessRuns:10,compositionActualTestsPerApi:31,compositionPhaseSkipsPerApi:5,accepted:0,rc:null}));
