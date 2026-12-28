const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
const r=require('./receipt.json'),s=require('./summary.json'),a=require('./crash-accepted.json'),b=require('./crash-recovery.json'),m=require('../matrix.json'),previous=require('../reader-touch-2026-12-20/receipt.json');
assert.equal(r.id,'E104');assert.match(r.sourceHead,/^[a-f0-9]{40}$/);assert.equal(r.productionSourceChanged,false);
assert.equal(r.jvmBaseline.executedThisTurn,false);assert.equal(r.jvmBaseline.tests,previous.unit.tests);assert.equal(r.jvmBaseline.sourceHead,previous.sourceHead);
assert.equal(s.passed,23);assert.equal(s.newPassed,7);assert.equal(s.expectedInterruptedSeeds,1);
assert.equal(s.forceStoppedAlive,true);assert.equal(String(s.seedPid),s.livePidAtKill);assert.notEqual(s.seedPid,s.restorePid);
assert.equal(s.seedPid,a.seedPid);assert.equal(s.restorePid,b.restorePid);assert.equal(s.seedPid,b.seedPid);
assert.equal(a.barrier,'HTTP_RETURNED_ID_BEFORE_DISPATCHER_CONFIRM');assert.equal(a.providerAcceptedId,'789');assert.equal(a.posts,1);assert.equal(a.gets,0);assert.equal(a.state,'DISPATCHING');assert.equal(a.receipts,0);
assert.equal(b.state,'UNKNOWN');assert.equal(b.ui,'UNKNOWN');assert.equal(b.sendDisabled,true);assert.equal(b.resends,0);assert.equal(b.attempts,1);assert.equal(b.receipts,0);assert.equal(b.integrity,'ok');
assert.equal(r.lint.errors,0);assert.equal(r.liveReplies+r.liveReadbacks+r.aiCalls,0);assert.equal(r.acceptance,false);
assert.equal(m.rows.filter(x=>!x.optional).length,44);assert.equal(m.rows.filter(x=>x.optional).length,2);assert.equal(m.rows.filter(x=>x.status==='ĐẠT').length,0);assert.equal(m.rc,null);assert.equal(m.locked,false);
for(const artifact of r.artifacts){const bytes=fs.readFileSync(path.join(__dirname,artifact.path));assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),artifact.sha256);}
for(const [file,count] of [['device.txt',20],['process-seed.txt',1],['process-restore.txt',1],['crash-restore.txt',1]])assert.match(fs.readFileSync(path.join(__dirname,file),'utf8'),new RegExp(`OK \\(${count} tests?\\)`));
assert.doesNotMatch(fs.readFileSync(path.join(__dirname,'crash-seed.txt'),'utf8'),/OK \(1 test\)/);
assert.match(fs.readFileSync(path.join(__dirname,'crash-seed.txt'),'utf8'),/qaBarrier=HTTP_RETURNED_ID_BEFORE_DISPATCHER_CONFIRM/);
assert.match(fs.readFileSync(path.join(__dirname,'crash-seed.txt'),'utf8'),/shortMsg=Process crashed/);
assert.match(fs.readFileSync(path.join(__dirname,'build.txt'),'utf8'),/BUILD SUCCESSFUL/);
console.log('E104 hashes, HTTPS integration, live-PID kill barrier, UNKNOWN/no-resend recovery and unchanged matrix PASS');
