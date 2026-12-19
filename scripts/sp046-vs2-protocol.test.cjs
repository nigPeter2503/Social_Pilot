'use strict';
const test = require('node:test'), assert = require('node:assert/strict'), fs = require('node:fs'), path = require('node:path');
const protocol = require('./sp046-vs2-protocol.cjs');
const root = path.resolve(__dirname, '..');
const proposal = JSON.parse(fs.readFileSync(path.join(root,'docs/contracts/sp046-share-followup-proposal.json')));
const prior = JSON.parse(fs.readFileSync(path.join(root,'docs/evidence/sp-046/live10-proxy-resume-2026-12-11/host-ledger.json')));
const receipt = () => ({approvalId:'SP046_VS2_20261211_ONE_PLUS_SIX',approval:'USER_CHAT_EXPLICIT_VS2_ONE_PLUS_SIX',
    approvedNewGet:1,approvedExistingCollectionSlots:6,priorUsedGet:4,approvedCumulativeCeiling:11,budgetReset:false,
    target:structuredClone(proposal.target),phases:structuredClone([...proposal.newPhases,...proposal.conditionalOldCollectionPhases])});
const mode = phase => ({phase,url:protocol.exact(phase),limit:1,nonce:'test-nonce',expiresAt:1500});
const ledger = size => protocol.phases.slice(0,size).map(phase => ({phase,url:protocol.exact(phase),nonce:'prior-'+phase}));
test('new receipt keeps four prior calls immutable and permits only the seven exact phases',()=>{
    assert.deepEqual(protocol.validateApproval(receipt(),prior),protocol.phases);
    const changed=structuredClone(prior);changed[3].phase='VS2';assert.throws(()=>protocol.validateApproval(receipt(),changed));
});
test('new approval cannot reset or enlarge old/new budgets or target',()=>{
    for(const [key,value] of [['approvedNewGet',2],['priorUsedGet',0],['approvedCumulativeCeiling',12],['budgetReset',true]]){
        const a=receipt();a[key]=value;assert.throws(()=>protocol.validateApproval(a,prior));
    }
    const a=receipt();a.target.localPostId='different';assert.throws(()=>protocol.validateApproval(a,prior));
});
test('URL changes, parameter expansion and reordering are rejected',()=>{
    const a=receipt();a.phases[0].url+='&extra=1';assert.throws(()=>protocol.validateApproval(a,prior));
    const b=receipt();b.phases.reverse();assert.throws(()=>protocol.validateApproval(b,prior));
});
test('host cannot arm a collection after failed or missing VS2 result',()=>{
    assert.equal(protocol.canArm(mode('VS2'),[],false,1000),true);
    assert.equal(protocol.canArm(mode('T1R'),ledger(1),false,1000),false);
    assert.equal(protocol.canArm(mode('T1R'),ledger(1),true,1000),true);
});
test('stale nonce window, excess budget, duplicate and out-of-order phases fail closed',()=>{
    assert.equal(protocol.canArm({...mode('VS2'),expiresAt:999},[],true,1000),false);
    assert.equal(protocol.canArm({...mode('VS2'),limit:2},[],true,1000),false);
    assert.equal(protocol.canArm(mode('VS2'),ledger(1),true,1000),false);
    assert.equal(protocol.canArm(mode('T2S'),ledger(7),true,1000),false);
    assert.throws(()=>protocol.validateLedger([{phase:'T1R',url:protocol.exact('T1R'),nonce:'n'}]));
});
