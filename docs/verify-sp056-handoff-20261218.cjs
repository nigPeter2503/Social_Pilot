// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = 'fe733a93482484564ff6f1b47b95f193ef75f959';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto'),assert=require('assert/strict');
const root=path.resolve(__dirname,'..'),read=f=>fs.readFileSync(path.join(root,f),'utf8').replace(/\r\n/g,'\n'),json=f=>JSON.parse(read(f)),hash=s=>crypto.createHash('sha256').update(s).digest('hex');
const d=json('docs/evidence/sp-056/handoff-2026-12-18/index-delta.json'),prior=f=>cp.execFileSync('git',['show',d.historicalBase+':'+f],{cwd:root,encoding:'utf8'}).replace(/\r\n/g,'\n');
for(const f of ['docs/evidence/sp-056/matrix.json','docs/evidence/sp-056/evidence-index.json'])assert.equal(read(f),prior(f));
assert.equal(json('docs/evidence/sp-056/evidence-index.json').evidence.length,65);assert.equal(json('docs/evidence/sp-056/matrix.json').rows.length,46);assert.deepEqual(d.evidence.map(e=>e.id),['E066','E067']);
for(const e of d.evidence){const text=read(e.file),c=JSON.parse(text);assert.equal(hash(text),e.contentSha256);assert.equal(cp.execFileSync('git',['rev-parse',e.sourceSha+':'+e.file],{cwd:root,encoding:'utf8'}).trim(),e.gitBlob);assert.equal(e.url,'https://github.com/nigPeter2503/Social_Pilot/blob/'+e.sourceSha+'/'+e.file);assert.equal(c.comment.author,'nigPeter2503');assert.equal(c.androidSourceSha,null);assert.equal(c.apkSha256,null);assert.equal(c.independentlyRun,false);assert.equal(c.acceptance,false);assert.equal(c.containsCopiedNativeIds,false);assert.equal(c.additionalLivePermission,false);assert.equal(e.actualExecutionSource,null);assert.equal(e.acceptance,false);}
for(const a of d.requirementsAssociation){assert.equal(a.associationOnly,true);assert.equal(a.acceptance,false);assert(a.requirements.every(id=>json('docs/evidence/sp-056/matrix.json').rows.some(r=>r.id===id)));}
assert.equal(d.rc,null);assert.equal(d.locked,false);assert.equal(d.video,'NOT_RECORDED');console.log(JSON.stringify({status:'PASS',historicalEvidence:65,deltaEntries:2,rows:46,acceptance:false,rc:null,locked:false}));
