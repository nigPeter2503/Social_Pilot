// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = 'b79def48722977df3782c35c541ec438f9af8586';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');const root=path.resolve(__dirname,'..'),read=f=>fs.readFileSync(path.join(root,f)),json=f=>JSON.parse(read(f)),hash=b=>crypto.createHash('sha256').update(b).digest('hex'),c=json('docs/evidence/sp-056/main-sync-2026-12-18/index-delta.json');for(const h of c.historicalFiles)assert.equal(hash(read(h.file)),h.sha256);assert.deepEqual(c.evidence.map(e=>e.id),['E079','E080']);for(const e of c.evidence){assert.equal(hash(read(e.capturedFile)),e.contentSha256);const r=json(e.capturedFile);assert.equal(r.actual,'PASS');assert.equal(r.jvm.failures+r.jvm.errors+r.jvm.skipped,0);assert.equal(r.lint.errors,0);assert.equal(r.productionVersion,8);assert.equal(r.newMigration,false);assert.equal(r.defaultGatesChanged,false);assert.equal(r.liveMetaCalls+r.realAiCalls,0);for(const d of r.devices){assert.notEqual(d.seedPid,d.recoverPid);assert.equal(d.seedPid,d.persistedSeedPid);}for(const l of e.logs)assert.equal(hash(read(l.capturedLog)),l.sha256);assert.equal(e.acceptance,false);}assert.equal(json('docs/evidence/sp-056/evidence-index.json').evidence.length,65);assert.equal(json('docs/evidence/sp-056/matrix.json').rows.length,46);assert.equal(c.rc,null);assert.equal(c.locked,false);console.log(JSON.stringify({status:'PASS',newMainSyncEvidence:2,mainVersion:8,canonical:65,rows:46,accepted:0,rc:null}));
