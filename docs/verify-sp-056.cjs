const fs=require('fs'),path=require('path');const root=path.resolve(__dirname,'..');
const read=f=>fs.readFileSync(path.join(root,f),'utf8');const assert=(ok,msg)=>{if(!ok)throw Error(msg)};
const requirementRows=read('docs/requirements.md').split(/\r?\n/).filter(l=>/^\| F\d\.[BN]\d+ \|/.test(l));
const required=requirementRows.filter(l=>!l.includes('Optional')).map(l=>l.split('|')[1].trim());
const optional=requirementRows.filter(l=>l.includes('Optional')).map(l=>l.split('|')[1].trim());
const briefIds=[...read('docs/TaskBrief/W4-W5/week-4-5-taskbrief.md').matchAll(/^\| (F\d\.[BN]\d+) \|/gm)].map(x=>x[1]);
const m=JSON.parse(read('docs/evidence/sp-056/matrix.json'));const rows=m.rows.filter(r=>!r.optional),opts=m.rows.filter(r=>r.optional);
assert(required.length===44&&required.filter(x=>x.includes('.B')).length===33&&required.filter(x=>x.includes('.N')).length===11,'authoritative counts');
assert(rows.length===44&&opts.length===2&&new Set(m.rows.map(r=>r.id)).size===46,'matrix counts/duplicate');
assert(JSON.stringify([...required].sort())===JSON.stringify(rows.map(r=>r.id).sort()),'missing/unknown IDs');
assert(JSON.stringify([...optional].sort())===JSON.stringify(opts.map(r=>r.id).sort()),'optional mismatch');
assert(JSON.stringify([...required].sort())===JSON.stringify([...new Set(briefIds)].sort()),'brief/requirements mismatch');
const index=JSON.parse(read('docs/evidence/sp-056/evidence-index.json')).evidence;const ids=new Set(index.map(e=>e.id));
const statuses=new Set(['ĐẠT','MỘT_PHẦN','CHƯA_ĐẠT','BỊ_CHẶN','CHƯA_KẾT_LUẬN']);let counts={};
for(const r of m.rows){assert(statuses.has(r.status),'unknown status');assert(r.owner&&r.expected&&r.actual&&r.blocker,'missing row provenance');for(const id of r.sources)assert(ids.has(id),'dangling source');if(!r.optional)counts[r.status]=(counts[r.status]||0)+1;if(r.status==='ĐẠT')assert(r.rc&&r.executionDate&&r.confirmedBy&&r.sources.length,'unsupported acceptance');}
for(const e of index){assert(/^[a-f0-9]{40}$/.test(e.sourceSha)&&/^[a-f0-9]{64}$/.test(e.contentSha256),'source hashes');assert(e.url.includes('/blob/'+e.sourceSha+'/'),'unpinned link');}
const d=JSON.parse(read('docs/evidence/sp-056/dataset-index.json'));assert(d.briefs.count===20&&d.briefs.VI===10&&d.briefs.EN===10,'brief counts');assert(new Set(d.briefs.rows.map(x=>x.sampleId)).size===20,'brief duplicate');assert(d.comments.count===60,'comment count');const actual=d.comments.actual;assert(actual.valid+actual.errors===60,'comment valid/error sum');let matrixSum=0,offDiagonal=0;for(let i=0;i<5;i++){assert(actual.matrix[i].length===5,'matrix shape');for(let j=0;j<5;j++){matrixSum+=actual.matrix[i][j];if(i!==j)offDiagonal+=actual.matrix[i][j];}}assert(matrixSum===actual.valid&&offDiagonal===actual.wrong,'matrix accounting');const branches=d.briefs.rows.flatMap(r=>r.actualBranches);assert(branches.length===28&&branches.filter(b=>b.state==='COMPLETE').length===26&&branches.filter(b=>b.state==='FAILED').length===2,'brief actual trace totals');
for(const file of ['docs/sp-056-working-matrix.md','docs/sp-056-storyboard.md'])for(const match of read(file).matchAll(/\]\(([^)]+)\)/g)){const target=match[1];if(!/^https?:/.test(target))assert(fs.existsSync(path.resolve(path.dirname(path.join(root,file)),target.split('#')[0])),'missing local link '+target);}

// New owner inputs are captured separately from acceptance and immutable source identities.
assert(m.locked===false&&m.rc===null,'working matrix must stay unlocked/no RC');
assert(new Set(index.map(e=>e.id)).size===index.length,'duplicate evidence ID');
const crypto=require('crypto');
for(const e of index.filter(e=>e.resultSnapshot)){
 const ref=e.resultSnapshot;
 const absolute=path.resolve(root,ref.file);
 assert(absolute.startsWith(root+path.sep),'snapshot outside repository');
 const text=fs.readFileSync(absolute,'utf8').replace(/\r\n/g,'\n');
 assert(ref.hashNormalization==='UTF8-LF','unknown snapshot normalization');
 assert(crypto.createHash('sha256').update(text).digest('hex')===ref.contentSha256,'snapshot content hash mismatch');
 assert(crypto.createHash('sha1').update(Buffer.from('blob '+Buffer.byteLength(text)+'\0')).update(text).digest('hex')===ref.gitBlob,'snapshot Git blob mismatch');
 assert(/^[a-f0-9]{40}$/.test(ref.sourceSha)&&ref.url.endsWith('/blob/'+ref.sourceSha+'/'+ref.file),'snapshot URL mismatch');
 const capture=JSON.parse(text);
 const artifact=capture.artifacts.find(a=>a.path===e.file&&a.sourceSha===e.sourceSha&&a.pr===e.sourcePr);
 assert(artifact&&artifact.gitBlobVerified&&artifact.sha256===e.contentSha256&&artifact.gitBlob===e.gitBlob&&artifact.url===e.url,'captured source mismatch');
 assert(capture.rc===null&&capture.locked===false&&capture.prs.some(p=>p.number===e.sourcePr&&p.head===e.sourceSha),'captured PR/source mismatch');
}
for(const run of d.briefs.additionalRuns||[]){
 assert(run.sumWithHistoricalRun===false&&run.fixture===true,'additional runs must remain separate fixtures');
 assert(run.count===20&&run.VI===10&&run.EN===10&&new Set(run.branches.map(b=>b.sampleId)).size===20,'additional run sample totals');
 assert(run.branches.length===28&&run.branches.filter(b=>b.state==='COMPLETE').length===26&&run.branches.filter(b=>b.state==='FAILED').length===2,'additional run branch totals');
 for(const id of run.evidence)assert(ids.has(id),'additional run dangling evidence');
}
for(const item of d.comments.additionalValidation||[])assert(item.changesGoldOrPredictions===false&&item.evidence.every(id=>ids.has(id)),'parser validation is not new model evaluation');
for(const file of ['docs/evidence/sp-056/updates-2026-12-15/README.md'])for(const match of read(file).matchAll(/\]\(([^)]+)\)/g)){const target=match[1];if(!/^https?:/.test(target))assert(fs.existsSync(path.resolve(path.dirname(path.join(root,file)),target.split('#')[0])),'missing update link '+target);}

// QA owner capture is documentary evidence, separate from acceptance and branch results.
const evidenceIndex=JSON.parse(read('docs/evidence/sp-056/evidence-index.json'));
const qaRef=evidenceIndex.qaCapture;
const qaEntry=index.find(e=>e.id===qaRef.evidence);
const qaText=read(qaRef.file).replace(/\r\n/g,'\n');
const qa=JSON.parse(qaText);
assert(qaEntry&&qaEntry.file===qaRef.file&&qaEntry.kind==='OWNER_REPORTED_QA_CAPTURE','QA evidence entry');
assert(crypto.createHash('sha256').update(qaText).digest('hex')===qaEntry.contentSha256,'QA capture hash');
assert(qa.sourceSha===qaRef.sourceSha&&qa.ci.headSha===qa.sourceSha&&qaEntry.actualExecutionSource===qa.sourceSha,'QA source mismatch');
assert(qa.comment.url.endsWith('#issuecomment-'+qa.comment.id)&&qa.comment.author&&qa.comment.createdAt&&qa.comment.updatedAt,'QA owner provenance');
assert(qa.ci.kind==='GITHUB_API_VERIFIED'&&qa.ci.status==='completed'&&qa.ci.conclusion==='success'&&qa.ci.jobs.length===2&&qa.ci.jobs.every(j=>j.conclusion==='success'),'QA CI source/result');
assert(qa.rc===null&&qa.locked===false&&qa.acceptance===false&&qaRef.acceptance===false,'QA is not RC acceptance');
assert(qa.artifacts.some(a=>a.id===16858210554&&a.name==='socialpilot-debug-apk'),'QA artifact identity');
for(const hash of [qa.ownerReported.apkSha256,qa.ownerReported.debugCertificateSha256])assert(/^[a-f0-9]{64}$/.test(hash),'QA owner hash format');
assert(qa.ownerReported.apkHashTarget.includes('NOT the artifact ZIP'),'APK/ZIP distinction');
assert(qa.independentActions.apiRunAndArtifactMetadataVerified===true&&['apkDownloaded','apkInstalled','apkHashVerified','signerVerified','deviceTestsRun'].every(k=>qa.independentActions[k]===false),'QA independent/owner boundary');
assert(qa.ownerReported.devices.length===2&&qa.ownerReported.devices.every(d=>[23,36].includes(d.api)&&d.fixtureCasesPassed===75&&d.checkpoint.includes('excluded')),'QA device/count boundary');
assert(qa.cases.length===10&&new Set(qa.cases.map(c=>c.id)).size===10&&qa.cases.every((c,i)=>c.id==='E'+String(i+1).padStart(2,'0')&&c.kind==='OWNER_REPORTED_QA_FIXTURE'&&c.associationOnly===true&&c.acceptance===false&&c.observed&&c.notRunAndDependencies),'QA E01-E10');
assert(m.qaMappings.length===qa.cases.length&&m.qaMappings.every(q=>q.evidence===qaEntry.id&&q.associationOnly===true&&q.acceptance===false&&qa.cases.some(c=>c.id===q.case&&JSON.stringify(c.relatedRequirements)===JSON.stringify(q.requirements))&&q.requirements.every(id=>required.includes(id))),'QA requirement association');
for(const file of ['docs/evidence/sp-056/updates-2026-12-15/qa-sp052.md'])for(const match of read(file).matchAll(/\]\(([^)]+)\)/g)){const target=match[1];if(!/^https?:/.test(target))assert(fs.existsSync(path.resolve(path.dirname(path.join(root,file)),target.split('#')[0])),'missing QA link '+target);}

// Documentary mapping packets never count as runtime or acceptance evidence.
const designCapture=JSON.parse(read(evidenceIndex.documentaryCapture));
assert(designCapture.locked===false&&designCapture.rc===null&&designCapture.artifacts.length===4,'design capture boundary');
assert(m.documentaryMappings.length===4,'design mapping count');
for(const a of designCapture.artifacts){
 const e=index.find(e=>e.id===a.id),mapping=m.documentaryMappings.find(d=>d.evidence===a.id);
 assert(e&&mapping&&e.kind==='DOCUMENTARY_DESIGN_HANDOFF_NOT_RUNTIME'&&e.status==='HANDOFF_READY'&&e.runtimeImplemented===false&&e.acceptance===false&&e.remoteBytesVerified===true,'design evidence classification');
 assert(e.sourceSha===a.sourceSha&&e.contentSha256===a.contentSha256&&e.url===a.url&&/^[a-f0-9]{40}$/.test(e.gitBlob),'design source identity');
 assert(mapping.kind===e.kind&&mapping.status==='HANDOFF_READY'&&mapping.runtimeImplemented===false&&mapping.acceptance===false&&JSON.stringify(mapping.requirements)===JSON.stringify(a.requirements)&&mapping.requirements.every(id=>required.includes(id)),'design requirement links');
}


// Source-pinned integration captures, 2026-12-16. Branch QA never changes acceptance.
const integration=evidenceIndex.integrationCapture;
const integrationText=read(integration.file).replace(/\r\n/g,'\n');
const integrationEntry=index.find(e=>e.id===integration.evidence);
const integrationData=JSON.parse(integrationText);
assert(integrationEntry&&integrationEntry.kind==='SOURCE_PINNED_BRANCH_INTEGRATION_NOT_RC','integration evidence kind');
assert(crypto.createHash('sha256').update(integrationText).digest('hex')===integrationEntry.contentSha256,'integration capture hash');
assert(integrationData.acceptance===false&&integrationData.locked===false&&integrationData.rc===null&&integration.acceptance===false,'integration not acceptance');
assert(integrationData.main===integration.main&&integrationData.checks.length===6&&new Set(integrationData.checks.map(c=>c.pr)).size===6,'integration source/branch count');
for(const c of integrationData.checks){
 assert(/^[a-f0-9]{40}$/.test(c.source)&&c.sourceAfter===c.source&&/^[a-f0-9]{40}$/.test(c.androidTree),'integration immutable execution source');
 assert(c.exit===0&&c.jvm.tests>0&&c.jvm.suites>0&&c.jvm.failures===0&&c.jvm.errors===0&&c.jvm.skipped===0&&c.sumAcrossBranches===false&&c.lint.errors===0,'integration local check result');
}
assert(integrationData.device.source===integrationData.checks.find(c=>c.pr===127).source&&integrationData.device.ordinaryCasesPerApi===46&&integrationData.device.phasePairsPerApi===3&&integrationData.device.sumPhasesWithOrdinary===false&&integrationData.device.logs.length===14,'device evidence boundary');
for(const log of integrationData.device.logs)assert(/^[a-f0-9]{64}$/.test(log.sha256)&&/^OK \(\d+ tests?\)$/.test(log.result),'device log identity/result');
const reviewEntry=index.find(e=>e.id===integration.reviewEvidence);
const reviewText=read(reviewEntry.file).replace(/\r\n/g,'\n');const reviewData=JSON.parse(reviewText);
assert(reviewEntry.kind==='INDEPENDENT_BRANCH_REVIEW_NOT_RC'&&crypto.createHash('sha256').update(reviewText).digest('hex')===reviewEntry.contentSha256,'review capture kind/hash');
assert(reviewData.acceptance===false&&reviewData.rc===null&&reviewData.locked===false&&reviewData.metaCalls===0&&reviewData.realAiCalls===0,'review fixture boundary');
const review146=reviewData.runs.find(r=>r.pr===146),review157=reviewData.runs.find(r=>r.pr===157);
assert(review146.devices.find(d=>d.api===36).failed===1&&review146.devices.find(d=>d.api===36).profileTestsPassed===7&&review146.limitation.includes('NOT'),'retain original Espresso failure');
assert(review157.containsMain155===false&&review157.extraJvmProbes.sumWithFull===false&&review157.extraJvmProbes.passed===2,'review157 not current main/count boundary');
assert(m.integrationMappings.length===3&&m.integrationMappings.every(q=>ids.has(q.evidence)&&q.associationOnly===true&&q.acceptance===false&&q.requirements.every(id=>required.includes(id))),'integration requirement association');
for(const id of ['E047','E048','E049']){const e=index.find(e=>e.id===id);assert(e&&e.acceptance===false&&e.rc===null&&/^[a-f0-9]{40}$/.test(e.gitBlob),'integration indexed provenance');}
for(const f of [integration.readme,'docs/sp-056-working-matrix.md'])for(const match of read(f).matchAll(/\]\(([^)]+)\)/g)){const target=match[1];if(!/^https?:/.test(target))assert(fs.existsSync(path.resolve(path.dirname(path.join(root,f)),target.split('#')[0])),'missing integration link '+target);}

const result={commitments:44,B:33,N:11,optional:2,counts,total:Object.values(counts).reduce((a,b)=>a+b,0),locked:false};assert(result.total===44,'status sum');console.log(JSON.stringify(result,null,2));

// New source/result capture and storyboard must preserve all historical acceptance rows.
require("./verify-sp056-ready-inputs.cjs");

require("./verify-sp056-owner-fixes.cjs");

require("./verify-sp056-runtime-implementation.cjs");

require("./verify-sp056-continuation.cjs");

require("./verify-sp056-execution.cjs");
