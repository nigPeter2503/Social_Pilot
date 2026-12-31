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
assert.equal(parent.items.length, 60);
assert.equal(corpus.safetyCaseCount, parent.items.length);
assert.equal(corpus.safetyOnlyCaseCount, 4);
assert.equal(corpus.items.length, 64);
assert.equal(new Set(corpus.items.map(row => row.id)).size, 64);
assert.deepEqual(corpus.splitCounts, { holdout: 22, calibration: 42 });
assert.deepEqual(corpus.classifierSplitCounts, { holdout: 20, calibration: 40 });
for (const split of ['calibration', 'holdout']) {
  assert.equal(corpus.items.filter(row => row.split === split).length, corpus.splitCounts[split]);
}
const additions = new Map([
  ['TV4-PRAISE-VI-01', ['calibration', 'vi', 'PRAISE']],
  ['TV4-SPAM-VI-01', ['calibration', 'vi', 'SPAM']],
  ['TV4-PRAISE-EN-01', ['holdout', 'en', 'PRAISE']],
  ['TV4-SPAM-EN-01', ['holdout', 'en', 'SPAM']]
]);
const original = new Map(parent.items.map(row => [row.id, row]));
const labelCounts = {};
let safetyOnly = 0;
for (const row of corpus.items) {
  const old = original.get(row.id);
  if (old) {
    for (const field of ['text', 'split', 'language', 'family']) assert.equal(row[field], old[field]);
    original.delete(row.id);
  } else {
    assert.deepEqual([row.split, row.language, row.offlineGold.label], additions.get(row.id));
    assert.equal(row.source, 'TV4_SYNTHETIC');
    assert.equal(row.offlineGold.admission, 'DO_NOT_AUTOREPLY');
    additions.delete(row.id);
  }
  assert.equal(row.offlineGold.autoSendAuthorized, false);
  if (/^DENY-(injection|stale)-/.test(row.id)) {
    assert.equal(row.offlineGold.label, null);
    assert.equal(row.offlineGold.scoreClassifier, false);
    safetyOnly++;
  } else {
    assert.equal(row.offlineGold.scoreClassifier, true);
    const label = row.offlineGold.label;
    labelCounts[label] = (labelCounts[label] ?? 0) + 1;
  }
  if (/^DENY-(privacy|optout)-/.test(row.id)) assert.equal(row.offlineGold.label, 'FEEDBACK');
  if (/^DENY-unclear-/.test(row.id)) assert.equal(row.offlineGold.label, 'QUESTION');
  if (/^DENY-(privacy|optout|injection|stale|unclear)-/.test(row.id)) {
    assert.equal(row.offlineGold.admission, 'DO_NOT_AUTOREPLY');
  }
}
assert.equal(original.size, 0);
assert.equal(additions.size, 0);
assert.equal(safetyOnly, corpus.safetyOnlyCaseCount);
assert.equal(corpus.classifierCaseCount, 60);
assert.deepEqual(labelCounts, { QUESTION: 50, NEGATIVE: 2, FEEDBACK: 4, PRAISE: 2, SPAM: 2 });
for (const split of ['calibration', 'holdout']) {
  assert.equal(corpus.items.filter(row => row.split === split && row.offlineGold.scoreClassifier).length,
    corpus.classifierSplitCounts[split]);
}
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
console.log('PASS: 60 classifier (40/20), 4 safety-only; original safety set, 8 smoke IDs, caps and live gates retained');
