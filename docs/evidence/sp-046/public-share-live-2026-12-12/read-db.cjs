const fs=require('fs'),path=require('path'),cp=require('child_process');
const {DatabaseSync}=require('node:sqlite');
module.exports=function(which){
 const archive=path.join(__dirname,'private',`db-${which}.tar`),dir=path.join(__dirname,'private',which);fs.mkdirSync(dir,{recursive:true});
 const members=cp.execFileSync('tar',['-tf',archive],{encoding:'utf8'}).split(/\r?\n/);
 for(const f of ['socialpilot.db','socialpilot.db-wal','socialpilot.db-shm'])if(members.includes('databases/'+f))fs.writeFileSync(path.join(dir,f),cp.execFileSync('tar',['-xOf',archive,'databases/'+f],{maxBuffer:10000000}));
 return new DatabaseSync(path.join(dir,'socialpilot.db'),{readOnly:true});
};
if(require.main===module){const db=module.exports('after');const row=db.prepare('SELECT * FROM channels WHERE channelId=?').get('177aaa57-8803-4f30-ae25-68f82da5a07b');const caps=JSON.parse(row.capabilitiesJson);console.log(JSON.stringify({channelColumns:Object.keys(row),journal:caps.postMetricEvidence}));db.close();}
