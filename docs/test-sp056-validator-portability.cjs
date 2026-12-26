const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const cp = require('node:child_process');
const root = path.resolve(__dirname, '..');
const relative = 'docs/evidence/sp-056/inbox-send-2026-12-20';
const source = path.join(root, relative);
const pinned = require(path.join(source, 'git-hashes.json'));
const gitDir = cp.execFileSync('git', ['rev-parse', '--absolute-git-dir'], {cwd:root, encoding:'utf8'}).trim();
const scratch = fs.mkdtempSync(path.join(os.tmpdir(), 'sp056-portability-'));
const run = file => cp.spawnSync(process.execPath, [file], {cwd:root, encoding:'utf8'});
for (const ending of ['LF', 'CRLF']) {
    const checkout = path.join(scratch, ending);
    const folder = path.join(checkout, relative);
    fs.mkdirSync(folder, {recursive:true});
    fs.writeFileSync(path.join(checkout, '.git'), 'gitdir: '+gitDir+'\n');
    for (const name of ['verify.cjs','receipt.json','git-hashes.json']) {
        fs.copyFileSync(path.join(source,name), path.join(folder,name));
    }
    fs.copyFileSync(path.join(root,'docs/evidence/sp-056/matrix.json'), path.join(folder,'../matrix.json'));
    for (const artifact of pinned.artifacts) {
        const bytes = cp.execFileSync('git',['show',pinned.source+':'+relative+'/'+artifact.path],{cwd:root});
        const text = new TextDecoder('utf-8',{fatal:true}).decode(bytes);
        fs.writeFileSync(path.join(folder,artifact.path),ending==='LF'?text:text.replace(/\n/g,'\r\n'));
    }
    let result = run(path.join(folder,'verify.cjs'));
    assert.equal(result.status,0,result.stderr);
    fs.appendFileSync(path.join(folder,pinned.artifacts[0].path),'real content edit\n');
    result = run(path.join(folder,'verify.cjs'));
    assert.notEqual(result.status,0,'Real content edit must fail on '+ending);
    assert.match(result.stderr,/Content changed beyond LF\/CRLF/);
}
const registry = path.join(root,'docs/evidence/sp-056/validator-duplicate-probe.json');
assert.ok(!fs.existsSync(registry));
try {
    fs.writeFileSync(registry,JSON.stringify({evidence:[{id:'E091'}]}));
    const result = run(path.join(root,'docs/evidence/sp-056/owner-qa-2026-12-19/verify.cjs'));
    assert.notEqual(result.status,0);
    assert.match(result.stderr,/duplicate evidence ID E091/);
} finally { fs.unlinkSync(registry); }
assert.equal(run(path.join(root,'docs/evidence/sp-056/owner-qa-2026-12-19/verify.cjs')).status,0);
for (const name of ['ci-runtime','current-composition','main-sync','lifecycle','continue','process-death','handoff']) {
    const result = run(path.join(root,`docs/verify-sp056-${name}-20261218.cjs`));
    assert.equal(result.status,0,result.stderr);
    assert.equal(JSON.parse(result.stdout).status,'HISTORICAL_NOT_RUN');
}
console.log('PASS: LF and CRLF; real edits rejected on both; true duplicate rejected; references accepted; seven historical scripts explicitly not run. Fixtures: '+scratch);
