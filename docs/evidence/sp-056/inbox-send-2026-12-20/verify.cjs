const assert = require('node:assert/strict');
const fs = require('node:fs');
const crypto = require('node:crypto');
const path = require('node:path');
const r = require('./receipt.json');
const m = require('../matrix.json');
assert.equal(r.id, 'E101');
assert.match(r.sourceHead, /^[a-f0-9]{40}$/);
assert.equal(r.unit.tests, 956);
assert.equal(r.unit.failures + r.unit.errors + r.unit.skipped, 0);
assert.equal(r.instrumentation.tests, 7);
assert.equal(r.lint.errors, 0);
assert.equal(r.liveReplies + r.aiCalls, 0);
assert.equal(r.acceptance, false);
assert.equal(m.rows.filter(x => !x.optional).length, 44);
assert.equal(m.rows.filter(x => x.optional).length, 2);
assert.equal(m.rows.filter(x => x.status === 'ĐẠT').length, 0);
assert.equal(m.rc, null);
assert.equal(m.locked, false);
for (const a of r.artifacts) {
  const b = fs.readFileSync(path.join(__dirname, a.path));
  assert.equal(crypto.createHash('sha256').update(b).digest('hex'), a.sha256);
}
assert.match(fs.readFileSync(path.join(__dirname, 'instrumentation.txt'), 'utf8'), /OK \(7 tests\)/);
assert.match(fs.readFileSync(path.join(__dirname, 'build.txt'), 'utf8'), /BUILD SUCCESSFUL/);
console.log('E101 hashes, tests, fixture boundaries and unchanged acceptance matrix PASS');
