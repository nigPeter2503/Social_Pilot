/* Offline target-resolution/proposal functions only. No HTTP, credentials or database access. */
'use strict';
const assert=require('node:assert/strict');
const PAGE='1427548503779474',CHANNEL='177aaa57-8803-4f30-ae25-68f82da5a07b';
const USER_LINK='https://www.facebook.com/permalink.php?story_fbid=pfbid0ksiaWjsF5JFcbeiAxb6pdgEbtvdBfcAAyLoCVM9ACWH8smqMJU5CTAx9oFqu13cql&id=61595979737773';
const DISCOVERY='https://graph.facebook.com/v27.0/1427548503779474/published_posts?fields=id%2Cfrom%7Bid%7D%2Cpermalink_url%2Ccreated_time%2Cshares&limit=1';
function publicIdentity(link){
    const url=new URL(link);
    assert.equal(url.protocol,'https:');assert.ok(['facebook.com','www.facebook.com','m.facebook.com'].includes(url.hostname));
    assert.equal(url.username,'');assert.equal(url.password,'');assert.equal(url.port,'');
    const token=url.pathname==='/permalink.php'?url.searchParams.get('story_fbid'):/\/posts\/([^/]+)\/?$/.exec(url.pathname)?.[1];
    assert.ok(token&&/^pfbid[A-Za-z0-9]{15,120}$/.test(token),'An exact pfbid is required, never guessed from a numeric ID');
    return {pfbid:token,publicPageId:url.searchParams.get('id')};
}
function makeResolutionProposal(){
    const identity=publicIdentity(USER_LINK);
    return {ticket:'SP-046',revision:'replacement-resolve-v1',status:'PROPOSED_NOT_AUTHORIZED',approvedGet:0,usedGet:0,requestedMaxGet:1,
        userInput:{url:USER_LINK,...identity,selection:'USER_REPORTED_LATEST_POST',uiShares:'USER_REPORTED_GT_ZERO',
            linkedPageConfirmedByUser:true,providerIdentityMappingVerified:false,uiObservationTimestamp:null,uiIsNotMeasurement:true},
        pinnedGrant:{channelId:CHANNEL,providerAccountId:PAGE,connectionRevision:1,apiVersion:'v27.0',
            grantDigest:'f3fc29dc87a38f33adc29de972bcc14b30efe952ab90b89f47459083d70ee18b'},
        phases:[{id:'RESOLVE_L1',url:DISCOVERY,maxGet:1,kind:'READ_ONLY_PUBLISHED_POST_ID_OWNER_PERMALINK_SHARE_PRESCREEN',
            createsRoot:false,createsGrant:false,createsMeasurement:false,maxRows:1}],
        acceptance:{exactPinnedPageOwner:true,exactUserPfbidInProviderPermalink:true,exactNumericPostIdPrefix:PAGE+'_',
            sharesNonnegativeIntegerPresent:true,canonicalNumericPermalinkWithoutPfbid:'UNRESOLVED_STOP_AND_ASK_USER_TO_CONFIRM_ID_NO_SECOND_GET',
            emptyMoreThanOneRowMissingNullWrongTypeOwnerOrPfbidMismatch:'STOP_NO_IMPORT_VERIFY_COLLECTION_OR_FALLBACK'},
        priorBudget:{approvedCeiling:11,usedGet:5,unusedCollectionSlots:6,oldSlotsFrozen:true,reuseOrTransferAllowed:false,reset:false},
        totalsIfApproved:{newIncrement:1,maxUsedAfterThisStep:6,aggregateCeilingIncludingFrozenOldSlots:12,
            futureCollectionCallsApprovedByThisProposal:0},
        future:{numericPostId:null,requestedNow:0,expectedSeparateVerifyAndRawBudget:9,
            exactUrlsGeneratedOnlyAfterIdentityResolved:true,rootImportNeedsExplicitApprovalIfMissing:true,
            oldFailedPostReceiptsPreserved:true,rawCountsDoNotProveAlignmentOrImpression:true},
        wirePolicy:{avd:'SP045_Live',package:'com.socialpilot.app.manualqa',method:'GET',listenerBeforeBoot:true,
            requireOnlinePolicyRouteAndClosedOpenProbes:true,sourceApkSignerGrantRoomPreflight:true,
            retries:0,redirects:0,pagination:0,discoveryPages:1,followerGet:0,denominatorGet:0,writeOperations:0,
            noCursorRawReactionCommentOrCredentialPersistence:true,stopOnMismatchOrPermissionAuthRateTransportCounterAnomaly:true,
            preserveOriginalAndCloneData:true}};
}
function inspectDiscovery(status,body){
    const stop=reason=>({resolved:false,reason,noRootGrantOrMeasurement:true});
    if(status!==200||!body||typeof body!=='object'||Array.isArray(body)||Object.hasOwn(body,'error'))return stop('HTTP_OR_PROVIDER_ERROR');
    if(!Array.isArray(body.data)||body.data.length!==1)return stop('EXACTLY_ONE_POST_REQUIRED');
    const row=body.data[0];if(!row||typeof row.id!=='string'||!new RegExp('^'+PAGE+'_[0-9]{5,30}$').test(row.id)
        ||row.from?.id!==PAGE)return stop('NUMERIC_POST_OR_OWNER_MISMATCH');
    let identity;try{identity=publicIdentity(row.permalink_url);}catch{return stop('PERMALINK_NOT_MAPPABLE_TO_PFBID');}
    if(identity.pfbid!==publicIdentity(USER_LINK).pfbid)return stop('PFBID_MISMATCH');
    if(identity.publicPageId&&![PAGE,publicIdentity(USER_LINK).publicPageId].includes(identity.publicPageId))return stop('PUBLIC_PAGE_ALIAS_MISMATCH');
    const count=row.shares?.count;
    if(!Number.isSafeInteger(count)||count<0)return stop('SHARE_COUNT_ABSENT_NULL_OR_INVALID');
    if(typeof row.created_time!=='string'||!Number.isFinite(Date.parse(row.created_time)))return stop('CREATED_TIME_INVALID');
    return {resolved:true,postId:row.id,ownerId:PAGE,permalink:USER_LINK,createdTime:new Date(row.created_time).toISOString(),
        shareShape:count===0?'EXPLICIT_ZERO':'POSITIVE',uiCountNotImported:true,noRootGrantOrMeasurement:true};
}
function makeBoundCollectionProposal(postId){
    assert.match(postId,/^1427548503779474_[0-9]{5,30}$/);
    assert.notEqual(postId,PAGE+'_122109617565532657','No automatic VS3 under a new name');
    const base='https://graph.facebook.com/v27.0/'+postId;
    const urls={reaction:base+'/reactions?summary=true&limit=1',comment:base+'/comments?summary=true&filter=toplevel&limit=1',share:base+'?fields=id%2Cshares'};
    const names=['NEW_VR','NEW_VC','NEW_VS','NEW_T1R','NEW_T1C','NEW_T1S','NEW_T2R','NEW_T2C','NEW_T2S'];
    const keys=['reaction','comment','share','reaction','comment','share','reaction','comment','share'];
    return {ticket:'SP-046',status:'PROPOSED_NOT_AUTHORIZED',approvedGet:0,usedGet:0,requestedMaxGet:9,postId,urls,
        requires:'USER_CONFIRMED_RESOLVE_L1_POST_ID_CURRENT_OWNER_GRANT_RECEIPT_AND_EXPLICIT_ROOT_IMPORT_IF_MISSING',
        phases:names.map((id,i)=>({id,url:urls[keys[i]],maxGet:1,createsMeasurement:i>=3,
            requires:i===0?['RESOLVE_L1_PASS']: [names[i-1]],...(i>=6?{baseline:names[i-3],minElapsedMillis:60000}:{})})),
        priorSlotsReusable:false,numericEngagementRateAcceptanceGuaranteed:false,
        preservesActualObservedAt:true,requiresIndependentAlignment:true,impressionDefinitionStillUnverified:true};
}
if(require.main===module)process.stdout.write(JSON.stringify(makeResolutionProposal(),null,2)+'\n');
module.exports={makeResolutionProposal,inspectDiscovery,makeBoundCollectionProposal,publicIdentity};
