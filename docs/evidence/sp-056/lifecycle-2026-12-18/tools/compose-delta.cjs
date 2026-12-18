const{fs,path,cp,roots,stage,hash,walk,read}=require('./util.cjs');
const dest=path.resolve(__dirname,'../ready-next-20261218/composition');const changed=[];
for(const sp of ['sp050','sp043','sp048','sp046','sp044'])for(const f of walk(stage+'/'+sp+'/android').map(f=>'android/'+f)){
 if(f==='android/local.properties')continue;
 const old=fs.existsSync(roots[sp]+'/'+f)?fs.readFileSync(roots[sp]+'/'+f,'utf8').replace(/\r\n/g,'\n'):null;
 const current=fs.readFileSync(stage+'/'+sp+'/'+f,'utf8').replace(/\r\n/g,'\n');if(old===current)continue;
 const previous=changed.find(x=>x.file===f);if(previous&&previous.sha256Utf8Lf!==hash(current))throw Error('Shared source conflict '+f);
 fs.mkdirSync(path.dirname(dest+'/'+f),{recursive:true});fs.copyFileSync(stage+'/'+sp+'/'+f,dest+'/'+f);changed.push({sp,file:f,sha256Utf8Lf:hash(current)});
}
const inputs={priorRecipe:JSON.parse(fs.readFileSync(path.resolve(__dirname,'../ready-next-20261218/current-composition-inputs.json'))),sourceBases:JSON.parse(fs.readFileSync(__dirname+'/baseline.json')).filter(x=>x.sp!=='sp056'),delta:changed};
fs.writeFileSync(__dirname+'/composition-inputs.json',JSON.stringify(inputs,null,2));console.log(changed);
