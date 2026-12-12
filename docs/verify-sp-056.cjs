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
const result={commitments:44,B:33,N:11,optional:2,counts,total:Object.values(counts).reduce((a,b)=>a+b,0),locked:false};assert(result.total===44,'status sum');console.log(JSON.stringify(result,null,2));
