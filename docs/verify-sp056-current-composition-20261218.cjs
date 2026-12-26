// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = '808dab6c05c1cd24f96f1c021983bac1b79c9669';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');const root=path.resolve(__dirname,'..'),bytes=f=>fs.readFileSync(path.join(root,f)),hash=b=>crypto.createHash('sha256').update(b).digest('hex'),c=JSON.parse(bytes('docs/evidence/sp-056/current-composition-2026-12-18/execution.json'));assert.equal(c.id,'E081');assert.equal(c.actual,'PASS');assert.equal(c.jvm.failures+c.jvm.errors+c.jvm.skipped,0);assert.equal(c.lint.errors,0);assert.equal(c.inputs.publishedHeads.length,5);assert.equal(hash(JSON.stringify(c.manifest)),c.manifestSha256);for(const h of c.historicalFiles)assert.equal(hash(bytes(h.file)),h.sha256);for(const d of c.devices){assert.equal(d.passed,31);assert.equal(d.skipped,5);assert.equal(hash(bytes(d.file)),d.sha256);}assert.equal(c.sharedReplyStoreIdentical,true);assert.equal(c.defaultPortsUnavailable,true);assert.equal(c.newMigration,false);assert.equal(c.acceptance,false);assert.equal(c.rc,null);assert.equal(c.locked,false);assert.equal(c.liveMetaCalls+c.realAiCalls,0);console.log(JSON.stringify({status:'PASS',currentComposition:c.jvm,devicePassesPerApi:31,phaseSkipsPerApi:5,canonical:65,rows:46,accepted:0}));
