const fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto');
const sp=process.argv[2],serial=process.argv[3],classes={sp050:'ReportStoreProcessDeathTest',sp043:'ReplyStoreProcessDeathTest',sp048:'GoalStoreProcessDeathTest',sp046:'ObservedStoreProcessDeathTest',sp044:'AutoReplyGateProcessDeathTest'};
const adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe',root=path.resolve(__dirname,'../continue-ready-20261218/source',sp,'android/app/build/outputs/apk');
const id=JSON.parse(fs.readFileSync(root+'/debug/output-metadata.json')).applicationId;if(!id.endsWith('.qa.'+sp))throw Error('QA package required');
const runId=sp+'-'+Date.now(),file=__dirname+'/'+sp+'-'+serial+'-process.txt';let log='';
function run(args){let out;try{out=cp.execFileSync(adb,['-s',serial,...args],{encoding:'utf8',maxBuffer:8e6});return out;}catch(e){if(args[0]==='shell'&&args[1]==='pidof'&&e.status===1)return '';throw e;}finally{log+='\n$ adb '+args.join(' ')+'\n'+(out||'');fs.writeFileSync(file,log.replace(/\r+\n/g,'\n'));}}
function instrument(phase,nonce){return run(['shell','am','instrument','-w','-r','-e','class','com.socialpilot.app.feature.'+classes[sp],'-e','phase',phase,'-e','runId',nonce,id+'.test/androidx.test.runner.AndroidJUnitRunner']);}
function passed(out){return /OK \(1 test\)/.test(out)&&!/-[34]\b|FAILURES!!!|shortMsg=|Process crashed/.test(out);}
run(['install','-r','-t',root+'/debug/app-debug.apk']);run(['install','-r','-t',root+'/androidTest/debug/app-debug-androidTest.apk']);
const red=instrument('recover',runId+'-unseeded');if(!/FAILURES!!!/.test(red)||!/Recover needs persisted seed DB/.test(red))throw Error('Negative control did not reject unseeded recovery');
const seed=instrument('seed',runId);if(!passed(seed))throw Error('Seed failed '+file);const seedPid=seed.match(/qaPid=(\d+)/)?.[1];if(!seedPid)throw Error('Missing seed PID');
run(['shell','am','force-stop',id]);const stopped=run(['shell','ps']).split(/\r?\n/).filter(line=>line.trim().split(/\s+/).at(-1)===id);if(stopped.length)throw Error('Package still running');
const recover=instrument('recover',runId);if(!passed(recover))throw Error('Recovery failed '+file);const recoverPid=recover.match(/qaPid=(\d+)/)?.[1],persistedSeedPid=recover.match(/qaSeedPid=(\d+)/)?.[1];
if(!recoverPid||seedPid===recoverPid||persistedSeedPid!==seedPid)throw Error('PID proof invalid');
const sha=f=>crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');
const result={sp,serial,package:id,runId,actual:'PASS',negativeControl:'unseeded recover rejected',seedPid:Number(seedPid),recoverPid:Number(recoverPid),persistedSeedPid:Number(persistedSeedPid),forceStopped:true,log:path.basename(file),logSha256:sha(file),apkSha256:sha(root+'/debug/app-debug.apk'),testApkSha256:sha(root+'/androidTest/debug/app-debug-androidTest.apk'),at:new Date().toISOString()};
fs.writeFileSync(file.replace('.txt','.json'),JSON.stringify(result,null,2));console.log(result);
