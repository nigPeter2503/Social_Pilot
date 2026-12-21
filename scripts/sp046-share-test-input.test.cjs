'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {assess}=require('./sp046-share-test-input.cjs');
const input=()=>({postId:'1427548503779474_122117042619532657',action:'MESSENGER_SEND',counterChecked:false,counterSeen:false,displayedCount:null,counterContext:'UNKNOWN'});
test('Messenger send without an observed counter supplies no positive or zero provider value',()=>{
    const r=assess(input());assert.equal(r.positiveUiCounterEstablished,false);assert.equal(r.providerCount,null);
    assert.equal(r.messengerSendEstablishesPositivePostShares,false);assert.equal(r.providerOmissionCauseProven,false);
    assert.equal(r.available,false);assert.equal(r.createsMeasurement,false);assert.equal(r.newMetaGet,0);
});
test('a feed reshare action alone is not an observed numeric counter either',()=>{
    assert.equal(assess({...input(),action:'FEED_RESHARE'}).positiveUiCounterEstablished,false);
});
test('a user-observed positive feed counter stays user evidence, never a provider sample',()=>{
    const r=assess({...input(),action:'FEED_RESHARE',counterChecked:true,counterSeen:true,displayedCount:1,counterContext:'POST_FEED'});
    assert.equal(r.positivePostFeedCounterEstablished,true);assert.equal(r.providerCount,null);assert.equal(r.available,false);
});
test('photo UI or explicit UI zero do not establish positive feed shares',()=>{
    assert.equal(assess({...input(),counterChecked:true,counterSeen:true,displayedCount:1,counterContext:'PHOTO_VIEW'}).positivePostFeedCounterEstablished,false);
    assert.equal(assess({...input(),counterChecked:true,counterSeen:true,displayedCount:0,counterContext:'POST_FEED'}).positiveUiCounterEstablished,false);
});
test('checking UI and seeing no counter is distinct from never checking; neither is numeric zero',()=>{
    assert.equal(assess(input()).counterObservation,'NOT_CHECKED');
    const r=assess({...input(),counterChecked:true});assert.equal(r.counterObservation,'CHECKED_NO_VISIBLE_COUNTER');
    assert.equal(r.observedUiCount,null);assert.equal(r.providerCount,null);assert.equal(r.available,false);
    assert.throws(()=>assess({...input(),counterSeen:true,displayedCount:1,counterContext:'POST_FEED'}));
});
test('unseen numeric guesses, vague strings, negatives, fractions and another target are rejected',()=>{
    assert.throws(()=>assess({...input(),displayedCount:1}));
    for(const value of ['>0','1',-1,0.5])assert.throws(()=>assess({...input(),counterChecked:true,counterSeen:true,displayedCount:value}));
    assert.throws(()=>assess({...input(),postId:'another-post'}));
});
