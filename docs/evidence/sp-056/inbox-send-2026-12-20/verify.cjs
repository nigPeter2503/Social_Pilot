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
const {execFileSync} = require('node:child_process');
const pinned = require('./git-hashes.json');
const repository = path.resolve(__dirname, '../../../..');
assert.deepEqual(pinned.artifacts.map(a=>a.path), r.artifacts.map(a=>a.path));
for (const a of pinned.artifacts) {
 const file = path.posix.join('docs/evidence/sp-056/inbox-send-2026-12-20',a.path);
 // The original blob is also in the current tree: works with a depth-1 checkout, without fetching history.
 assert.equal(execFileSync('git',['rev-parse','HEAD:'+file],{cwd:repository,encoding:'utf8'}).trim(),a.gitBlob);
 const blob = execFileSync('git',['cat-file','blob',a.gitBlob],{cwd:repository});
 assert.equal(crypto.createHash('sha256').update(blob).digest('hex'),a.sha256);
 const working = fs.readFileSync(path.join(__dirname,a.path));
 const text = new TextDecoder('utf-8',{fatal:true}).decode(blob);
 assert.ok(!text.includes('\r'), 'Pinned logs must be LF UTF-8');
 assert.ok(working.equals(blob) || working.equals(Buffer.from(text.replace(/\n/g,'\r\n'))),
  'Content changed beyond LF/CRLF checkout: '+a.path);
 // Preserve and verify the originally captured CRLF receipt, without rewriting old evidence.
 const original = r.artifacts.find(x=>x.path===a.path);
 assert.equal(crypto.createHash('sha256').update(Buffer.from(text.replace(/\n/g,'\r\n'))).digest('hex'),original.sha256);
}
assert.match(fs.readFileSync(path.join(__dirname, 'instrumentation.txt'), 'utf8'), /OK \(7 tests\)/);
assert.match(fs.readFileSync(path.join(__dirname, 'build.txt'), 'utf8'), /BUILD SUCCESSFUL/);
console.log('E101 hashes, tests, fixture boundaries and unchanged acceptance matrix PASS');
