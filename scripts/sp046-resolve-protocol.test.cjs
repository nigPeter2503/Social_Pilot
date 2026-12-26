'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path');
const p=require('./sp046-resolve-protocol.cjs');
const proposal=require('./sp046-target-resolution.cjs').makeResolutionProposal();
const prior=JSON.parse(fs.readFileSync(path.join(__dirname,'../docs/evidence/sp-046/vs2-2026-12-11/cumulative-host-ledger.json')));
const receipt=()=>({approvalId:'SP046_RESOLVE_L1_20261211_ONE',approval:'USER_CHAT_EXPLICIT_RESOLVE_L1_ONE',approvedNewGet:1,priorUsedGet:5,
    cumulativeCeiling:12,oldSlotsFrozen:6,budgetReset:false,pinnedGrant:structuredClone(proposal.pinnedGrant),
    target:structuredClone(proposal.userInput),phases:structuredClone(proposal.phases)});
const mode=()=>({phase:p.phase,url:p.url,limit:1,nonce:'MO_PHONG-once',expiresAt:2000});
test('L1 receipt permits exactly one new URL without resetting five previous calls',()=>{
    p.validateApproval(receipt(),prior);
    for(const [key,value] of [['priorUsedGet',0],['approvedNewGet',2],['cumulativeCeiling',13],['budgetReset',true]]){
        const r=receipt();r[key]=value;assert.throws(()=>p.validateApproval(r,prior));
    }
});
test('alternate target or expanded URL/phase is rejected',()=>{
    const r=receipt();r.phases[0].url+='&after=anything';assert.throws(()=>p.validateApproval(r,prior));
    const s=receipt();s.target.pfbid='different';assert.throws(()=>p.validateApproval(s,prior));
    const t=receipt();t.phases.push({...t.phases[0],id:'NEW_VR'});assert.throws(()=>p.validateApproval(t,prior));
});
test('host ledger cannot repeat L1 or arm any verify/collection after resolution',()=>{
    assert.equal(p.canArm(mode(),[],false,1000),true);
    assert.equal(p.canArm(mode(),[{phase:p.phase,url:p.url,nonce:'used'}],true,1000),false);
    assert.equal(p.canArm({...mode(),phase:'NEW_VR'},[],true,1000),false);
    assert.equal(p.canArm({...mode(),limit:2},[],true,1000),false);
});
test('stale arm and malformed/duplicate/prior phase ledger fail closed',()=>{
    assert.equal(p.canArm({...mode(),expiresAt:999},[],true,1000),false);
    assert.throws(()=>p.validateLedger([{phase:'VS2',url:p.url,nonce:'wrong'}]));
    assert.throws(()=>p.validateLedger([{phase:p.phase,url:p.url,nonce:'a'},{phase:p.phase,url:p.url,nonce:'b'}]));
    assert.throws(()=>p.validateApproval(receipt(),prior.slice(0,4)));
});
