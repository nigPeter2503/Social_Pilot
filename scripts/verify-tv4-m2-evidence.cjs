const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const root = path.resolve(__dirname, '../docs/evidence/sp-056/m2-integration-2026-12-22');
const read = file => fs.readFileSync(path.join(root, file), 'utf8').replace(/^\uFEFF/, '');
const json = file => JSON.parse(read(file));
const digest = bytes => crypto.createHash('sha256').update(bytes).digest('hex');
const inputs = json('owner-inputs.json');
assert.equal(inputs.receipts.length, 11);
for (const receipt of inputs.receipts) assert.equal(digest(receipt.body.replaceAll('\r\n', '\n')), receipt.bodySha256Utf8Lf);
const tests = json('test-summary.json');
for (const result of tests) {
  assert.equal(result.failures, 0); assert.equal(result.skipped, 0); assert.equal(result.lintErrors, 0);
  let total = 0;
  for (const file of fs.readdirSync(path.join(root, 'junit', result.name))) {
    const xml = read(`junit/${result.name}/${file}`);
    total += Number(xml.match(/\btests="(\d+)"/)[1]);
    assert.equal(Number(xml.match(/\bfailures="(\d+)"/)[1]), 0);
    assert.equal(Number(xml.match(/\berrors="(\d+)"/)[1]), 0);
  }
  assert.equal(total, result.tests);
  assert.equal(digest(fs.readFileSync(path.join(root, 'logs', result.log))), result.logSha256);
}
assert.deepEqual(tests.map(row => row.tests), [985, 41, 37, 913]);
const device = json('reply-device/device-receipt.json');
assert.equal(device.sharedCases + device.regressionCases + device.httpsCases + device.seedCases + device.recoverCases, 39);
assert.notEqual(device.seedPid, device.restorePid);
const history = json('review158-device/receipt.json');
assert.equal(history.regularCases + history.seedCases + history.recoverCases, 8);
assert.notEqual(history.seedPid, history.restorePid);
const receipt = json('session-receipt.json');
assert.equal(receipt.appSha256, device.appSha256);
assert.equal(json('fixture-apk-inspection.json').artifact.sha256, device.appSha256);
assert.equal(receipt.replyIntegratedProductionReady, false);
assert.equal(receipt.acceptanceChanged, false);
assert.equal(receipt.locked, false); assert.equal(receipt.rc, null);
assert.equal(receipt.realMetaCalls + receipt.realAiCalls + receipt.spendMicros, 0);
for (const file of json('artifact-hashes.json')) {
  assert.equal(digest(fs.readFileSync(path.join(root, file.file))), file.sha256);
}
console.log('PASS: owner receipts, JUnit totals, log hashes, process proofs and unchanged release gates');
