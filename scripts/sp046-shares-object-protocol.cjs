'use strict';
const assert = require('node:assert/strict');
const proposal = require('../docs/contracts/sp046-shares-object-proposal.json');

function validateApproval(receipt) {
    assert.equal(receipt.approvalId, proposal.approvalIdIfAuthorized);
    assert.equal(receipt.approval, 'EXPLICIT_USER_CHAT_SHARES_OBJECT_D1');
    assert.equal(receipt.approvedNewGet, 1);
    assert.equal(receipt.priorUsedGet, 7);
    assert.equal(receipt.cumulativeCeiling, 22);
    assert.equal(receipt.oldFrozenSlots, 14);
    assert.equal(receipt.phase, proposal.phase);
    assert.equal(receipt.url, proposal.url);
    assert.deepEqual(receipt.target, proposal.target);
    assert.equal(receipt.automaticResume, false);
}
function canArm(mode, ledger, receipt, now) {
    try {
        validateApproval(receipt);
        return Array.isArray(ledger) && ledger.length === 0 && mode.phase === proposal.phase
            && mode.url === proposal.url && mode.limit === 1
            && typeof mode.nonce === 'string' && /^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)
            && Number.isSafeInteger(now) && Number.isSafeInteger(mode.expiresAt)
            && mode.expiresAt > now && mode.expiresAt <= now + 60000;
    } catch { return false; }
}
module.exports = {validateApproval, canArm, proposal};
