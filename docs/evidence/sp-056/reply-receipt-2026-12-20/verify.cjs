const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const crypto=require('node:crypto');
const r=require('./receipt.json');
const m=require('../matrix.json');
assert.equal(r.id,'E102');assert.match(r.sourceHead,/^[a-f0-9]{40}$/);
assert.equal(r.unit.tests,959);assert.equal(r.unit.failures+r.unit.errors+r.unit.skipped,0);
assert.equal(r.instrumentation.tests,13);assert.equal(r.instrumentation.fixture,true);
assert.equal(r.lint.errors,0);assert.equal(r.liveReplies+r.liveReadbacks+r.aiCalls,0);
assert.equal(r.acceptance,false);assert.equal(m.rc,null);assert.equal(m.locked,false);
assert.equal(m.rows.filter(x=>!x.optional).length,44);
assert.equal(m.rows.filter(x=>x.optional).length,2);
assert.equal(m.rows.filter(x=>x.status==='ĐẠT').length,0);
for(const a of r.artifacts){const bytes=fs.readFileSync(path.join(__dirname,a.path));assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),a.sha256);}
assert.match(fs.readFileSync(path.join(__dirname,'instrumentation.txt'),'utf8'),/OK \(13 tests\)/);
assert.match(fs.readFileSync(path.join(__dirname,'build.txt'),'utf8'),/BUILD SUCCESSFUL/);
console.log('E102 tests, artifact hashes and unchanged acceptance matrix PASS');
