const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const matrix = require('../matrix.json');
const previous = require('../owner-qa-2026-12-19/supplement.json');
const packet = require('./supplement.json');

const rows = matrix.rows.filter(row => !row.optional);
assert.equal(rows.length, 44);
assert.equal(matrix.rows.length - rows.length, 2);
assert.equal(rows.filter(row => row.status === 'ĐẠT').length, 0);
assert.equal(matrix.rc, null);
assert.equal(matrix.locked, false);
assert.equal(packet.rc, null);
assert.equal(packet.locked, false);
assert.equal(packet.acceptance, false);
assert.equal(packet.videoRecorded, false);

const paths = process.argv.slice(2);
assert.ok(paths.length === 0 || paths.length === 3, 'Pass all three checkout paths in order: #149 #150 #151');
const checkouts = new Map([149, 150, 151].map((pr, index) => [pr, paths[index]]));
const evidenceIds = new Set(previous.evidence.map(entry => entry.id));
const bytesByName = new Map();
for (const { id, pr, head, requirements, artifacts } of packet.evidence) {
  assert.match(id, /^E\d{3}$/);
  assert.ok(!evidenceIds.has(id), 'duplicate evidence ID ' + id);
  evidenceIds.add(id);
  assert.ok(checkouts.has(pr), 'unexpected PR');
  assert.match(head, /^[a-f0-9]{40}$/);
  assert.ok(requirements.length > 0);
  for (const requirement of requirements) assert.ok(rows.some(row => row.id === requirement), requirement);
  for (const artifact of artifacts) {
    assert.match(artifact.sha256, /^[a-f0-9]{64}$/);
    assert.equal(artifact.url, `https://github.com/nigPeter2503/Social_Pilot/blob/${head}/${artifact.path}`);
    if (paths.length === 0) continue;
    const bytes = execFileSync('git', ['-C', checkouts.get(pr), 'show', `${head}:${artifact.path}`]);
    assert.equal(createHash('sha256').update(bytes).digest('hex'), artifact.sha256, artifact.path);
    bytesByName.set(artifact.path.split('/').at(-1), bytes.toString('utf8'));
  }
}
assert.equal(evidenceIds.size - previous.evidence.length, 3);

if (paths.length > 0) {
  const inbox = JSON.parse(bytesByName.get('inbox-receipt.json'));
  assert.equal(inbox.data, 'SYNTHETIC');
  assert.deepEqual([inbox.main.passedExecutions, inbox.composer.passedExecutions], [12, 2]);
  assert.equal(inbox.main.pidChangedAsserted, true);
  assert.equal(inbox.main.providerCallsAcrossApp, null);
  assert.equal(inbox.composer.providerCalls, 0);
  assert.equal(inbox.composer.replySends, 0);
  assert.equal(inbox.live.status, 'BLOCKED');
  const goal = bytesByName.get('goal-green-api36.txt');
  assert.equal((goal.match(/OK \(6 tests\)/g) ?? []).length, 1);
  assert.equal((goal.match(/OK \(1 test\)/g) ?? []).length, 2);
  const ai = JSON.parse(bytesByName.get('results.json'));
  assert.deepEqual([ai.simulatedAttempts, ai.providerCalls, ai.actualSpendUsd, ai.replySends], [8, 0, 0, 0]);
  assert.equal(ai.productionAcceptance, false);
  assert.equal(ai.autoReplyEnabled, false);
}
console.log(JSON.stringify({
  evidence: packet.evidence.length, artifactBytesVerified: bytesByName.size,
  required: rows.length, optional: 2, accepted: 0, rc: null, locked: false, videoRecorded: false
}));
