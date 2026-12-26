const fs=require('fs'),cp=require('child_process'),crypto=require('crypto');
const repo='D:/CNTT/mobile/tmp/tv4-m2-evidence-20261222', review='D:/CNTT/mobile/tmp/tv4-review156-current';
const snap='17a349ea533aa301da245deed172ea9f0c6cd5c4';
function blob(sha,file){return cp.execFileSync('git',['-C',repo,'show',`${sha}:${file}`],{maxBuffer:20e6});}
function json(sha,file){return JSON.parse(blob(sha,file).toString().replace(/^\uFEFF/,''));}
function hash(b){return crypto.createHash('sha256').update(b).digest('hex');}
let results=[];const idx=json(snap,'docs/evidence/sp-056/evidence-index.json');
for(const e of idx.evidence){let r={id:e.id,source:e.sourceSha,file:e.file};try{r.match=hash(blob(e.sourceSha,e.file))===e.contentSha256;if(e.capturedFile)r.copyMatch=hash(blob(snap,e.capturedFile))===e.contentSha256;}catch(err){r.error=err.message.slice(0,140);}results.push(r);}
let matrices=[];for(const sha of ['d6273a8b0b656620b0171c63044a059cd663515c',snap,'HEAD']){const m=json(sha,'docs/evidence/sp-056/matrix.json');let groups={};for(const key of ['required','optional']){const rows=m.rows.filter(r=>Boolean(r.optional)===(key==='optional'));let counts={};for(const r of rows)counts[r.status]=(counts[r.status]||0)+1;groups[key]={rows:rows.length,unique:new Set(rows.map(r=>r.id)).size,counts};}matrices.push({sha,version:m.version,rc:m.rc,locked:m.locked,groups});}
const receipt=json(snap,'docs/evidence/sp-056/reply-receipt-2026-12-20/receipt.json');const logs=receipt.artifacts.map(a=>({path:a.path,match:hash(blob(snap,'docs/evidence/sp-056/reply-receipt-2026-12-20/'+a.path))===a.sha256}));
let links=0,broken=[];for(const f of ['docs/sp-057-project-report.md','docs/evidence/sp-057-working-update-2026-12-15.md','docs/evidence/sp-030-034-offline-2026-12-15.md']){const s=fs.readFileSync(review+'/'+f,'utf8');for(const m of s.matchAll(/\]\(([^)]+)\)/g)){if(/^(https?:|#)/.test(m[1]))continue;links++;if(!fs.existsSync(require('path').resolve(review,require('path').dirname(f),m[1].split('#')[0])))broken.push({file:f,link:m[1]});}}
const result={reviewHead:cp.execFileSync('git',['-C',review,'rev-parse','HEAD'],{encoding:'utf8'}).trim(),results,matrices,logs,links,broken,execution:'Offline document/blob checks only; no Android/backend/provider tests rerun'};
fs.writeFileSync('D:/CNTT/mobile/tmp/review156-check-result.json',JSON.stringify(result,null,2));
console.log(JSON.stringify({sources:results.length,matched:results.filter(r=>r.match).length,copies:results.filter(r=>r.copyMatch).length,errors:results.filter(r=>r.error||!r.match),matrices,logs,links,broken},null,2));
