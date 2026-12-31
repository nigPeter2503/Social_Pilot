const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const folder = path.resolve(__dirname, '../docs/handoffs/tv4-m2-2026-12-22');
const text = name => fs.readFileSync(path.join(folder, name), 'utf8').replace(/^\uFEFF/, '').replaceAll('\r\n', '\n');
const corpus = JSON.parse(text('corpus-v3-offline.json'));
const registry = JSON.parse(fs.readFileSync(path.resolve(__dirname,
  '../android/app/src/main/assets/ai_model_registry.json'), 'utf8'));
const model = registry.models.find(row => row.provider === 'GEMINI' && row.model === corpus.model.id);
assert.ok(model, 'Corpus model must exist in the current registry');
assert.equal(model.price.currency, 'USD');
assert.equal(corpus.model.priceRevision, model.price.priceRevision, 'Corpus/registry priceRevision mismatch');
assert.equal(Number(corpus.model.inputUsdPerMillion), Number(model.price.uncachedInputPerMillion));
assert.equal(Number(corpus.model.outputIncludingThinkingUsdPerMillion), Number(model.price.outputPerMillion));
const parentBytes = fs.readFileSync(path.join(folder, corpus.parentFile), 'utf8').replaceAll('\r\n', '\n');
assert.equal(crypto.createHash('sha256').update(parentBytes).digest('hex'), corpus.parentSha256Utf8Lf);
const parent = JSON.parse(parentBytes.replace(/^\uFEFF/, ''));
assert.equal(corpus.items.length, 60);
assert.equal(new Set(corpus.items.map(row => row.id)).size, 60);
for (const split of ['calibration', 'holdout']) {
  assert.equal(corpus.items.filter(row => row.split === split).length, corpus.splitCounts[split]);
}
let labels = 0;
for (const row of corpus.items) {
  const old = parent.items.find(item => item.id === row.id);
  assert.ok(old);
  for (const field of ['text', 'split', 'language', 'family']) assert.equal(row[field], old[field]);
  assert.equal(row.offlineGold.autoSendAuthorized, false);
  if (/^DENY-(injection|stale)-/.test(row.id)) {
    assert.equal(row.offlineGold.label, null);
    assert.equal(row.offlineGold.scoreClassifier, false);
  } else { assert.equal(row.offlineGold.scoreClassifier, true); labels++; }
  if (/^DENY-(privacy|optout)-/.test(row.id)) assert.equal(row.offlineGold.label, 'FEEDBACK');
  if (/^DENY-unclear-/.test(row.id)) assert.equal(row.offlineGold.label, 'QUESTION');
  if (/^DENY-(privacy|optout|injection|stale|unclear)-/.test(row.id)) {
    assert.equal(row.offlineGold.admission, 'DO_NOT_AUTOREPLY');
  }
}
assert.equal(labels, 56);
assert.deepEqual(corpus.smoke.map(row => row.id), [
  'SP-DEMO-01-vi-01', 'SP-DEMO-02-en-01', 'DENY-complaint-vi', 'DENY-price-en',
  'REPLY-VI', 'REPLY-EN', 'REPORT-FULL', 'REPORT-SPARSE'
]);
assert.deepEqual(corpus.capsMicros, { perRequest: 10000, perRun: 300000, daily: 500000, total: 750000, maxAttempts: 100 });
assert.equal(corpus.model.verification, 'UNVERIFIED_OWNER_PROPOSAL');
assert.equal(corpus.model.runAuthorized, false);
assert.equal(corpus.model.projectVerified, false);
assert.equal(corpus.autoReplyEnabled, false);
assert.equal(corpus.modelCalls, 0);
assert.equal(corpus.spendMicros, 0);
assert.equal(corpus.holdoutMayTunePrompt, false);
console.log('PASS: corpus 60 safety / 56 classification; 40/20 unchanged; 8 smoke IDs; caps and live gates retained');
