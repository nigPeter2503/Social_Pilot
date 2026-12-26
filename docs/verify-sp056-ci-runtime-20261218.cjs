// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = '58d0e139613faefe255ec9f8de793e23813fa556';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');const root=path.resolve(__dirname,'..'),read=f=>fs.readFileSync(root+'/'+f),hash=b=>crypto.createHash('sha256').update(b).digest('hex'),r=JSON.parse(read('docs/evidence/sp-056/ci-runtime-2026-12-18/execution.json'));assert.equal(r.id,'E090');assert.equal(r.actual,'PASS');assert.deepEqual(r.devices.map(x=>x.api),[23,36]);for(const d of r.devices){assert.equal(d.actual,'PASS');assert.equal(d.apkSha256,r.apkSha256);assert.equal(d.installed.sha256,r.apkSha256);assert.equal(d.installed.verified,true);assert.equal(d.cleanInstall,true);assert.equal(d.uiNavigationToInternalActivities,true);assert.notEqual(d.restart.beforePid,d.restart.afterPid);assert.equal(d.network.airplaneMode,'1');assert.equal(d.network.wifi,'0');assert.equal(hash(read(d.log)),d.logSha256);assert.deepEqual(d.screens.map(s=>s.label),['welcome','workspace','report','inbox','restart']);for(const s of d.screens){assert.equal(hash(read(s.screenshot)),s.screenshotSha256);assert.equal(hash(read(s.hierarchy)),s.hierarchySha256);}}for(const h of r.historical)assert.equal(hash(read(h.file)),h.sha256);assert.equal(r.acceptance,false);assert.equal(r.accepted,0);assert.equal(r.rc,null);console.log('PASS E090 actual CI binary smoke API23/36; no acceptance promotion');
