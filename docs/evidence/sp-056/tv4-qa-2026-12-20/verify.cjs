const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const matrix = require('../matrix.json');
const previous = require('../owner-qa-2026-12-19/supplement.json');
const packet = require('./supplement.json');
const samsung = require('./samsung.json');
const emulator = require('./emulator.json');
const worksheet = require('../../../handoffs/tv4-ready-work-2026-12-20/worksheet.json');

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

assert.equal(samsung.kind, 'OWNER_REPORTED_DEVICE_QA');
assert.equal(samsung.acceptance, false);
assert.match(samsung.sourceCommit, /^[a-f0-9]{40}$/);
assert.match(samsung.apkSha256, /^[a-f0-9]{64}$/);
const [callback, inboxPreflight] = samsung.evidence;
assert.deepEqual(samsung.evidence.map(entry => entry.id), ['E098', 'E099']);
assert.equal(callback.case, 'SP-052/E01');
assert.equal(callback.scope, 'OAUTH_CALLBACK_ONLY');
assert.deepEqual(callback.results, { FACEBOOK: 'PASSED', INSTAGRAM: 'PASSED' });
assert.equal(inboxPreflight.status, 'BLOCKED');
assert.deepEqual(inboxPreflight.channels.map(channel => channel.platform), ['FACEBOOK', 'INSTAGRAM']);
for (const channel of inboxPreflight.channels) {
  assert.deepEqual([channel.revision, channel.readComments, channel.queries, channel.cachedComments],
    [1, 'UNVERIFIED', 0, 0]);
}
assert.equal(inboxPreflight.providerReadsExecuted, false);
assert.equal(inboxPreflight.replyExecuted, false);
for (const entry of samsung.evidence) {
  assert.ok(!evidenceIds.has(entry.id), 'duplicate evidence ID ' + entry.id);
  for (const requirement of entry.requirements) assert.ok(rows.some(row => row.id === requirement), requirement);
  for (const source of entry.sources) {
    assert.match(source, /^https:\/\/github\.com\/nigPeter2503\/Social_Pilot\/(issues|pull)\/\d+#issuecomment-\d+$/);
  }
  const handoff = worksheet.qaEvidence.find(item => item.id === entry.id);
  assert.equal(handoff?.evidenceHead, samsung.sourceCommit);
  assert.equal(handoff?.scope, entry.scope);
  assert.equal(handoff?.supplement, '../../evidence/sp-056/tv4-qa-2026-12-20/samsung.json');
}
assert.deepEqual([worksheet.officiallyAccepted, worksheet.rc, worksheet.locked, worksheet.video],
  [0, null, false, 'NOT_RECORDED']);

assert.equal(emulator.id, 'E100');
assert.ok(!evidenceIds.has(emulator.id));
assert.ok(!samsung.evidence.some(entry => entry.id === emulator.id));
assert.equal(emulator.acceptance, false);
assert.match(emulator.appSourceCommit, /^[a-f0-9]{40}$/);
assert.match(emulator.appApkSha256, /^[a-f0-9]{64}$/);
assert.equal(emulator.cacheVerifiedAfterProcessRestart, true);
assert.equal(emulator.offlineCommentIdsMatched, true);
assert.equal(emulator.replySends, 0);
assert.deepEqual(emulator.channels.map(channel => channel.platform), ['FACEBOOK', 'INSTAGRAM']);
for (const channel of emulator.channels) {
  assert.deepEqual([channel.readComments, channel.cacheState, channel.onlineCount, channel.offlineCount, channel.offlineGetCount],
    ['AVAILABLE', 'COMPLETE', 4, 4, 0]);
  assert.ok(channel.successfulSyncHttpStatuses.length > 0);
  assert.ok(channel.successfulSyncHttpStatuses.every(status => status === 200));
}
for (const requirement of emulator.requirements) assert.ok(rows.some(row => row.id === requirement), requirement);
const emulatorHandoff = worksheet.qaEvidence.find(item => item.id === emulator.id);
assert.equal(emulatorHandoff?.evidenceHead, emulator.appSourceCommit);
assert.equal(emulatorHandoff?.scope, emulator.scope);
assert.equal(emulatorHandoff?.supplement, '../../evidence/sp-056/tv4-qa-2026-12-20/emulator.json');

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
  evidence: packet.evidence.length + samsung.evidence.length + 1, artifactBytesVerified: bytesByName.size,
  required: rows.length, optional: 2, accepted: 0, rc: null, locked: false, videoRecorded: false
}));
