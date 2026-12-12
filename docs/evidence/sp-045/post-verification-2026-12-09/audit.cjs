const fs=require('fs'),cp=require('child_process'),crypto=require('crypto'),assert=require('assert/strict');
const root='D:/CNTT/mobile/Social_Pilot-SP045-production',ev=root+'/docs/evidence/sp-045/post-verification-2026-12-09';
const read=p=>JSON.parse(fs.readFileSync(p,'utf8').replace(/^\uFEFF/,''));
const hash=p=>crypto.createHash('sha256').update(fs.readFileSync(p)).digest('hex');
const m=read(ev+'/source-manifest.json');
for(const f of m.files){assert.equal(hash(root+'/'+f.path),f.sha256);assert.equal(cp.execFileSync('git',['-C',root,'rev-parse',m.sourceCommit+':'+f.path],{encoding:'utf8'}).trim(),f.gitBlobSha1);}
for(const a of m.artifacts)assert.equal(hash(a.path),a.sha256);
for(const p of ['docs/sp-045-current-verification.json','docs/sp-045-live-manifest.json','docs/sp-045-file-manifest.json'])assert.equal(read(root+'/'+p).sourceCommit,m.sourceCommit);
const files=fs.readdirSync(ev).filter(n=>/\.(json|txt)$/.test(n));let sensitive=0;
for(const f of files)if(/"(?:access_token|accessToken|refresh_token|refreshToken)"\s*:\s*"(?!FAKE|MO_PHONG)[^"]+"|Bearer\s+EAA[A-Za-z0-9]{30,}|EAA[A-Za-z0-9]{40,}/.test(fs.readFileSync(ev+'/'+f,'utf8')))sensitive++;
assert.equal(sensitive,0);
console.log('PASS 11 source blobs + 3 APK hashes + current manifest sources + sensitive-value scan0');
