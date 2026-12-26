'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {proposal,phases,validateApproval,canArm}=require('./sp046-observed-follower-protocol.cjs');
const now=2_000_000;
const receipt=()=>({approvalId:proposal.approvalIdIfAuthorized,approval:'EXPLICIT_USER_SIX_NEW_HTTP_GET',additionalApprovedGet:6,priorUsedGet:17,cumulativeCeiling:29,oldSixRemainFrozen:true,budgetReset:false,target:structuredClone(proposal.target),phases:structuredClone(phases),policyDecision:{status:'EXPLICIT_VERSIONED_CONTRACT_ACK',reference:'OFFLINE_SYNTHETIC_TEST_NOT_ACTUAL_ACK',engagementDefinitionId:proposal.observationPolicy.engagementDefinitionId,rateDefinitionId:proposal.observationPolicy.rateDefinitionId,maxSpanMillis:30000,contractVersion:'0.2.0',defaultContractVersion:'0.1.0',optIn:true,sourceCommit:'f'.repeat(40),acks:Object.fromEntries(['bob35306','dat532006','PhuocThien06'].map(login=>[login,{decision:'ACCEPT_VERSIONED_CONTRACT',contractVersion:'0.2.0',sourceCommit:'f'.repeat(40),reference:'https://github.com/nigPeter2503/Social_Pilot/pull/127#issuecomment-1'}]))},runtimeHarness:{ready:true,sourceCommit:'b'.repeat(40),appSha256:'c'.repeat(64),testSha256:'d'.repeat(64),signerSha256:'e'.repeat(64)}});
const mode=i=>({phase:phases[i].id,url:phases[i].url,limit:1,nonce:'OFFLINE_UNIT_ONLY_NEW',expiresAt:now+30000});
const rows=n=>phases.slice(0,n).map((p,i)=>({phase:p.id,url:p.url,nonce:'OLD_OFFLINE_'+i,passed:true,admitted:1,network:1,sent:1,receivedAt:now-60000}));
test('two exact URLs and six new slots, no old budget reuse or implicit approval',()=>{
 assert.equal(phases.length,6);assert.equal(new Set(phases.map(p=>p.url)).size,2);assert.equal(proposal.newApprovedHttpGet,0);
 assert.equal(canArm(mode(0),[],proposal,now),false);assert.equal(canArm(mode(0),[],receipt(),now),true);
 assert.equal(new URL(proposal.urls.B).searchParams.get('fields'),proposal.expandedFields);
 assert.ok(!proposal.urls.B.includes('insights'));assert.ok(proposal.urls.F.endsWith('fields=id%2Cfollowers_count'));
});
test('budget approval alone is not policy ACK or a built runtime harness',()=>{
 const a=receipt();a.policyDecision.status='PENDING';assert.equal(canArm(mode(0),[],a,now),false);
 const b=receipt();b.runtimeHarness.ready=false;assert.equal(canArm(mode(0),[],b,now),false);
 const c=receipt();c.approvalId='SP046_PUBLIC_SHARE_RESUME_20261212_ONE_PLUS8';assert.throws(()=>validateApproval(c));
});
test('scope, grant, URL, definition, envelope and total budget expansion all reject',()=>{
 for(const mutate of [r=>r.target.revision++,r=>r.target.grantDigest='a'.repeat(64),r=>r.policyDecision.maxSpanMillis=60000,r=>r.cumulativeCeiling=30,r=>r.oldSixRemainFrozen=false,r=>r.budgetReset=true]){const r=receipt();mutate(r);assert.equal(canArm(mode(0),[],r,now),false);}
 assert.equal(canArm({...mode(0),url:phases[0].url+'&other=1'},[],receipt(),now),false);
 assert.equal(canArm({...mode(0),limit:2},[],receipt(),now),false);
});
test('one-use ordered phases, failing counters and nonce replay fail closed',()=>{
 assert.equal(canArm(mode(0),rows(1),receipt(),now),false);
 for(const patch of [{passed:false},{sent:0},{network:2},{receivedAt:now+1}]){const r=rows(1);Object.assign(r[0],patch);assert.equal(canArm(mode(1),r,receipt(),now),false);}
 const r=rows(1);assert.equal(canArm({...mode(1),nonce:r[0].nonce},r,receipt(),now),false);
 assert.equal(canArm(mode(5),rows(6),receipt(),now),false);
});
test('T2 waits60s and paired follower leaves local30s envelope; no fabricated clocks',()=>{
 const a=rows(4);a[2].receivedAt=now-59999;assert.equal(canArm(mode(4),a,receipt(),now),false);
 a[2].receivedAt=now-60000;assert.equal(canArm(mode(4),a,receipt(),now),true);
 const b=rows(3);b[2].receivedAt=now-25001;assert.equal(canArm(mode(3),b,receipt(),now),false);
 b[2].receivedAt=now-25000;assert.equal(canArm(mode(3),b,receipt(),now),true);
});

test('consumer semantics comment alone cannot authorize versioned DTO or arm collection',()=>{
 const r=receipt();r.policyDecision.acks.PhuocThien06.decision='SEMANTICS_ACK';
 assert.equal(canArm(mode(0),[],r,now),false);
 const missing=receipt();delete missing.policyDecision.acks.dat532006;assert.equal(canArm(mode(0),[],missing,now),false);
 const old=receipt();old.policyDecision.contractVersion='0.1.0';assert.equal(canArm(mode(0),[],old,now),false);
 const source=receipt();source.policyDecision.acks.dat532006.sourceCommit='0'.repeat(40);assert.equal(canArm(mode(0),[],source,now),false);
});
