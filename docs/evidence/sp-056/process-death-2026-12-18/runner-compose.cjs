const {fs,path,cp,roots,stage}=require('../continue-ready-20261218/setup.cjs');
const baseline=JSON.parse(fs.readFileSync(__dirname+'/baseline.json'));const dest=__dirname+'/composition';
function copy(a,b){fs.mkdirSync(b,{recursive:true});for(const e of fs.readdirSync(a,{withFileTypes:true})){if(['.git','.gradle','build','node_modules','.idea','.kotlin'].includes(e.name))continue;const x=path.join(a,e.name),y=path.join(b,e.name);if(e.isDirectory())copy(x,y);else if(e.isFile())fs.copyFileSync(x,y);}}
if(fs.existsSync(dest))throw Error('Composition exists');copy(stage+'/sp046',dest);
const git=(root,args)=>cp.execFileSync('git',['-C',root,...args],{maxBuffer:32e6});let conflicts=[],merged=[];
for(const sp of ['sp043','sp048','sp044','sp050']){
 const root=roots[sp],head=baseline[sp].head,base=git(root,['merge-base',baseline.sp046.head,head]).toString().trim();
 const files=git(root,['diff','--name-only',base,head,'--','android']).toString().trim().split('\n').filter(Boolean);
 // New process harness files have not been committed yet; overlay them as tested source too.
 files.push(...fs.readdirSync(stage+'/'+sp+'/android/app/src/androidTest/java/com/socialpilot/app/feature').filter(f=>f.includes('ProcessDeath')).map(f=>'android/app/src/androidTest/java/com/socialpilot/app/feature/'+f));
 for(const f of [...new Set(files)]){
   const target=path.join(dest,f),incoming=path.join(stage,sp,f);if(!fs.existsSync(incoming))throw Error('Deletion needs explicit handling '+f);
   const newer=fs.readFileSync(incoming);if(!fs.existsSync(target)){fs.mkdirSync(path.dirname(target),{recursive:true});fs.writeFileSync(target,newer);continue;}
   const current=fs.readFileSync(target);if(current.equals(newer))continue;
   let old;try{old=git(root,['show',base+':'+f]);}catch{throw Error('Different added file '+f);}
   const norm=b=>b.toString().replace(/\r\n/g,'\n');if(norm(current)===norm(old)){fs.writeFileSync(target,newer);continue;}if(norm(newer)===norm(old))continue;
   fs.writeFileSync(__dirname+'/base.txt',old);fs.writeFileSync(__dirname+'/current.txt',current);fs.writeFileSync(__dirname+'/incoming.txt',newer);
   let output;try{output=cp.execFileSync('git',['merge-file','-p','-L','composition','-L','base','-L',sp,__dirname+'/current.txt',__dirname+'/base.txt',__dirname+'/incoming.txt'],{maxBuffer:16e6});}catch(e){output=e.stdout;conflicts.push({sp,file:f});}
   fs.writeFileSync(target,output);merged.push({sp,file:f});
 }
}
fs.writeFileSync(__dirname+'/composition-inputs.json',JSON.stringify({baseline,merged,conflicts,productionChanges:false},null,2));console.log({dest,merged,conflicts});
