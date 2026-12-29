const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');
const receipt=JSON.parse(fs.readFileSync(path.join(__dirname,'receipt.json'),'utf8'));
assert.equal(receipt.acceptance,false);assert.equal(receipt.rc,null);assert.equal(receipt.locked,false);
assert.equal(receipt.metaCalls,0);assert.equal(receipt.paidAiCalls,0);assert.equal(receipt.autoEnabled,false);
assert.equal(receipt.package,'com.socialpilot.app.qa.nghiinboxnav');
assert.equal(receipt.executionSource,'10499c6e5624fae08b6acfa48855f0bd116db23e');
for(const log of receipt.logs){
 const bytes=Buffer.from(fs.readFileSync(path.join(__dirname,log.file),'utf8').replace(/\r\n/g,'\n'));
 assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),log.contentSha256,log.file);
 assert.equal(log.hashNormalization,'UTF8-LF');
}
const final=receipt.logs.find(l=>l.file==='final-device.txt');
assert.equal(final.passed,13);assert.equal(final.failed,0);assert.equal(final.skipped,0);
assert.equal(new Set(final.methods.map(m=>m.class+'#'+m.test)).size,13);
assert(final.methods.some(m=>m.test==='mainNavigationOpensInbox'));
assert(!final.methods.some(m=>m.test==='processRestartRetainsFiltersWithNewPid'));
const phases=['seed.txt','recover.txt'].map(f=>receipt.logs.find(l=>l.file===f));
for(const phase of phases){assert.equal(phase.passed,1);assert.equal(phase.failed,0);assert.equal(phase.skipped,0);}
assert.deepEqual(phases[0].methods,phases[1].methods);
for(const f of ['device.txt','nav-only.txt']){const l=receipt.logs.find(l=>l.file===f);assert.equal(l.processCrashed,true);assert.equal(l.methods.length,0);}
assert.equal(receipt.checks.jvm.failures+receipt.checks.jvm.errors+receipt.checks.jvm.skipped,0);
for(const artifact of receipt.artifacts){assert.match(artifact.sha256,/^[a-f0-9]{64}$/);assert.equal(artifact.committed,false);}
console.log('PASS: LF-normalized log hashes,13 distinct final methods,one restart identity,initial crashes retained,QA/acceptance guards');
