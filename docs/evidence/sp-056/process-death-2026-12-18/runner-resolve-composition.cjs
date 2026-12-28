const {fs,path,cp,roots,stage}=require('../continue-ready-20261218/setup.cjs');const baseline=JSON.parse(fs.readFileSync(__dirname+'/baseline.json'));
const f='android/app/src/main/java/com/socialpilot/app/core/AppContainer.java',norm=s=>s.replace(/\r\n/g,'\n');let current=norm(fs.readFileSync(stage+'/sp046/'+f,'utf8'));
for(const sp of ['sp043','sp050']){
 const base=cp.execFileSync('git',['-C',roots[sp],'merge-base',baseline.sp046.head,baseline[sp].head],{encoding:'utf8'}).trim();
 const old=cp.execFileSync('git',['-C',roots[sp],'show',base+':'+f],{encoding:'utf8'});
 for(const [name,value]of [['base',old],['current',current],['incoming',fs.readFileSync(stage+'/'+sp+'/'+f,'utf8')]])fs.writeFileSync(__dirname+'/'+name+'.txt',norm(value));
 current=cp.execFileSync('git',['merge-file','-p','-L','composition','-L','base','-L',sp,__dirname+'/current.txt',__dirname+'/base.txt',__dirname+'/incoming.txt'],{encoding:'utf8'});
}
fs.writeFileSync(__dirname+'/composition/'+f,current);const report=JSON.parse(fs.readFileSync(__dirname+'/composition-inputs.json'));report.conflictsResolved='AppContainer line endings normalized; automatic three-way union, no semantic override';report.defaultPortsUnavailable=current.includes('ReplyDraftAccess.unavailable()')&&current.includes('WeeklyReportAccess.unavailable()');if(!report.defaultPortsUnavailable)throw Error('Default port gate lost');
fs.writeFileSync(__dirname+'/composition-inputs.json',JSON.stringify(report,null,2));console.log(report.conflictsResolved);
