'use strict';
const assert = require('node:assert/strict');
const base = 'https://graph.facebook.com/v27.0/1427548503779474_122109617565532657';
const urls = Object.freeze({O1:base+'?fields=id%2Cfrom%7Bid%7D', VR:base+'/reactions?summary=true&limit=1',
    VC:base+'/comments?summary=true&filter=toplevel&limit=1', VS:base+'?fields=id%2Cshares'});
const phases = Object.freeze(['VS2','T1R','T1C','T1S','T2R','T2C','T2S']);
const exact = phase => phase === 'VS2' || phase.endsWith('S') ? urls.VS : phase.endsWith('R') ? urls.VR : urls.VC;

function validateApproval(approval, prior) {
    assert.equal(approval.approvalId, 'SP046_VS2_20261211_ONE_PLUS_SIX');
    assert.equal(approval.approval, 'USER_CHAT_EXPLICIT_VS2_ONE_PLUS_SIX');
    assert.equal(approval.approvedNewGet, 1); assert.equal(approval.approvedExistingCollectionSlots, 6);
    assert.equal(approval.priorUsedGet, 4); assert.equal(approval.approvedCumulativeCeiling, 11);
    assert.equal(approval.budgetReset, false);
    assert.equal(approval.target.channelId, '177aaa57-8803-4f30-ae25-68f82da5a07b');
    assert.equal(approval.target.providerAccountId, '1427548503779474');
    assert.equal(approval.target.postId, '1427548503779474_122109617565532657');
    assert.equal(approval.target.localPostId, '60566544-6472-4283-a303-1b5b13f885fa');
    assert.equal(approval.target.connectionRevision, 1); assert.equal(approval.target.apiVersion, 'v27.0');
    assert.deepEqual(approval.phases.map(p => p.id), phases);
    for (const p of approval.phases) { assert.equal(p.url, exact(p.id)); assert.equal(p.maxGet, 1); }
    assert.deepEqual(prior.map(p => p.phase), ['O1','VR','VC','VS']);
    for (const p of prior) { assert.equal(p.url, urls[p.phase]); assert.ok(p.nonce); }
    return phases;
}

function validateLedger(ledger) {
    assert.ok(Array.isArray(ledger) && ledger.length <= 7);
    assert.deepEqual(ledger.map(p => p.phase), phases.slice(0, ledger.length));
    for (const p of ledger) { assert.equal(p.url, exact(p.phase)); assert.ok(p.nonce); }
}

function canArm(mode, ledger, previousPassed, now) {
    validateLedger(ledger);
    return ledger.length < 7 && phases[ledger.length] === mode.phase && mode.url === exact(mode.phase)
        && mode.limit === 1 && typeof mode.nonce === 'string' && /^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)
        && mode.expiresAt > now && mode.expiresAt <= now + 60000
        && (ledger.length === 0 || previousPassed === true);
}
module.exports = {validateApproval, validateLedger, canArm, phases, exact};
