/* Read-only local evidence audit. No network, process execution, credentials or raw database. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const ROOT = path.resolve(__dirname, '..');
const DIR = 'docs/evidence/sp-046/live10-proxy-resume-2026-12-11/';
const read = file => JSON.parse(fs.readFileSync(path.join(ROOT, file), 'utf8'));

function audit() {
    const results = read(DIR + 'results.json'), ledger = read(DIR + 'phase-ledger.json');
    const vs = read(DIR + 'VS.json'), journal = read(DIR + 'persisted-journal-readback.json');
    const proposal = read('docs/contracts/sp046-share-followup-proposal.json');
    assert.equal(results.usedGet, 4);
    assert.deepEqual(ledger.filter(p => p.used).map(p => p.phase), ['O1', 'VR', 'VC', 'VS']);
    assert.ok(ledger.slice(4).every(p => p.used === 0 && p.sent === 0));
    assert.equal(vs.adapterStatus, 'PARTIAL'); assert.equal(vs.verified, false);
    assert.deepEqual(vs.missingReasons, ['PROVIDER_OMITTED']);
    assert.equal(vs.measurementCreated, false); assert.equal(vs.phasePassed, false);
    assert.equal(journal.records.length, 2); assert.equal(journal.share.available, false);
    assert.equal(journal.share.journalEntryPresent, false);
    assert.ok(journal.records.every(r => r.postId === results.postId && r.localPostId === results.localPostId));
    assert.equal(proposal.status, 'PROPOSED_NOT_AUTHORIZED'); assert.equal(proposal.approvedNewGet, 0);
    assert.equal(proposal.usedNewGet, 0); assert.equal(proposal.requestedNewGet, 1);
    assert.equal(proposal.newPhases.length, 1); assert.equal(proposal.newPhases[0].id, 'VS2');
    assert.equal(proposal.newPhases[0].url, ledger.find(p => p.phase === 'VS').url);
    assert.equal(proposal.newPhases[0].maxGet, 1);
    assert.deepEqual(proposal.conditionalOldCollectionPhases.map(p => p.id), ledger.slice(4).map(p => p.phase));
    for (const phase of proposal.conditionalOldCollectionPhases) {
        assert.equal(phase.url, ledger.find(p => p.phase === phase.id).url); assert.equal(phase.maxGet, 1);
    }
    assert.equal(proposal.oldBudget.used, 4); assert.equal(proposal.oldBudget.unusedCollectionSlots, 6);
    assert.equal(proposal.oldBudget.reset, false); assert.equal(proposal.oldBudget.transferToShareVerifyAllowed, false);
    assert.equal(proposal.totalsIfApprovedAndEveryGatePasses.cumulativeCeiling, 11);
    return {
        ticket: 'SP-046', kind: 'OFFLINE_EVIDENCE_INVESTIGATION', newMetaGet: 0,
        priorGetUsed: 4, oldCollectionPhasesBlocked: 6,
        established: ['EXACT_OWNER_LOCAL_ROOT_PERSISTS', 'REACTION_COMMENT_QUERY_VERIFIED_NOT_MEASUREMENTS',
            'SHARE_PARTIAL_PROVIDER_OMITTED_NO_AVAILABLE', 'SIX_OLD_SNAPSHOTS_AND_ATTEMPTS_PRESERVED'],
        exactWireShapeKnown: false,
        possibleShapesConsistentWithParser: ['shares absent', 'shares null', 'shares.count absent', 'shares.count null'],
        providerCause: 'UNRESOLVED_NO_CURRENT_CONCLUSIVE_OMISSION_SEMANTICS',
        zeroSharesHypothesis: 'HISTORICAL_COMMUNITY_REPORT_ONLY_NOT_CURRENT_MEASUREMENT',
        authPermissionDenialObserved: false,
        rawT1T2Present: false, numericEngagementAccepted: false, numericRateAccepted: false,
        alignment: 'NULL_NO_INDEPENDENT_PROOF', denominator: 'UNVERIFIED_NO_EQUIVALENT_IMPRESSION',
        proposed: {newGet: 1, phase: 'VS2', url: proposal.newPhases[0].url, approved: 0,
            conditionalOldSlots: 6, nextRunMax: 7, cumulativeMax: 11, automaticResume: false}
    };
}
if (require.main === module) process.stdout.write(JSON.stringify(audit(), null, 2) + '\n');
module.exports = {audit};
