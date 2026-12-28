const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');

const [phase, output, corpusCheckout, commentCheckout, reportCheckout] = process.argv.slice(2);
assert.ok(output && corpusCheckout && commentCheckout && reportCheckout, 'expected output and three checkout paths');
const roots = { sp044: corpusCheckout, sp043: commentCheckout, sp050: reportCheckout };
const spec = require('./selection.json');
const read = file => fs.readFileSync(file, 'utf8').replace(/\r\n/g, '\n');
const sha256 = data => crypto.createHash('sha256').update(data).digest('hex');
const write = (f, obj) => fs.writeFileSync(path.join(output, f), JSON.stringify(obj, null, 2) + '\n');
const local = f => JSON.parse(read(path.join(output, f)));
const budgetText = read(path.join(__dirname, 'budget-proposal.json'));
assert.equal(sha256(budgetText), spec.budgetSha256);
const budget = JSON.parse(budgetText);
assert.equal(budget.runAuthorized, false);
const sources = spec.sourcePins.map(pin => {
  const checkout = roots[pin.checkout];
  const head = execFileSync('git', ['-C', checkout, 'rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
  if (pin.checkout === 'sp044') execFileSync('git', ['-C', checkout, 'merge-base', '--is-ancestor', pin.head, head]);
  else assert.equal(head, pin.head, pin.checkout);
  const content = read(path.join(checkout, pin.path));
  assert.equal(sha256(content), pin.sha256, pin.path);
  return content;
});
const corpus = JSON.parse(sources[0]);
const templates = new Map(sources[1].trim().split('\n').map(line => { const x = JSON.parse(line); return [x.id, x]; }));
assert.equal(corpus.items.length, 60);
assert.equal(corpus.splits.calibration.length, 40);
assert.equal(corpus.splits.holdout.length, 20);
assert.equal(corpus.items.filter(x => x.agentReview.classificationUncertain).length, 10);
assert.equal(corpus.reviewedCalibration, false);
const heads = {149: spec.sourcePins[2].head, 151: spec.sourcePins[0].head, 152: spec.sourcePins[3].head};
const cases = spec.cases.map(row => {
  if (row.group !== 'classification') return { ...row, head: heads[row.pr], ...(row.group === 'reply' && { text: 'When?' }) };
  const example = corpus.items.find(x => x.id === row.id);
  assert.equal(example.split, 'calibration');
  assert.equal(example.agentReview.classificationUncertain, false);
  assert.equal(example.agentReview.labelSuggestion, row.expected);
  assert.equal(templates.get(row.id).status, 'NOT_RUN');
  return { ...row, head: heads[row.pr], split: 'calibration', text: example.text, language: example.language };
});
const limits = Object.fromEntries(Object.entries(budget.ownerFields).map(([k, v]) => [k, k === 'maxAttempts' ? v : Math.round(v * 1e6)]));

if (phase === 'prepare') {
  write('prepared-inputs.json', { version: spec.version, cases, capsMicros: limits });
  const simulated = cases.filter(x => x.group === 'classification').map(x => ({
    ...templates.get(x.id),
    predictedLabel: x.prediction,
    model: spec.model,
    modelVersion: spec.version,
    status: 'SIMULATED'
  }));
  fs.writeFileSync(path.join(output, 'simulated-predictions.jsonl'), simulated.map(x => JSON.stringify(x)).join('\n') + '\n');
  console.log('PASS 8 pinned inputs, 4 calibration IDs, original template untouched');
} else {
  assert.equal(phase, 'finalize');
  const comments = local('comments-observed.json'), reports = local('reports-observed.json');
  const boundary = local('budget-observed.json');
  const observed = new Map([...comments.cases, ...reports.cases].map(actual => [actual.id, actual]));
  assert.equal(observed.size, cases.length);
  const outcomes = cases.map(({ text, prediction, ...row }) => {
    const actual = observed.get(row.id);
    assert.equal(actual.verdict, row.expectedVerdict);
    assert.equal(actual.model, spec.model);
    assert.equal(actual.priceRevision, spec.priceRevision);
    return { ...row, ...actual };
  });
  const classifications = outcomes.filter(row => row.group === 'classification');
  const count = verdict => classifications.filter(row => row.verdict === verdict).length;
  const correct = count('CORRECT'), wrong = count('WRONG'), invalid = count('INVALID'), missing = count('MISSING');
  const matrixTotal = comments.score.matrix.flat().reduce((sum, n) => sum + n, 0);
  assert.equal(classifications.length, correct + wrong + invalid + missing);
  assert.equal(matrixTotal, correct + wrong);
  assert.equal(comments.score.valid, matrixTotal);
  assert.equal(comments.score.wrong, wrong);
  assert.equal(comments.score.errors, invalid + missing);
  const simulatedAttempts = comments.fakeCalls + reports.fakeCalls;
  assert.equal(simulatedAttempts, 8);
  const replySends = outcomes.reduce((sum, row) => sum + (row.replySends ?? 0), 0);
  assert.equal(replySends, 0);
  const spend = (rows, field) => rows.reduce((sum, row) => sum + row[field], 0);
  const inputPlan = { classification: [2000, 256], reply: [4000, 512], report: [8000, 2048] };
  let running = 0;
  const reconciliation = outcomes.map(row => {
    const [inputTokens, outputTokensIncludingThinking] = inputPlan[row.group];
    const planMicros = Math.ceil(inputTokens * budget.referenceModel.inputPerMillion
      + outputTokensIncludingThinking * budget.referenceModel.outputPerMillion);
    assert.ok(row.reservedMicros <= limits.perRequestCap);
    assert.ok(running + row.reservedMicros <= Math.min(limits.perRunCap, limits.dailyCap, limits.totalCap));
    running += row.settledMicros;
    return { id: row.id, planMicros, inputTokens, outputTokensIncludingThinking,
      gatewayReservedMicros: row.reservedMicros, settledMicros: row.settledMicros, heldMicros: row.heldMicros,
      trancheUsedMicros: running, dayUsedMicros: running, totalUsedMicros: running };
  });
  assert.equal(simulatedAttempts <= limits.maxAttempts, true);
  const expectedBoundary = { perRequest: 'REQUEST_CAP', perRun: 'RUN_CAP', perDay: 'DAY_CAP', total: 'TOTAL_CAP',
    attempts: 'ATTEMPT_CAP', missingUsage: 'UNCERTAIN_STOP', unknownSettlement: 'UNCERTAIN_STOP' };
  for (const [key, label] of Object.entries(expectedBoundary)) assert.equal(boundary[key].blockedBy, label);
  write('results.json', { version: spec.version, productionAcceptance: false, runAuthorized: false,
    evaluationReviewed: false, autoReplyEnabled: false, sourcePins: spec.sourcePins, priceRevision: spec.priceRevision,
    simulatedAttempts, providerCalls: 0, actualSpendUsd: 0, replySends,
    cases: outcomes, classification: { denominator: classifications.length, valid: matrixTotal, correct, wrong, invalid, missing,
      matrixTotal, labels: comments.labels, matrix: comments.score.matrix },
    budget: { zone: 'Asia/Ho_Chi_Minh', capsMicros: limits,
      fullOwnerPlanUsd: budget.estimatedWorstCaseAtProposedTokenLimitsUsd,
      eightCasePlanMicros: spend(reconciliation, 'planMicros'),
      sumOfPerCallReservationsMicros: spend(outcomes, 'reservedMicros'),
      usedMicros: spend(outcomes, 'settledMicros'), heldMicros: spend(outcomes, 'heldMicros'), reconciliation, boundary },
    liveInputsFromDat: [
      'Pinned model, adapter/config SHA and project/tier for classification, reply and report, with streaming and effective output cap',
      'Verified priceRevision with dated tier-specific prices and thinking/usage semantics',
      'Gold corpus link/SHA, adjudication of 10 labels, 8 real smoke IDs and evaluation protocol on calibration/holdout'
    ] });
  console.log('PASS 8 simulated outcomes; 0 external calls, 0 USD actual, 0 sends');
}
