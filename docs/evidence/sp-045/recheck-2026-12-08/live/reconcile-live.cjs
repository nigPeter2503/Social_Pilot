const fs = require('node:fs'); const assert = require('node:assert/strict'); const path = require('node:path');
const root = fs.existsSync(path.join(__dirname, 'FACEBOOK-collect-LIVE_20261208_T1.json')) ? __dirname
  : path.resolve(__dirname, '../../Social_Pilot-SP045-production/docs/evidence/sp-045/recheck-2026-12-08/live');
const read = name => JSON.parse(fs.readFileSync(path.join(root, name), 'utf8').replace(/^\uFEFF/, ''));
const compared = [];
for (const platform of ['FACEBOOK','INSTAGRAM']) {
  const t1 = read(`${platform}-collect-LIVE_20261208_T1.json`), t2 = read(`${platform}-collect-LIVE_20261208_T2.json`);
  assert.equal(t1.measurementSaved, true); assert.equal(t2.measurementSaved, true);
  assert.notEqual(t1.collectionId, t2.collectionId); assert.notEqual(t1.snapshotId, t2.snapshotId);
  assert.equal(t1.channelId, t2.channelId); assert.equal(t1.revision, t2.revision);
  assert.ok(t2.collectionStartedAt > t1.collectionStartedAt);
  const first = t1.samples[0], second = t2.samples[0];
  assert.equal(first.source, 'API_THAT'); assert.equal(second.source, 'API_THAT');
  assert.deepEqual(first.definition, second.definition); assert.equal(first.providerApiVersion, second.providerApiVersion);
  assert.equal(first.observedAtBasis, 'COLLECTION'); assert.equal(second.observedAtBasis, 'COLLECTION');
  assert.ok(second.observedAt > first.observedAt); assert.ok(Number.isSafeInteger(first.value)); assert.ok(Number.isSafeInteger(second.value));
  for (const [label, original] of [['T1', t1], ['T2', t2]]) {
    const restored = read(`${platform}-readback-LIVE_20261208_${label}.json`);
    assert.notEqual(restored.pid, original.pid); assert.equal(restored.sentRequests, 0); assert.equal(restored.providerOperations, 0);
    for (const key of ['collectionId','snapshotId','collectionStartedAt','samples','attempts']) assert.deepEqual(restored[key], original[key]);
  }
  const exactDelta = BigInt(second.value) - BigInt(first.value);
  const expected = {delta: exactDelta.toString(), growthNumerator: (exactDelta * 100n).toString(), growthDenominator: String(first.value),
    growth: first.value === 0 ? null : Number(exactDelta * 100n) / first.value, growthReason: first.value === 0 ? 'ZERO_DENOMINATOR' : null};
  const actual = read(`${platform}-actual-calculator.json`);
  assert.equal(actual.delta.value, Number(exactDelta)); assert.equal(actual.delta.reason, null);
  assert.equal(actual.growth.reason, expected.growthReason);
  if (expected.growth === null) assert.equal(actual.growth.value, null); else assert.ok(Math.abs(actual.growth.value - expected.growth) < 1e-10);
  assert.equal(actual.delta.provenance.length, 2); assert.equal(actual.delta.missing.length, 0);
  assert.deepEqual(actual.delta.provenance.map(p => p.snapshotId), [t1.snapshotId, t2.snapshotId]);
  assert.deepEqual(actual.delta.provenance.map(p => p.collectionId), [t1.collectionId, t2.collectionId]);
  assert.equal(t1.attempts.length, 1); assert.equal(t2.attempts.length, 1); assert.notEqual(t1.attempts[0].attemptId, t2.attempts[0].attemptId);
  const replay = read(`${platform}-replay-T1.json`);
  assert.equal(replay.sentRequests, 0); assert.equal(replay.providerOperations, 0);
  for (const key of ['collectionId','snapshotId','collectionStartedAt','samples','attempts']) assert.deepEqual(replay[key], t1[key]);
  compared.push({platform, channelId:t1.channelId, revision:t1.revision, apiVersion:first.providerApiVersion,
    T1:{value:first.value,collectionId:t1.collectionId,snapshotId:t1.snapshotId,observedAt:first.observedAt,attemptId:t1.attempts[0].attemptId},
    T2:{value:second.value,collectionId:t2.collectionId,snapshotId:t2.snapshotId,observedAt:second.observedAt,attemptId:t2.attempts[0].attemptId},
    expected,actual:{delta:actual.delta.value,growth:actual.growth.value,growthReason:actual.growth.reason},
    inputCoverage:{included:2,total:2,excluded:[]},intervalMillis:second.observedAt-first.observedAt,
    productionV8Projection:'NOT_RUN_WAIT_MAIN_V7',calendarHistoryBeforeT1:'NOT_AVAILABLE_NOT_BACKFILLED'});
}
const sent = ['FACEBOOK','INSTAGRAM'].flatMap(p => [`${p}-verify-VERIFY.json`, `${p}-collect-LIVE_20261208_T1.json`, `${p}-collect-LIVE_20261208_T2.json`]).map(read);
assert.equal(sent.reduce((sum, r) => sum+r.sentRequests, 0), 6);
const ledger = JSON.parse(fs.readFileSync(path.join(root,'proxy-ledger.json'),'utf8'));
assert.equal(ledger.connections, 6); assert.deepEqual(Object.values(ledger.channels).sort(), [3,3]);
const result={status:'PASS',metaGetRequests:6,provider:'REAL_META_THROUGH_APP',environment:'Authorized read-only AVD clone upgraded in place to v7; original AVD remains unchanged at v6',compared};
fs.writeFileSync(path.join(root,'reconciliation.json'), JSON.stringify(result,null,2)+'\n');
process.stdout.write(JSON.stringify(result,null,2)+'\n');
