'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {canArm,proposal}=require('./sp046-shares-object-protocol.cjs');
// Synthetic authorization exclusively for offline unit tests; never a live receipt.
const receipt=()=>({approvalId:proposal.approvalIdIfAuthorized,approval:'EXPLICIT_USER_CHAT_SHARES_OBJECT_D1',
    approvedNewGet:1,priorUsedGet:7,cumulativeCeiling:22,oldFrozenSlots:14,phase:proposal.phase,
    url:proposal.url,target:structuredClone(proposal.target),automaticResume:false});
const mode=()=>({phase:proposal.phase,url:proposal.url,limit:1,nonce:'offline_test_only',expiresAt:2000});
test('proposal and historical authorization cannot arm a new phase',()=>{
    assert.equal(canArm(mode(),[],proposal,1000),false);
    assert.equal(canArm(mode(),[],{...receipt(),approvalId:'SP046_CONFIRMED9_20261211'},1000),false);
    assert.equal(proposal.budget.approved,0);assert.equal(proposal.budget.used,0);
});
test('exact independently approved request only, consumption is terminal',()=>{
    assert.equal(canArm(mode(),[],receipt(),1000),true);
    for(const ledger of [[{phase:proposal.phase,sent:0}],[{phase:proposal.phase,sent:1}],null])
        assert.equal(canArm(mode(),ledger,receipt(),1000),false);
});
test('no target, grant, budget, phase or query expansion',()=>{
    for(const patch of [{url:proposal.url+'&limit=2'},{phase:'NEW_T1S'},{limit:2},{expiresAt:61001},{expiresAt:1000}])
        assert.equal(canArm({...mode(),...patch},[],receipt(),1000),false);
    for(const patch of [{approvedNewGet:0},{oldFrozenSlots:0},{priorUsedGet:6},{automaticResume:true},
        {target:{...proposal.target,revision:2}}])assert.equal(canArm(mode(),[],{...receipt(),...patch},1000),false);
});
