const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');

const packet = require('./supplement.json');
const evidenceRoot = path.resolve(__dirname, '..');
const matrix = require('../matrix.json');
const rows = matrix.rows.filter(row => !row.optional);
assert.equal(rows.length, 44);
assert.equal(matrix.rows.length - rows.length, 2);
assert.equal(rows.filter(row => row.status === 'ĐẠT').length, 0);
for (const doc of [matrix, packet]) {
  assert.equal(doc.rc, null);
  assert.equal(doc.locked, false);
}
assert.equal(packet.videoRecorded, false);
assert.equal(packet.acceptance, false);

// Count evidence definitions, never references in README, reviews or captured timelines.
const priorIds = new Set();
for (const file of fs.readdirSync(evidenceRoot, { recursive: true })) {
 const filename = path.join(evidenceRoot, file);
 if (filename.startsWith(__dirname + path.sep) || !file.endsWith('.json') || !fs.statSync(filename).isFile()) continue;
 const document = JSON.parse(fs.readFileSync(filename, 'utf8'));
 for (const entry of Array.isArray(document.evidence) ? document.evidence : []) {
  if (/^E\d{3}$/.test(entry.id)) priorIds.add(entry.id);
 }
}
const verifiedBytes = process.argv[2] ? JSON.parse(fs.readFileSync(process.argv[2], 'utf8')) : null;
for (const [name, artifact] of Object.entries(packet.artifacts)) {
  assert.match(artifact.sourceSha, /^[a-f0-9]{40}$/);
  assert.match(artifact.contentSha256, /^[a-f0-9]{64}$/);
  assert.ok(artifact.url.endsWith('/blob/' + artifact.sourceSha + '/' + artifact.file));
  if (verifiedBytes) {
    assert.equal(typeof verifiedBytes[name], 'string');
    const bytes = Buffer.from(verifiedBytes[name], 'base64');
    assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'), artifact.contentSha256);
    assert.equal(execFileSync('git', ['hash-object', '--stdin'], { input: bytes }).toString().trim(), artifact.blobSha);
  }
}

const entries = new Map();
for (const entry of packet.evidence) {
  assert.match(entry.id, /^E\d{3}$/);
  assert.ok(!priorIds.has(entry.id) && !entries.has(entry.id), 'duplicate evidence ID ' + entry.id);
  entries.set(entry.id, entry);
  assert.equal(entry.acceptance, false);
  assert.match(entry.executionSourceSha, /^[a-f0-9]{40}$/);
  assert.ok(entry.checked.length && entry.pending.length);
  for (const id of entry.requirements ?? []) assert.ok(rows.some(row => row.id === id), id);
  for (const id of entry.artifactIds) assert.equal(packet.artifacts[id].sourceSha, entry.sourceSha);
}
assert.deepEqual(entries.get('E091').requirements, ['F3.N1']);
assert.deepEqual(entries.get('E092').requirements, ['F1.B1']);
const smoke = entries.get('E093');
assert.deepEqual(smoke.workItems, ['SP-052', 'SP-058']);
assert.equal(smoke.kind, 'OWNER_REPORT_ONLY');
assert.deepEqual(smoke.artifactIds, []);
assert.match(smoke.reportUrl, /#issuecomment-\d+$/);
assert.deepEqual([smoke.reported.jvm, smoke.reported.api36], [913, 25]);
const api23 = entries.get('E094');
assert.deepEqual(api23.supportsEvidence, ['E091', 'E092', 'E093']);
assert.deepEqual(api23.workItems, smoke.workItems);
assert.equal(api23.executionSourceSha, smoke.executionSourceSha);
assert.deepEqual(api23.reported, {
  api23Passed: 11, versionCode: 1, installMode: 'SAME_PACKAGE_SAME_VERSION_CODE_REINSTALL',
  api36RunnerTotal: 25, api36NoOp: 1
});
assert.equal(api23.artifactIds.length, 5);
if (verifiedBytes) {
  const readArtifact = name => Buffer.from(verifiedBytes[name], 'base64').toString('utf8');
  const receipt = JSON.parse(readArtifact('SP058-QA-receipt.json'));
  assert.equal(receipt.source, api23.executionSourceSha);
  assert.equal(receipt.android.package, 'com.socialpilot.app.sp047qa');
  assert.equal(receipt.android.api23.versionCode, api23.reported.versionCode);
  assert.equal(receipt.android.api23.smokeTests, api23.reported.api23Passed);
  for (const hash of [receipt.android.sha256, receipt.android.signerSha256, receipt.backend.sha256]) {
    assert.match(hash, /^[a-f0-9]{64}$/);
  }
  assert.ok(Object.values(receipt.release).every(value => value === null));
  assert.match(readArtifact('SP058-API23-retry.txt'), /API23 QA file marker retained/);
  assert.match(readArtifact('SP058-API23-retry.txt'), /Status: ok/);
  assert.match(readArtifact('SP058-API23-smoke.txt'), /OK \(11 tests\)/);
}
console.log(JSON.stringify({ evidence: entries.size, required: rows.length, optional: 2, accepted: 0,
  artifactBytesVerified: verifiedBytes ? Object.keys(packet.artifacts).length : 0, rc: null, locked: false, videoRecorded: false }));
