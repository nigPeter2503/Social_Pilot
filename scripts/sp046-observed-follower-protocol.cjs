'use strict';
// Offline contract only: no network/host listener or permission is created by this module.
const assert=require('node:assert/strict');
const proposal=require('../docs/contracts/sp046-observed-follower-six-get-proposal.json');
const phases=proposal.phases;
function validateApproval(r){
 assert.equal(r.approvalId,proposal.approvalIdIfAuthorized);
 assert.equal(r.approval,'EXPLICIT_USER_SIX_NEW_HTTP_GET');assert.equal(r.additionalApprovedGet,6);
 assert.equal(r.priorUsedGet,17);assert.equal(r.cumulativeCeiling,29);assert.equal(r.oldSixRemainFrozen,true);assert.equal(r.budgetReset,false);
 assert.deepEqual(r.target,proposal.target);assert.deepEqual(r.phases,phases);
 assert.equal(r.policyDecision.status,'EXPLICIT_VERSIONED_CONTRACT_ACK');
 assert.equal(r.policyDecision.engagementDefinitionId,proposal.observationPolicy.engagementDefinitionId);
 assert.equal(r.policyDecision.rateDefinitionId,proposal.observationPolicy.rateDefinitionId);
 assert.equal(r.policyDecision.maxSpanMillis,30000);
 assert.ok(typeof r.policyDecision.reference==='string'&&r.policyDecision.reference.length>0);
 assert.equal(r.policyDecision.contractVersion,'0.2.0');
 assert.equal(r.policyDecision.defaultContractVersion,'0.1.0');assert.equal(r.policyDecision.optIn,true);
 // Consumer semantics ACK alone is not an accepted, versioned DTO contract or a schema approval.
 for(const login of ['bob35306','dat532006','PhuocThien06']){
  const ack=r.policyDecision.acks?.[login];assert.equal(ack?.decision,'ACCEPT_VERSIONED_CONTRACT');
  assert.equal(ack.contractVersion,'0.2.0');assert.match(ack.sourceCommit,/^[0-9a-f]{40}$/);
  assert.equal(ack.sourceCommit,r.policyDecision.sourceCommit);
  assert.match(ack.reference,/^https:\/\/github\.com\/nigPeter2503\/Social_Pilot\/(pull|issues)\/\d+#(issuecomment-|discussion_r|pullrequestreview-)\d+$/);
 }
 assert.match(r.policyDecision.sourceCommit,/^[0-9a-f]{40}$/);
 assert.equal(r.runtimeHarness.ready,true);assert.match(r.runtimeHarness.sourceCommit,/^[0-9a-f]{40}$/);
 for(const key of ['appSha256','testSha256','signerSha256'])assert.match(r.runtimeHarness[key],/^[0-9a-f]{64}$/);
}
function validateLedger(rows){
 assert.ok(Array.isArray(rows)&&rows.length<=6);const nonces=new Set();
 rows.forEach((r,i)=>{assert.equal(r.phase,phases[i].id);assert.equal(r.url,phases[i].url);assert.match(r.nonce,/^[A-Za-z0-9_-]{1,80}$/);assert.equal(nonces.has(r.nonce),false);nonces.add(r.nonce);assert.equal(r.passed,true);assert.equal(r.admitted,1);assert.equal(r.network,1);assert.equal(r.sent,1);assert.ok(Number.isSafeInteger(r.receivedAt));});
}
function canArm(mode,rows,approval,now){
 try{
  validateApproval(approval);validateLedger(rows);const next=phases[rows.length];
  if(!next||mode.phase!==next.id||mode.url!==next.url||mode.limit!==1||!Number.isSafeInteger(now)
    ||!Number.isSafeInteger(mode.expiresAt)||mode.expiresAt<=now||mode.expiresAt>now+60000
    ||typeof mode.nonce!=='string'||!/^[A-Za-z0-9_-]{1,80}$/.test(mode.nonce)||rows.some(r=>r.nonce===mode.nonce))return false;
  if(rows.some(r=>r.receivedAt>now))return false;
  if(rows.length>=4&&now-rows[rows.length-2].receivedAt<60000)return false;
  // Leave at least five seconds of the local envelope before starting the follower request.
  // Final paired-window validation still runs after response; this is not a provider time guarantee.
  if(rows.length===3||rows.length===5){const post=rows[rows.length-1];if(now-post.receivedAt>25000)return false;}
  return true;
 }catch{return false;}
}
module.exports={proposal,phases,validateApproval,validateLedger,canArm};
