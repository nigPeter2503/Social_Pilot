// Historical validator: the assertions below describe the pinned 18 December snapshot only.
const historicalSource = 'd3d6493bb6181bc8ff29c854b053c80f8186cf23';
if (!process.argv.includes('--check-historical-checkout')) {
 console.log(JSON.stringify({status:'HISTORICAL_NOT_RUN',source:historicalSource,
  instruction:'Use the original validator in a separate checkout of source; this is not a current-evidence PASS.'}));
 return;
}
require('node:assert/strict').equal(require('node:child_process').execFileSync('git',
 ['rev-parse','HEAD'],{cwd:__dirname,encoding:'utf8'}).trim(),historicalSource,
 'Historical assertions require the exact original checkout; do not compare against the current matrix');
const fs=require('fs'),path=require('path'),crypto=require('crypto'),assert=require('assert/strict');const root=path.resolve(__dirname,'..'),read=f=>fs.readFileSync(root+'/'+f),h=b=>crypto.createHash('sha256').update(b).digest('hex'),r=JSON.parse(read('docs/evidence/sp-056/lifecycle-2026-12-18/execution.json'));assert.equal(r.actual,'PASS');assert.equal(r.jvm.failures+r.jvm.errors+r.jvm.skipped+r.lint.errors,0);for(const x of r.historical)assert.equal(h(read(x.file)),x.sha256);for(const x of r.index){assert.equal(h(read(x.capturedFile)),x.sha256);const c=JSON.parse(read(x.capturedFile));assert.equal(c.actual,'PASS');for(const d of c.devices)assert.ok(d.installed.every(a=>a.verified));}for(const d of r.devices){assert.equal(h(read(d.log)),d.logSha256);assert.equal(d.passes[0].passed,32);assert.equal(d.passes[0].skipped,12);assert.equal(d.passes[1].passed,2);assert.ok(d.installed.every(a=>a.verified));}const m=JSON.parse(read(r.sourceManifestFile));assert.equal(h(JSON.stringify(m.manifest)),r.sourceManifestSha256);assert.equal(r.acceptance,false);assert.equal(r.rc,null);assert.equal(r.locked,false);assert.equal(r.canonical,65);assert.equal(r.rows,46);assert.equal(r.accepted,0);console.log('PASS E082–E088 lifecycle evidence; no acceptance promotion');
