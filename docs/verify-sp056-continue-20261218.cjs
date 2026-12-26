// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = '8852aaca765af506529d5f3549db73d41fc3247d';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto'),assert=require('assert/strict');
const root=path.resolve(__dirname,'..'),read=f=>fs.readFileSync(path.join(root,f),'utf8').replace(/\r\n/g,'\n'),json=f=>JSON.parse(read(f)),hash=s=>crypto.createHash('sha256').update(s).digest('hex'),c=json('docs/evidence/sp-056/continue-2026-12-18/index-delta.json');
for(const file of ['docs/evidence/sp-056/evidence-index.json','docs/evidence/sp-056/matrix.json','docs/evidence/sp-056/handoff-2026-12-18/index-delta.json'])assert.equal(read(file),cp.execFileSync('git',['show',c.historicalBase+':'+file],{cwd:root,encoding:'utf8'}).replace(/\r\n/g,'\n'));
assert.equal(json('docs/evidence/sp-056/evidence-index.json').evidence.length,65);assert.equal(json('docs/evidence/sp-056/matrix.json').rows.length,46);assert.deepEqual(c.evidence.map(e=>e.id),['E068','E069','E070','E071','E072']);
for(const e of c.evidence){const text=read(e.capturedFile),r=JSON.parse(text);assert.equal(hash(text),e.contentSha256);assert.equal(e.url,'https://github.com/nigPeter2503/Social_Pilot/blob/'+e.sourceSha+'/'+e.file);assert.equal(r.actual,'PASS');assert.equal(hash(JSON.stringify(r.workingTreeManifest)),e.sourceManifestSha256);assert.equal(r.jvm.failures+r.jvm.errors+r.jvm.skipped,0);assert.equal(r.lint.errors,0);assert.equal(e.remoteBytesVerified,true);assert.equal(e.processDeathTested,false);assert.equal(r.productionSchemaRegistered,false);assert.equal(r.liveMetaCalls+r.realAiCalls,0);for(const d of e.devices){const log=read(d.capturedFile);assert.equal(hash(log),d.sha256Utf8Lf);assert(log.includes('OK ('+d.tests+' tests)'));assert(!log.includes('FAILURES!!!'));assert.equal(d.skipped,0);}assert.equal(e.acceptance,false);}
assert.equal(c.rc,null);assert.equal(c.locked,false);assert.equal(c.video,'NOT_RECORDED');console.log(JSON.stringify({status:'PASS',historicalEvidence:65,preservedQaDelta:2,newRuntimeDelta:5,rows:46,rc:null,locked:false,accepted:0}));
