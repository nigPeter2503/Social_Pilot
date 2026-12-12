'use strict';
const assert=require('node:assert/strict');
const proposal=require('../docs/contracts/sp046-confirmed-target-collection-proposal.json');
const old=require('./sp046-resolve-protocol.cjs');
const oldBase='https://graph.facebook.com/v27.0/1427548503779474_122109617565532657';
const priorUrls={O1:oldBase+'?fields=id%2Cfrom%7Bid%7D',VR:oldBase+'/reactions?summary=true&limit=1',
    VC:oldBase+'/comments?summary=true&filter=toplevel&limit=1',VS:oldBase+'?fields=id%2Cshares',
    VS2:oldBase+'?fields=id%2Cshares',RESOLVE_L1:old.url};
const phases=proposal.phases;
function validateApproval(receipt,prior){
    assert.equal(receipt.approvalId,'SP046_CONFIRMED9_20261211');
    assert.equal(receipt.approval,'USER_CHAT_ALL_CURRENT_PROPOSED_BUDGETS');
    assert.equal(receipt.approvedNewGet,9);assert.equal(receipt.priorUsedGet,6);assert.equal(receipt.cumulativeCeiling,21);
    assert.equal(receipt.oldSlotsFrozen,6);assert.equal(receipt.budgetReset,false);
    assert.equal(receipt.target.postId,proposal.postId);assert.equal(receipt.target.localPostId,proposal.targetLocalId);
    assert.deepEqual(receipt.pinnedGrant,proposal.pinnedGrant);assert.deepEqual(receipt.phases,phases);
    assert.deepEqual(prior.map(x=>x.phase),Object.keys(priorUrls));
    for(const row of prior){assert.equal(row.url,priorUrls[row.phase]);assert.ok(row.nonce);}
}
function validateLedger(ledger){
    assert.ok(Array.isArray(ledger)&&ledger.length<=9);
    for(let i=0;i<ledger.length;i++){
        assert.equal(ledger[i].phase,phases[i].id);assert.equal(ledger[i].url,phases[i].url);assert.ok(ledger[i].nonce);
    }
}
function canArm(mode,ledger,previousPassed,now){
    validateLedger(ledger);const next=phases[ledger.length];
    return !!next&&previousPassed===true&&mode.phase===next.id&&mode.url===next.url&&mode.limit===1
        &&typeof mode.nonce==='string'&&/^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)
        &&mode.expiresAt>now&&mode.expiresAt<=now+60000;
}
module.exports={validateApproval,validateLedger,canArm,phases};
