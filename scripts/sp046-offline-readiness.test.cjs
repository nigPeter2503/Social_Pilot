'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {audit, validateProposal, validateLedger} = require('./sp046-offline-readiness.cjs');
const proposal = () => JSON.parse(fs.readFileSync(path.join(__dirname,'../docs/contracts/sp046-meta-get-proposal.json'),'utf8'));
const ledger = p => p.phases.map((phase,i) => ({phase:phase.id,url:p.urls[phase.urlKey],admitted:1,network:1,sent:1,
    outcome:i===0?'EXACT_OWNER':i<4?'VERIFIED_CURRENT_TARGET':'SAVED_VALUE_OR_GAP',
    receivedAt:100000+i*60000,measurementCreated:phase.createsMeasurement}));
test('historical real follower reconciliation is distinct from new GET authority', () => {
    const result=audit(); assert.equal(result.metaGet,0); assert.equal(result.budget.approvedGet,0);
    assert.equal(result.historicalPost.localIdReuseAllowed,false);
    for(const account of result.followerReconciliation){assert.equal(account.delta,0);assert.equal(account.growthPercent,0);}
});
test('four exact URLs have a bounded ten-phase budget; self approval is rejected', () => {
    const p=proposal(); assert.deepEqual(validateProposal(p).byUrl,{owner:1,reaction:3,comment:3,share:3});
    p.approvedMaxGet=10; assert.throws(()=>validateProposal(p));
});
test('URL expansion, filter change, follower and retry are rejected', () => {
    for(const mutate of [p=>p.urls.comment=p.urls.comment.replace('toplevel','stream'),p=>p.urls.reaction+='&after=unexpected',
        p=>p.urls.follower='https://graph.facebook.com/',p=>p.wirePolicy.retries=1,
        p=>p.wirePolicy.method='POST',p=>p.phases[1].kind='COLLECT_T1',p=>p.wirePolicy.avd='Pixel_9']){
        const p=proposal();mutate(p);assert.throws(()=>validateProposal(p));
    }
});
test('verify never becomes a measurement and cannot be reordered', () => {
    const p=proposal(), events=ledger(p);events[1].measurementCreated=true;assert.throws(()=>validateLedger(p,events));
    const swapped=ledger(p);[swapped[1],swapped[4]]=[swapped[4],swapped[1]];assert.throws(()=>validateLedger(p,swapped));
});
test('permission refusal or omitted verify terminates the run, without promoting AVAILABLE', () => {
    for(const outcome of ['PERMISSION_REQUIRED','PROVIDER_OMITTED','AUTH_REQUIRED','INVALID_RESPONSE']){
        const p=proposal(), events=ledger(p);events[1].outcome=outcome;
        assert.equal(validateLedger(p,events.slice(0,2)).terminalStop,true);
        assert.throws(()=>validateLedger(p,events));
    }
});
test('a full raw ledger still proves neither alignment nor numeric E/ER', () => {
    const p=proposal(), result=validateLedger(p,ledger(p));assert.equal(result.complete,true);
    assert.equal(result.numericEngagementAccepted,false);assert.equal(result.numericRateAccepted,false);
});
test('replay, duplicate wire calls, early T2 and secret-bearing ledger fields fail closed', () => {
    const p=proposal();
    for(const mutate of [e=>e.push(e[9]),e=>e[4].sent=2,e=>e.forEach((event,i)=>event.receivedAt=100000+i),
        e=>e[0].headers={private:'not allowed'},e=>e[4].url=e[4].url+'&limit=2']){
        const events=ledger(p);mutate(events);assert.throws(()=>validateLedger(p,events));
    }
});
