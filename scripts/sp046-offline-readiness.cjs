/* Local evidence/approval audit only. No network, process execution, token or DB access. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const ROOT = path.resolve(__dirname, '..');
const POST = '1427548503779474_122109617565532657';
const BASE = 'https://graph.facebook.com/v27.0/' + POST;
const URLS = Object.freeze({owner: BASE + '?fields=id%2Cfrom%7Bid%7D',
    reaction: BASE + '/reactions?summary=true&limit=1',
    comment: BASE + '/comments?summary=true&filter=toplevel&limit=1', share: BASE + '?fields=id%2Cshares'});
const PHASES = ['O1','VR','VC','VS','T1R','T1C','T1S','T2R','T2C','T2S'];
const read = file => JSON.parse(fs.readFileSync(path.join(ROOT, file), 'utf8').replace(/^\uFEFF/, ''));

function validateProposal(proposal) {
    assert.equal(proposal.status, 'PROPOSED_NOT_AUTHORIZED');
    assert.equal(proposal.approvedMaxGet, 0); assert.equal(proposal.usedGet, 0);
    assert.equal(proposal.requestedMaxGet, 10);
    assert.deepEqual(proposal.urls, URLS); assert.equal(proposal.target.postId, POST);
    assert.equal(proposal.target.channelId, '177aaa57-8803-4f30-ae25-68f82da5a07b');
    assert.equal(proposal.target.providerAccountId, '1427548503779474');
    assert.equal(proposal.target.connectionRevision, 1); assert.equal(proposal.target.apiVersion, 'v27.0');
    assert.deepEqual(proposal.phases.map(p => p.id), PHASES);
    const key = ['owner','reaction','comment','share','reaction','comment','share','reaction','comment','share'];
    const kinds = ['OWNER','VERIFY','VERIFY','VERIFY','COLLECT_T1','COLLECT_T1','COLLECT_T1','COLLECT_T2','COLLECT_T2','COLLECT_T2'];
    for (let i = 0; i < PHASES.length; i++) {
        const phase = proposal.phases[i];
        assert.equal(phase.kind, kinds[i]);
        assert.equal(phase.maxGet, 1); assert.equal(phase.urlKey, key[i]);
        assert.equal(phase.createsMeasurement, i >= 4);
        assert.ok(phase.requires.every(id => PHASES.indexOf(id) >= 0 && PHASES.indexOf(id) < i));
        if (i > 0) assert.ok(phase.requires.includes(PHASES[i - 1]));
        if (i >= 7) { assert.equal(phase.baselinePhase, PHASES[i - 3]); assert.equal(phase.minElapsedMillis, 60000); }
    }
    for (const key of ['redirects','retries','pagination','automaticFollowerGet']) assert.equal(proposal.wirePolicy[key], 0);
    assert.equal(proposal.wirePolicy.method, 'GET');
    assert.equal(proposal.wirePolicy.onePhaseOneExactUrl, true);
    assert.equal(proposal.wirePolicy.automaticDashboardRefresh, false);
    assert.equal(proposal.wirePolicy.armOnlyAfterUserApprovalAndMatchingPreflight, true);
    assert.equal(proposal.wirePolicy.package, 'com.socialpilot.app.manualqa');
    assert.equal(proposal.wirePolicy.avd, 'SP045_Live');
    assert.equal(proposal.wirePolicy.preserveData, true);
    assert.equal(proposal.wirePolicy.proxy, '10.0.2.2:18888');
    assert.equal(proposal.wirePolicy.probe, 'https://sp045-probe.invalid/');
    assert.ok(proposal.stopOn.includes('provider_permission_or_auth_denial'));
    assert.ok(proposal.stopOn.includes('missing_or_invalid_verify_metric_no_AVAILABLE'));
    assert.equal(proposal.acceptance.alignment, 'NOT_PROVEN_BY_THIS_SEPARATE_ENDPOINT_BUDGET_KEEP_NULL');
    return {requestedGet: 10, approvedGet: 0, usedGet: 0, exactUrls: 4,
        byUrl: Object.fromEntries(Object.keys(URLS).map(key => [key, proposal.phases.filter(p => p.urlKey === key).length]))};
}

/** Audit a redacted execution ledger after a separately authorized future run. Never authorizes/sends requests. */
function validateLedger(proposal, ledger) {
    validateProposal(proposal);
    assert.ok(Array.isArray(ledger)); assert.ok(ledger.length <= 10);
    const clean = ['phase','url','admitted','network','sent','outcome','receivedAt','measurementCreated'];
    let stopped = false; const times = new Map();
    for (let i = 0; i < ledger.length; i++) {
        assert.equal(stopped, false, 'No request after a stop outcome');
        const event = ledger[i], phase = proposal.phases[i];
        assert.ok(Object.keys(event).every(key => clean.includes(key)), 'Only redacted ledger fields permitted');
        assert.equal(event.phase, phase.id); assert.equal(event.url, URLS[phase.urlKey]);
        assert.equal(event.admitted, 1); assert.equal(event.network, 1); assert.equal(event.sent, 1);
        assert.ok(Number.isSafeInteger(event.receivedAt));
        if (i) assert.ok(event.receivedAt >= ledger[i - 1].receivedAt);
        const expected = phase.kind === 'OWNER' ? 'EXACT_OWNER' : phase.kind === 'VERIFY' ? 'VERIFIED_CURRENT_TARGET' : 'SAVED_VALUE_OR_GAP';
        stopped = event.outcome !== expected;
        assert.equal(event.measurementCreated, !stopped && phase.createsMeasurement);
        if (phase.baselinePhase) assert.ok(event.receivedAt - times.get(phase.baselinePhase) >= phase.minElapsedMillis);
        times.set(phase.id, event.receivedAt);
    }
    return {events:ledger.length, terminalStop:stopped, complete:ledger.length === 10 && !stopped,
        numericEngagementAccepted:false, numericRateAccepted:false};
}

function audit() {
    const proposal = read('docs/contracts/sp046-meta-get-proposal.json');
    const budget = validateProposal(proposal);
    const directory = 'docs/evidence/sp-045/seven-get-resume-2026-12-11/';
    const pairs = [];
    for (const [prefix, platform, account, channel] of [
        ['F','FACEBOOK','1427548503779474','177aaa57-8803-4f30-ae25-68f82da5a07b'],
        ['I','INSTAGRAM','17841459976957663','38f06776-583a-44d1-8c70-1ef90b264a90']]) {
        const captures = [2,3].map(n => read(directory + prefix + n + '.json'));
        const points = captures.map(capture => {
            assert.equal(capture.phase, 'collect'); assert.equal(capture.measurementSaved, true);
            assert.equal(capture.samples.length, 1); assert.equal(capture.channelId, channel);
            const sample = capture.samples[0], attempt = capture.attempts[0];
            assert.equal(sample.source, 'API_THAT'); assert.equal(sample.definition.metricKey, 'FOLLOWER_COUNT');
            assert.equal(attempt.scope.platform, platform); assert.equal(attempt.scope.externalAccountId, account);
            assert.equal(attempt.scope.channelId, channel); assert.equal(attempt.scope.connectionRevision, 1);
            assert.equal(attempt.key.collectionId, capture.collectionId);
            assert.equal(sample.definition.definitionId, captures[0].samples[0].definition.definitionId);
            assert.equal(sample.providerApiVersion, 'v27.0'); assert.ok(Number.isSafeInteger(sample.value));
            assert.equal(sample.observedAtBasis, 'COLLECTION'); assert.equal(sample.observedAt, sample.collectedAt);
            assert.equal(attempt.source, 'API_THAT'); assert.equal(attempt.status, 'SUCCESS');
            return {snapshotId:capture.snapshotId, collectionId:capture.collectionId, attemptId:attempt.attemptId,
                definitionId:sample.definition.definitionId, observedAt:sample.observedAt, collectedAt:sample.collectedAt, value:sample.value};
        });
        assert.ok(points[1].observedAt > points[0].observedAt);
        assert.notEqual(points[0].snapshotId, points[1].snapshotId);
        pairs.push({platform, channelId:channel, scopeRevision:1, source:'EXISTING_FILTERED_API_THAT_CAPTURE_OFFLINE_ONLY',
            points, delta:points[1].value - points[0].value,
            growthPercent:points[0].value === 0 ? null : 100 * (points[1].value - points[0].value) / points[0].value});
    }
    const historic = read('docs/handoffs/sp-041-production-posts-2026-12-01.json').posts.find(p => p.externalPostId === POST);
    assert.ok(historic); assert.notEqual(historic.channelId, proposal.target.channelId);
    const baseline = read(directory + 'preflight-grants.json');
    const grant = baseline.currentGrants.find(g => g.channelId === proposal.target.channelId);
    assert.equal(grant.providerAccountId, proposal.target.providerAccountId);
    const formulas = read('docs/evidence/sp-046/engagement-offline-2026-12-11/formula-examples.json')['v27.0'];
    assert.equal(formulas.length, 4);
    assert.ok(formulas.filter(f => f.definition.key === 'ENGAGEMENT_RATE').every(f => f.definition.kind === 'UNVERIFIED'));
    const sourceFiles = [directory+'F2.json', directory+'F3.json', directory+'I2.json', directory+'I3.json',
        'docs/contracts/sp046-meta-get-proposal.json'];
    return {ticket:'SP-046',kind:'OFFLINE_READINESS_AUDIT_NO_NEW_PROVIDER_IO',metaGet:0,
        budget, followerReconciliation:pairs, historicalPost:{providerPostId:POST, historicalChannelId:historic.channelId,
            currentCloneChannelId:proposal.target.channelId, localIdReuseAllowed:false, currentCloneLocalId:'REQUIRED_FRESH_LOCAL_READBACK'},
        grantAnchor:{kind:'HISTORICAL_NOT_CURRENT_PREFLIGHT',digest:grant.currentGrantSha256},
        productionAlignment:'NULL_NO_INDEPENDENT_PROOF',realEngagementAcceptance:'NOT_RUN_MISSING_COMPATIBLE_COMPONENT_INPUTS_AND_ALIGNMENT',
        realRateAcceptance:'NOT_RUN_DOCUMENTED_IMPRESSION_DEPRECATION_NO_EQUIVALENT_DENOMINATOR',
        syntheticOrExplorerSamplesImportedIntoProduction:false,
        sourceSha256:sourceFiles.map(file => ({path:file,sha256:crypto.createHash('sha256').update(fs.readFileSync(path.join(ROOT,file))).digest('hex')}))};
}

if (require.main === module) process.stdout.write(JSON.stringify(audit(), null, 2) + '\n');
module.exports = {audit, validateProposal, validateLedger};
