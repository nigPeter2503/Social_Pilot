const test=require('node:test'),assert=require('node:assert/strict');
const protocol=require('./sp046-confirmed-protocol.cjs'),fs=require('node:fs'),path=require('node:path');
const read=f=>JSON.parse(fs.readFileSync(path.join(__dirname,'..',f),'utf8'));
const proposal=read('docs/contracts/sp046-confirmed-target-collection-proposal.json');
const prior=read('docs/evidence/sp-046/resolve-l1-2026-12-11/cumulative-host-ledger.json');
const approval=()=>({approvalId:'SP046_CONFIRMED9_20261211',approval:'USER_CHAT_ALL_CURRENT_PROPOSED_BUDGETS',
    approvedNewGet:9,priorUsedGet:6,cumulativeCeiling:21,oldSlotsFrozen:6,budgetReset:false,
    target:{postId:proposal.postId,localPostId:proposal.targetLocalId},pinnedGrant:proposal.pinnedGrant,phases:structuredClone(proposal.phases)});
const mode=(i=0)=>({phase:proposal.phases[i].id,url:proposal.phases[i].url,limit:1,nonce:'synthetic-new-nonce',expiresAt:2000});
test('new authority is nine exact phases for one confirmed existing root, old six requests retained',()=>{
    protocol.validateApproval(approval(),prior);
    for(const [key,value] of [['approvedNewGet',10],['priorUsedGet',0],['cumulativeCeiling',22],['oldSlotsFrozen',0],['budgetReset',true]]){
        const r=approval();r[key]=value;assert.throws(()=>protocol.validateApproval(r,prior));
    }
    assert.throws(()=>protocol.validateApproval(approval(),prior.slice(0,5)));
});
test('owner, target, grant, URL expansion and out of order verify are rejected',()=>{
    for(const change of [r=>r.target.postId='1427548503779474_122109617565532657',r=>r.target.localPostId='other',
        r=>r.pinnedGrant={...r.pinnedGrant,connectionRevision:2},r=>r.phases[0].url+='&extra=1',r=>r.phases.reverse()]){
        const r=approval();change(r);assert.throws(()=>protocol.validateApproval(r,prior));
    }
    assert.equal(protocol.canArm(mode(1),[],true,1000),false);
});
test('failed share never unlocks another URL and cannot be retried',()=>{
    const ledger=[{...mode(0)}];protocol.validateLedger(ledger);
    assert.equal(protocol.canArm(mode(1),ledger,false,1000),false);
    assert.equal(protocol.canArm(mode(0),ledger,true,1000),false);
    assert.equal(protocol.canArm(mode(1),ledger,true,1000),true);
});
test('one reservation per phase, exact nonce window and no follower or tenth request',()=>{
    assert.equal(protocol.canArm(mode(),[],true,1000),true);
    for(const overrides of [{limit:2},{expiresAt:1000},{expiresAt:61001},{nonce:'../bad'},
        {url:'https://graph.facebook.com/v27.0/1427548503779474?fields=followers_count'}])
        assert.equal(protocol.canArm({...mode(),...overrides},[],true,1000),false);
    const full=proposal.phases.map((p,i)=>({...mode(i)}));
    assert.equal(protocol.canArm(mode(),full,true,1000),false);
    assert.throws(()=>protocol.validateLedger([...full,mode()]));
});
