'use strict';
const assert=require('node:assert/strict');
const {makeResolutionProposal}=require('./sp046-target-resolution.cjs');
const proposal=makeResolutionProposal(),phase='RESOLVE_L1',url=proposal.phases[0].url;
const oldBase='https://graph.facebook.com/v27.0/1427548503779474_122109617565532657';
const oldUrls={O1:oldBase+'?fields=id%2Cfrom%7Bid%7D',VR:oldBase+'/reactions?summary=true&limit=1',
    VC:oldBase+'/comments?summary=true&filter=toplevel&limit=1',VS:oldBase+'?fields=id%2Cshares',VS2:oldBase+'?fields=id%2Cshares'};
function validateApproval(receipt,prior){
    assert.equal(receipt.approvalId,'SP046_RESOLVE_L1_20261211_ONE');
    assert.equal(receipt.approval,'USER_CHAT_EXPLICIT_RESOLVE_L1_ONE');
    assert.equal(receipt.approvedNewGet,1);assert.equal(receipt.priorUsedGet,5);assert.equal(receipt.cumulativeCeiling,12);
    assert.equal(receipt.oldSlotsFrozen,6);assert.equal(receipt.budgetReset,false);
    assert.deepEqual(receipt.pinnedGrant,proposal.pinnedGrant);
    assert.equal(receipt.target.pfbid,proposal.userInput.pfbid);assert.equal(receipt.target.url,proposal.userInput.url);
    assert.equal(receipt.target.publicPageId,proposal.userInput.publicPageId);
    assert.deepEqual(receipt.phases.map(p=>({id:p.id,url:p.url,maxGet:p.maxGet})),[{id:phase,url,maxGet:1}]);
    assert.deepEqual(prior.map(p=>p.phase),['O1','VR','VC','VS','VS2']);
    for(const item of prior){assert.equal(item.url,oldUrls[item.phase]);assert.ok(item.nonce);}
}
function validateLedger(ledger){
    assert.ok(Array.isArray(ledger)&&ledger.length<=1);
    if(ledger.length){assert.equal(ledger[0].phase,phase);assert.equal(ledger[0].url,url);assert.ok(ledger[0].nonce);}
}
function canArm(mode,ledger,unused,now){
    validateLedger(ledger);
    return ledger.length===0&&mode.phase===phase&&mode.url===url&&mode.limit===1
        &&typeof mode.nonce==='string'&&/^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)
        &&mode.expiresAt>now&&mode.expiresAt<=now+60000;
}
module.exports={validateApproval,validateLedger,canArm,phase,url};
