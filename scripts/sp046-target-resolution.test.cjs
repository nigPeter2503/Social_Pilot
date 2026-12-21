'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {makeResolutionProposal,inspectDiscovery,makeBoundCollectionProposal,publicIdentity}=require('./sp046-target-resolution.cjs');
const p=makeResolutionProposal();
const body=()=>({data:[{id:'1427548503779474_1234567',from:{id:'1427548503779474'},permalink_url:p.userInput.url,
    created_time:'2026-12-11T15:00:00+0000',shares:{count:3}}],paging:{cursors:{after:'MO_PHONG-do-not-export'}}});
test('user link and positive UI observation are inputs, never provider proof or approval',()=>{
    assert.equal(p.approvedGet,0);assert.equal(p.usedGet,0);assert.equal(p.requestedMaxGet,1);
    assert.equal(p.userInput.providerIdentityMappingVerified,false);assert.equal(p.userInput.uiIsNotMeasurement,true);
    assert.equal(p.userInput.publicPageId,'61595979737773');
    assert.equal(p.pinnedGrant.providerAccountId,'1427548503779474');
});
test('one exact published_posts URL, no new post URL guessed and no old slots transferred',()=>{
    assert.equal(p.phases.length,1);assert.equal(p.phases[0].maxRows,1);
    assert.equal(p.phases[0].url,'https://graph.facebook.com/v27.0/1427548503779474/published_posts?fields=id%2Cfrom%7Bid%7D%2Cpermalink_url%2Ccreated_time%2Cshares&limit=1');
    assert.equal(p.priorBudget.oldSlotsFrozen,true);assert.equal(p.priorBudget.reuseOrTransferAllowed,false);
    assert.equal(p.totalsIfApproved.maxUsedAfterThisStep,6);assert.equal(p.future.numericPostId,null);
});
test('pfbid mapping needs provider permalink plus exact owner, not numeric string arithmetic',()=>{
    assert.equal(inspectDiscovery(200,body()).resolved,true);
    const wrong=body();wrong.data[0].from.id='61595979737773';assert.equal(inspectDiscovery(200,wrong).resolved,false);
    const numeric=body();numeric.data[0].permalink_url='https://www.facebook.com/1427548503779474/posts/1234567';
    assert.equal(inspectDiscovery(200,numeric).reason,'PERMALINK_NOT_MAPPABLE_TO_PFBID');
    assert.throws(()=>publicIdentity('https://evil.invalid/posts/'+p.userInput.pfbid));
});
test('missing/null shares or provider errors stop rather than assign zero or retry',()=>{
    for(const shares of [undefined,null,{}, {count:null},{count:'3'},{count:-1}]){const b=body();b.data[0].shares=shares;assert.equal(inspectDiscovery(200,b).resolved,false);}
    assert.equal(inspectDiscovery(403,body()).resolved,false);
    assert.equal(inspectDiscovery(200,{...body(),error:{code:200}}).resolved,false);
    const zero=body();zero.data[0].shares.count=0;assert.equal(inspectDiscovery(200,zero).shareShape,'EXPLICIT_ZERO');
});
test('no fallback for empty, multiple or wrong post/alias; cursors and counts are not exported',()=>{
    assert.equal(inspectDiscovery(200,{data:[]}).resolved,false);
    assert.equal(inspectDiscovery(200,{data:[...body().data,...body().data]}).resolved,false);
    const wrong=body();wrong.data[0].permalink_url=p.userInput.url.replace(p.userInput.pfbid,'pfbid000000000000000000000');
    assert.equal(inspectDiscovery(200,wrong).reason,'PFBID_MISMATCH');
    const output=inspectDiscovery(200,body());assert.equal(output.noRootGrantOrMeasurement,true);
    assert.equal(Object.hasOwn(output,'count'),false);assert.equal(JSON.stringify(output).includes('do-not-export'),false);
    const extra=body();extra.data[0].permalink_url+='&access_token=MO_PHONG-private&cursor=MO_PHONG-cursor';
    const safe=inspectDiscovery(200,extra);assert.equal(safe.resolved,true);
    assert.equal(JSON.stringify(safe).includes('MO_PHONG'),false);assert.equal(safe.permalink,p.userInput.url);
});
test('future nine GETs have three URLs only after numeric target is resolved, no old VS3',()=>{
    assert.throws(()=>makeBoundCollectionProposal(p.userInput.pfbid));
    assert.throws(()=>makeBoundCollectionProposal('1427548503779474_122109617565532657'));
    const later=makeBoundCollectionProposal('1427548503779474_1234567');
    assert.equal(later.approvedGet,0);assert.equal(later.phases.length,9);
    assert.equal(new Set(later.phases.map(x=>x.url)).size,3);
    assert.equal(later.priorSlotsReusable,false);assert.equal(later.numericEngagementRateAcceptanceGuaranteed,false);
    for(const phase of later.phases.slice(6))assert.equal(phase.baseline,phase.id.replace('T2','T1'));
});
