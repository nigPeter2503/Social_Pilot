const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
const r=require('./receipt.json'),m=require('../matrix.json'),p=require('./process.json');
assert.equal(r.id,'E103');assert.match(r.sourceHead,/^[a-f0-9]{40}$/);
assert.equal(r.unit.tests,967);assert.equal(r.unit.failures+r.unit.errors+r.unit.skipped,0);
assert.equal(r.backend.tests,54);assert.equal(r.backend.failures+r.backend.errors+r.backend.skipped,0);
assert.equal(r.instrumentation.tests,16);assert.equal(r.lint.errors,0);
assert.equal(r.review.state,'APPROVED');assert.equal(r.review.head,'75dd4833d2d3dc6e5892f7aebbaa32fc0610fe9f');
assert.match(r.review.url,/pull\/162#pullrequestreview-\d+$/);
assert.equal(r.liveReplies+r.liveReadbacks+r.aiCalls,0);assert.equal(r.acceptance,false);
assert.match(p.seedPid,/^[0-9]+$/);assert.match(p.restorePid,/^[0-9]+$/);assert.notEqual(p.seedPid,p.restorePid);assert.equal(p.forceStopped,true);
assert.equal(m.rows.filter(x=>!x.optional).length,44);assert.equal(m.rows.filter(x=>x.optional).length,2);
assert.equal(m.rows.filter(x=>x.status==='ĐẠT').length,0);assert.equal(m.rc,null);assert.equal(m.locked,false);
for(const a of r.artifacts){const bytes=fs.readFileSync(path.join(__dirname,a.path));assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),a.sha256);}
for(const [file,count] of [['device.txt',14],['process-seed.txt',1],['process-restore.txt',1]])assert.match(fs.readFileSync(path.join(__dirname,file),'utf8'),new RegExp(`OK \\(${count} tests?\\)`));
for(const file of ['build.txt','test-apk-build.txt','backend.txt'])assert.match(fs.readFileSync(path.join(__dirname,file),'utf8'),/BUILD SUCCESSFUL/);
console.log('E103 artifact hashes, test counts, distinct process PIDs, review and unchanged matrix PASS');
