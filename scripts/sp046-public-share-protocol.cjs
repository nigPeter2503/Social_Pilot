'use strict';
const assert=require('node:assert/strict');
const proposal=require('../docs/contracts/sp046-public-share-resume-proposal.json');
const phases=proposal.phases;
function validateApproval(receipt) {
    assert.equal(receipt.approvalId,proposal.approvalIdIfAuthorized);
    assert.equal(receipt.approval,'EXPLICIT_USER_CHAT_PUBLIC_SHARE_ONE_GET');
    assert.equal(receipt.approvedNewGet,1);assert.equal(receipt.priorUsedGet,8);
    assert.equal(receipt.cumulativeCeiling,23);assert.equal(receipt.budgetReset,false);
    assert.equal(receipt.oldDifferentTargetSlotsFrozen,6);
    assert.equal(typeof receipt.releaseExistingEight,'boolean');
    assert.deepEqual(receipt.target,proposal.target);assert.deepEqual(receipt.phases,phases);
    assert.deepEqual(receipt.failedHistory,proposal.history);
}
function validateLedger(ledger) {
    assert.ok(Array.isArray(ledger)&&ledger.length<=9);
    for(let i=0;i<ledger.length;i++){
        assert.equal(ledger[i].phase,phases[i].id);assert.equal(ledger[i].url,phases[i].url);
        assert.ok(ledger[i].nonce);
    }
}
function validUi(ui,now) {
    return !!ui&&ui.postId===proposal.target.postId&&ui.action==='PUBLIC_FEED'&&ui.context==='POST_FEED'
        &&Number.isSafeInteger(ui.count)&&ui.count>0&&Number.isSafeInteger(ui.checkedAt)
        &&ui.checkedAt>proposal.history.d1ReceivedAtMillis&&ui.checkedAt<=now
        &&now-ui.checkedAt<=proposal.uiControl.maximumCounterObservationAgeMillis;
}
function canArm(mode,ledger,receipt,previousPassed,now) {
    try {
        validateApproval(receipt);validateLedger(ledger);
        const next=phases[ledger.length];
        if(!next||previousPassed!==true||mode.phase!==next.id||mode.url!==next.url||mode.limit!==1
            ||typeof mode.nonce!=='string'||!/^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)
            ||!Number.isSafeInteger(now)||!Number.isSafeInteger(mode.expiresAt)
            ||mode.expiresAt<=now||mode.expiresAt>now+60000)return false;
        if(ledger.length===0)return validUi(receipt.userUiControl,now);
        if(!receipt.releaseExistingEight)return false;
        if(ledger.length>=6){
            const baseline=ledger[ledger.length-3].receivedAt;
            if(!Number.isSafeInteger(baseline)||baseline>now||now-baseline<60000)return false;
        }
        return true;
    } catch { return false; }
}
module.exports={proposal,phases,validateApproval,validateLedger,validUi,canArm};
