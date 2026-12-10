const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto'),assert=require('assert/strict');
const root='D:/CNTT/mobile/Social_Pilot-SP045-production',work=__dirname,ev=root+'/docs/evidence/sp-045/post-verification-2026-12-09';
const read=p=>fs.readFileSync(p,'utf8').replace(/^\uFEFF/,'');
const json=p=>JSON.parse(read(p));
const write=(p,v)=>fs.writeFileSync(p,JSON.stringify(v,null,2)+'\n');
const git=(...args)=>cp.execFileSync('git',['-C',root,...args],{encoding:'utf8'}).trim();
const sha=b=>crypto.createHash('sha256').update(b).digest('hex');
const source=git('rev-parse','HEAD');
assert.equal(source,'1a03b72b560ad54270ac86217bdc780d05e09b8a');
const files=git('diff','--name-only','e3ab52fbf61d6bd422b755a248d41629756bf0d6',source,'--','android').split('\n');
const descriptors=files.map(p=>({path:p,sha256:sha(fs.readFileSync(root+'/'+p)),gitBlobSha1:git('rev-parse',source+':'+p)}));
const overlay=sha(Buffer.from(descriptors.map(f=>f.path+'\0'+f.sha256+'\n').join('')));
const artifacts=['app.apk','normal-test.apk','isolated-test.apk'].map(name=>({path:work+'/'+name,sha256:sha(fs.readFileSync(work+'/'+name))}));
const suites=fs.readdirSync(root+'/android/app/build/test-results/testDebugUnitTest').filter(p=>/^TEST-.*\.xml$/.test(p));
const jvm={tests:0,failures:0,errors:0,skipped:0,suites:suites.length};
for(const file of suites){const attrs=read(root+'/android/app/build/test-results/testDebugUnitTest/'+file).match(/<testsuite\s[^>]*>/)[0];for(const key of ['tests','failures','errors','skipped'])jvm[key]+=Number(attrs.match(new RegExp(' '+key+'="(\\d+)"'))[1]);}
assert.deepEqual(jvm,{tests:771,failures:0,errors:0,skipped:0,suites:52});
const lintXml=read(root+'/android/app/build/reports/lint-results-debug.xml');
const lint={errors:(lintXml.match(/severity="Error"/g)||[]).length,warnings:(lintXml.match(/severity="Warning"/g)||[]).length};
assert.equal(lint.errors,0);assert.equal(lint.warnings,74);
for(const build of ['build-green.txt','isolated-build-quoted.txt'])assert.match(read(work+'/'+build),/BUILD SUCCESSFUL/);
const devices={};
for(const api of [23,36]){
  const focus=read(work+`/focus-api${api}.txt`);assert.match(focus,/OK \(35 tests\)/);assert.doesNotMatch(focus,/FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED/);
  const runs=[...read(work+`/api${api}.txt`).matchAll(/OK \((\d+) tests?\)/g)].map(x=>Number(x[1]));assert.deepEqual(runs,[89,5,1,1]);
  for(const phase of ['seed','inspect','cleanup'])assert.match(read(work+`/startup-${phase}-api${api}.txt`),/OK \(1 test\)/);
  assert.equal(read(work+`/startup-before-api${api}.txt`),read(work+`/startup-after-api${api}.txt`));
  assert.match(read(work+`/inventory-qa-api${api}.txt`),/OK \(1 test\)/);
  for(const phase of ['seed','resume'])assert.match(read(work+`/post-restart-${phase}-api${api}.txt`),/OK \(1 test\)/);
  devices['api'+api]={focusedPostCases:35,newPostVerificationCases:23,productionRuns:runs,startupInventoryInvocations:4,postProcessRestartInvocations:2,totalInvocations:137,provider:'FAKE/MO_PHONG including API_THAT namespace',metaRequests:0,startupFourChecksums:'PASS_UNCHANGED',postRestart:'PASS_DIFFERENT_PID_ORIGINAL_JOURNAL_ZERO_COLLECTIONS'};
}
const coverage={durableRestore:'PASS_ORIGINAL_IDENTITY_NO_SNAPSHOT_REPIN',absentVersusExplicitDecision:'PASS',equalValueNewDecision:'PASS_RED_TO_GREEN_API23_THEN_BOTH_APIS',credentialRevision:'PASS',credentialReferenceOnly:'PASS_ONLY_REFERENCE_CHANGED',threeExpiryComponentsIndividually:'PASS',cancelBeforeAdmission:'PASS_ZERO_HTTP_AND_CALLBACK',cancelDuringGet:'PASS_LATE_RESPONSE_NO_CALLBACK_NO_JOURNAL',concurrentVerification:'PASS_ONE_CAS_WINNER_TWO_GET',disconnectReconnect:'PASS_A_R_PLUS_1_B_JOURNAL_RETAINED',storageFailure:'PASS_TRANSACTION_ROLLBACK_RETAINED_GOOD_JOURNAL',malformedJournal:'PASS_LOCAL_ERROR_ZERO_HTTP',queryPostVersionOwnership:'PASS',journalIdentity:'PASS_ORIGINAL_UUID_TARGET_DEFINITIONS_GRANT_AND_RESTART',production401:'PASS_DIAGNOSTIC_COMMITTED_BEFORE_RECONNECT_LAST_GOOD_RETAINED',cancelAtExactCommitBoundary:'NOT_RUN_SEPARATE_BOUNDARY_RACE; Pending monitor linearizes delivery/commit with cancel',sameLabelFollowerHarnessConcurrentBeforeFirstCommit:'NOT_RUN_SEPARATE_EXISTING_FOLLOWER_HARNESS_CASE',mediaDiscovery:'NOT_RUN_NO_SEPARATE_MEDIA_METADATA_PROBE; media is explicit verification input',linkedInExplicitVerification:'NOT_IMPLEMENTED_THIS_INCREMENT',realProviderFaultInjection:'NOT_RUN',fullUiInstrumentation:'NOT_RUN',postLive:'NOT_RUN_BUDGET_ZERO',productionV8Consumer:'NOT_RUN_WAIT_MAIN_V7_SHA'};
const results={ticket:'SP-045',owner:'Tô Lãng Nghị (TV4)',assessmentDate:'2026-12-09',sourceCommit:source,changeBase:'e3ab52fbf61d6bd422b755a248d41629756bf0d6',sourceOverlaySha256:overlay,sourceManifest:'docs/evidence/sp-045/post-verification-2026-12-09/source-manifest.json',main:'b5dc95fee71c52e07222c64a8a8c05cc401e19b1',appDatabaseVersion:7,schemaChanged:false,capabilityJsonFormat:'v1 envelope; legacy arrays readable; decision event UUID; independent POST journal; older binaries cannot read envelope',jvm,lint,devices,postBinding:{ownership:'CURRENT_LOCAL_PUBLISHEDPOST_AND_SCOPE',target:'EXACT_QUERY_PERIOD_VERSION_MEDIA_ORIGINAL_GRANT_AND_DECISION',defaultEvidence:'UNVERIFIED_UNTIL_EXPLICIT_VERIFICATION',durableVerificationProducer:'IMPLEMENTED_OFFLINE_FAKE_PASS',live:'NOT_RUN',roomCollection:'PASS_EXACT_LOCAL_AND_COLLECTION_ID_ZERO_LAST_GOOD_401_ORDERING'},coverage,liveSourceCommit:'076a16f706350ea03e9b0a220d0380f521fe172c',followerLive:json(ev+'/historical-sp-045-current-verification.json').followerLive,metaRequestsThisContinuation:0,remainingAuthorizedMetaRequests:0,productionV8Gate:'WAIT_MAIN_V7_SHA',ticketComplete:false,mergeOrIssueClose:false,sourceState:'SOURCE_COMMITTED',equalValueDecisionRegression:{red:'decision-red-api23.txt: expected verified=false; actual true',redSource:'ChannelRepository-red.txt; canonical/raw hashes in decision-red-source.json',green:'35 focused tests each API include regression'},historicalIterations:'JDK25 configuration failure, checked-exception fixture compilation failure and unquoted Gradle property are retained as setup/build iterations; none counted as passing tests. Baseline capture remains separate.'};
write(ev+'/results.json',results);write(root+'/docs/sp-045-current-verification.json',results);
write(ev+'/jvm-summary.json',jvm);
const manifest={sourceCommit:source,changeBase:results.changeBase,sourceState:'SOURCE_COMMITTED',mainAtGate:results.main,files:descriptors,sourceOverlaySha256:overlay,artifacts,hashBasis:'Source SHA256 hashes working bytes. Git blob IDs pin canonical committed source. Overlay = SHA256(sorted path + NUL + source SHA256 + LF). APKs copied from final normal and isolated builds before device tests.'};
write(ev+'/source-manifest.json',manifest);
const allFiles=git('ls-files','android').split('\n').map(p=>({path:p,gitBlob:git('rev-parse',source+':'+p),sha256:sha(fs.readFileSync(root+'/'+p))}));
write(root+'/docs/sp-045-file-manifest.json',{ticket:'SP-045',date:'2026-12-09',state:'SOURCE_COMMITTED',codeRevision:source,sourceCommit:source,base:results.main,changeBase:results.changeBase,sourceOverlaySha256:overlay,sourceManifest:results.sourceManifest,files:allFiles,artifacts,historicalManifest:'evidence/sp-045/post-verification-2026-12-09/historical-sp-045-file-manifest.json'});
const live=json(ev+'/historical-sp-045-live-manifest.json');
Object.assign(live,{assessmentDate:'2026-12-09',status:'DURABLE_POST_VERIFICATION_FAKE_PASS_HISTORICAL_FOLLOWER_ONLY',codeRevision:source,sourceCommit:source,sourceOverlaySha256:overlay,sourceManifest:results.sourceManifest,evidence:'sp-045-post-verification-2026-12-09.md',previousEvidence:'docs/evidence/sp-045/post-verification-2026-12-09/historical-sp-045-live-manifest.json',publication:'https://github.com/nigPeter2503/Social_Pilot/pull/119',publicationReceipt:'D:/CNTT/mobile/SP045-SP046-PUBLICATION-2026-12-09.json',recheckPrompt:'docs/sp-045-post-verification-2026-12-09.md',validationBasis:'Durable POST producer and verification PASS offline FAKE on this source. Six follower GET remain historical source076a16f; no new live acceptance.',blockerOwners:['Nghị: remaining focused race/media and POST live harness/acceptance; no generic Meta ACK blocker','Reviewers: shared capability JSON format and source; main v7 SHA gates SP-046 production7->8']});
for(const metric of live.metrics)if(metric.subject==='POST')metric.reason='Exact-target durable producer and explicit POST verification implemented/tested FAKE; live T1/T2 NOT_RUN with remaining budget0.';
write(root+'/docs/sp-045-live-manifest.json',live);
fs.writeFileSync(ev+'/source.patch',cp.execFileSync('git',['-C',root,'diff',results.changeBase,source,'--','android']));
for(const name of fs.readdirSync(work).filter(n=>/\.(txt|json|ps1)$/.test(n) && !/^publication-/.test(n))){
 if(name==='ChannelRepository-fixed.java')continue;
 fs.copyFileSync(work+'/'+name,ev+'/'+name);
}
fs.copyFileSync(work+'/ChannelRepository-red.java',ev+'/ChannelRepository-red.txt');
write(ev+'/decision-red-source.json',{sourceState:'UNCOMMITTED_RED_REPRODUCTION',productionSourceSha256:sha(fs.readFileSync(work+'/ChannelRepository-red.java')),differenceFromGreen:'Fresh postDecisionRef assignment disabled; otherwise same production source',test:'equalValueNewDecisionCannotReviveStaleVerification; method unchanged in final source',artifacts:['decision-red-app.apk','decision-red-test.apk'].map(n=>({path:work+'/'+n,sha256:sha(fs.readFileSync(work+'/'+n))})),expected:'verified=false',actual:'verified=true; assertFalse failed',api:23,notCountedInGreenResults:true});
fs.copyFileSync(root+'/android/app/build/reports/lint-results-debug.xml',ev+'/lint.xml');
console.log(JSON.stringify({source,files:files.length,jvm,lint,devices,overlay},null,2));
