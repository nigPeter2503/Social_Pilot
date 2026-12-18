'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {proposal,phases,canArm}=require('./sp046-public-share-protocol.cjs');
const now=proposal.history.d1ReceivedAtMillis+1_000_000;
const receipt=()=>({approvalId:proposal.approvalIdIfAuthorized,approval:'EXPLICIT_USER_CHAT_PUBLIC_SHARE_ONE_GET',approvedNewGet:1,
    priorUsedGet:8,cumulativeCeiling:23,budgetReset:false,oldDifferentTargetSlotsFrozen:6,releaseExistingEight:true,
    target:structuredClone(proposal.target),phases:structuredClone(phases),failedHistory:structuredClone(proposal.history),
    userUiControl:{postId:proposal.target.postId,action:'PUBLIC_FEED',context:'POST_FEED',count:1,checkedAt:now}});
const mode=i=>({phase:phases[i].id,url:phases[i].url,limit:1,nonce:'OFFLINE_UNIT_ONLY',expiresAt:now+30000});
const ledger=n=>phases.slice(0,n).map((x,i)=>({phase:x.id,url:x.url,nonce:'SYNTHETIC_'+i,receivedAt:now-60000}));
test('one new GET only; eight same IDs/URLs reference old approval and six other slots stay frozen',()=>{
    const old=require('../docs/contracts/sp046-confirmed-target-collection-proposal.json');
    assert.deepEqual(phases.slice(1).map(x=>[x.id,x.url]),old.phases.slice(1).map(x=>[x.id,x.url]));
    assert.equal(new Set(phases.map(x=>x.url)).size,3);assert.equal(proposal.newMetaGetApproved,0);
    assert.equal(canArm(mode(0),[],proposal,true,now),false);assert.equal(canArm(mode(0),[],receipt(),true,now),true);
});
test('Messenger/photo/absent/zero/stale/future UI counter and reused approval cannot authorize PUBLIC_VS',()=>{
    for(const patch of [{action:'MESSENGER_SEND'},{context:'PHOTO_VIEW'},{count:0},{count:null},{checkedAt:now-900001},{checkedAt:now+1}]){
        const r=receipt();Object.assign(r.userUiControl,patch);assert.equal(canArm(mode(0),[],r,true,now),false);
    }
    assert.equal(canArm(mode(0),[],{...receipt(),approvalId:'SP046_CONFIRMED9_20261211'},true,now),false);
    assert.equal(canArm(mode(0),[],{...receipt(),approvedNewGet:9},true,now),false);
});
test('explicit resume permission and successful fresh verify required; no replay or target/grant expansion',()=>{
    assert.equal(canArm(mode(1),ledger(1),{...receipt(),releaseExistingEight:false},true,now),false);
    assert.equal(canArm(mode(1),ledger(1),receipt(),false,now),false);
    assert.equal(canArm(mode(1),ledger(1),receipt(),true,now),true);
    assert.equal(canArm(mode(0),ledger(1),receipt(),true,now),false);
    const r=receipt();r.target.revision=2;assert.equal(canArm(mode(0),[],r,true,now),false);
    assert.equal(canArm({...mode(0),url:phases[0].url+'&fields=other'},[],receipt(),true,now),false);
});
test('T2 waits for each real T1 receipt; only the nine ordered phases can run',()=>{
    const rows=ledger(6);rows[3].receivedAt=now-59999;assert.equal(canArm(mode(6),rows,receipt(),true,now),false);
    rows[3].receivedAt=now-60000;assert.equal(canArm(mode(6),rows,receipt(),true,now),true);
    assert.equal(canArm(mode(8),ledger(9),receipt(),true,now),false);
    const reset=receipt();reset.failedHistory.newVsPassed=true;assert.equal(canArm(mode(0),[],reset,true,now),false);
});
