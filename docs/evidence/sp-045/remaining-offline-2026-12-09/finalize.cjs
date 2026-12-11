const fs = require('fs');
const cp = require('child_process');
const crypto = require('crypto');
const path = require('path');
const assert = require('assert/strict');

const root = path.resolve(__dirname, '../../../..');
const previous = '1a0001c944c684580587b0a49f3bd66babf09c16';
const source = '4cb0dbf1b0625983c8a58c6090a46cefc6597939';
const main = 'b5dc95fee71c52e07222c64a8a8c05cc401e19b1';
const read = file => fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '');
const json = file => JSON.parse(read(file));
const write = (file, value) => fs.writeFileSync(file, JSON.stringify(value, null, 2) + '\n');
const git = (...args) => cp.execFileSync('git', ['-C', root, ...args], {encoding: 'utf8'}).trim();
const sha = buffer => crypto.createHash('sha256').update(buffer).digest('hex');
const fileHash = file => sha(fs.readFileSync(file));

assert.equal(git('rev-parse', 'HEAD'), source);
for (const name of ['build-final.txt', 'api37-source-final.txt', 'api37-isolated-inventory-source-final.txt']) {
    assert.match(read(path.join(__dirname, name)), name.startsWith('build') ? /BUILD SUCCESSFUL/ : /OK \(\d+ tests?\)/);
}
assert.match(read(path.join(__dirname, 'api37-source-final.txt')), /OK \(72 tests\)/);
assert.match(read(path.join(__dirname, 'api37-isolated-inventory-source-final.txt')), /OK \(1 test\)/);
for (const name of ['api37-source-final.txt', 'api37-isolated-inventory-source-final.txt']) {
    assert.doesNotMatch(read(path.join(__dirname, name)), /FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed/);
}

const changed = git('diff', '--name-only', previous, source, '--', 'android').split('\n');
const files = changed.map(p => ({path: p, sha256: fileHash(path.join(root, p)), gitBlobSha1: git('rev-parse', source + ':' + p)}));
const overlay = sha(Buffer.from(files.map(f => f.path + '\0' + f.sha256 + '\n').join('')));
const artifactDir = 'D:/CNTT/mobile/tmp/sp045-remaining-offline';
const artifacts = ['app.apk', 'normal-test.apk', 'isolated-test.apk'].map(name => ({
    path: artifactDir + '/' + name, sha256: fileHash(artifactDir + '/' + name)
}));
const suites = fs.readdirSync(root + '/android/app/build/test-results/testDebugUnitTest').filter(p => /^TEST-.*\.xml$/.test(p));
const jvm = {tests: 0, failures: 0, errors: 0, skipped: 0, suites: suites.length};
for (const name of suites) {
    const line = read(root + '/android/app/build/test-results/testDebugUnitTest/' + name).match(/<testsuite\s[^>]*>/)[0];
    for (const key of ['tests', 'failures', 'errors', 'skipped']) jvm[key] += Number(line.match(new RegExp(' ' + key + '="(\\d+)"'))[1]);
}
assert.deepEqual(jvm, {tests: 773, failures: 0, errors: 0, skipped: 0, suites: 53});
const lintXml = read(root + '/android/app/build/reports/lint-results-debug.xml');
const lint = {errors: (lintXml.match(/severity="Error"/g) || []).length,
    warnings: (lintXml.match(/severity="Warning"/g) || []).length};
assert.deepEqual(lint, {errors: 0, warnings: 74});

const old = json(root + '/docs/sp-045-current-verification.json');
const results = {...old, sourceCommit: source, changeBase: previous, sourceOverlaySha256: overlay,
    sourceManifest: 'docs/evidence/sp-045/remaining-offline-2026-12-09/source-manifest.json',
    jvm, lint, devices: {
        api23: {status: 'NOT_RUN_ON_THIS_SOURCE', previousSource: '1a03b72b560ad54270ac86217bdc780d05e09b8a'},
        api36: {status: 'NOT_RUN_ON_THIS_SOURCE', previousSource: '1a03b72b560ad54270ac86217bdc780d05e09b8a'},
        api37: {status: 'PASS_OFFLINE_FAKE', productionFocusedCases: 72, isolatedInventoryCases: 1,
            provider: 'FAKE/MO_PHONG including API_THAT namespace', metaRequests: 0}
    },
    mediaVerification: 'UNVERIFIED_CALLER_INPUT; metric GET does not verify media classification',
    coverage: {
        postJournalRestore: 'PASS_API37_ORIGINAL_IDENTITY_AND_RESTART_FIXTURE',
        cancelBeforeAdmission: 'PASS_API37_ZERO_HTTP_AND_CALLBACK',
        cancelDuringGet: 'PASS_API37_NO_CALLBACK_NO_JOURNAL',
        concurrentVerification: 'PASS_API37_ONE_CAS_WINNER',
        disconnectReconnect: 'PASS_API37',
        storageFailure: 'PASS_API37_TRANSACTION_ROLLBACK',
        malformedJournal: 'PASS_API37_LOCAL_ERROR_ZERO_HTTP',
        production401: 'PASS_API37_DIAGNOSTIC_BEFORE_RECONNECT_LAST_GOOD_RETAINED',
        cancelAtExactCommitBoundary: 'PASS_API37_ROOM_TRANSACTION_BARRIER_ONE_COMMIT_ONE_CALLBACK',
        sameLabelFollowerHarnessConcurrentBeforeFirstCommit: 'PASS_API37_OLD_RACE_REPRODUCED_NEW_WRITER_ATOMIC_REPLAY',
        constrainedPostHarness: 'COMPILED_OFFLINE_BUDGET_ALLOWLIST_REDIRECT_RETRY_AND_JOB_IDENTITY_TESTED; LIVE_NOT_RUN',
        mediaDiscovery: 'NOT_RUN_NO_INDEPENDENT_PROVIDER_READBACK; caller input explicitly UNVERIFIED',
        postLive: 'NOT_RUN_BUDGET_ZERO',
        realProviderFaultInjection: 'NOT_RUN',
        fullUiInstrumentation: 'NOT_RUN',
        productionV8Consumer: 'NOT_RUN_WAIT_MAIN_V7_SHA',
        api23Api36CurrentSource: 'NOT_RUN_ONLY_API37_IMAGE_AVAILABLE'},
    priorVerification: 'docs/evidence/sp-045/post-verification-2026-12-09/results.json',
    sourceState: 'SOURCE_COMMITTED', metaRequestsThisContinuation: 0, remainingAuthorizedMetaRequests: 0};
results.postBinding = {...old.postBinding, mediaVerification: results.mediaVerification,
    live: 'NOT_RUN_BUDGET_ZERO', harness: 'IG_REACH_EXACT_HTTPS_GET_ALLOWLIST_POSITIVE_BUDGET_ONLY'};
delete results.equalValueDecisionRegression;
delete results.historicalIterations;
write(path.join(__dirname, 'results.json'), results);
write(root + '/docs/sp-045-current-verification.json', results);
write(path.join(__dirname, 'jvm-summary.json'), jvm);
write(path.join(__dirname, 'source-manifest.json'), {sourceCommit: source, changeBase: previous,
    sourceState: 'SOURCE_COMMITTED', mainAtGate: main, files, sourceOverlaySha256: overlay, artifacts,
    hashBasis: 'Working byte SHA256 and canonical committed git blob; sorted changed-path overlay.'});
const allFiles = git('ls-files', 'android').split('\n').map(p => ({path: p,
    gitBlob: git('rev-parse', source + ':' + p), sha256: fileHash(path.join(root, p))}));
write(root + '/docs/sp-045-file-manifest.json', {ticket: 'SP-045', date: '2026-12-09',
    state: 'SOURCE_COMMITTED', codeRevision: source, sourceCommit: source, base: main,
    changeBase: previous, sourceOverlaySha256: overlay,
    sourceManifest: results.sourceManifest, files: allFiles, artifacts,
    historicalManifest: 'evidence/sp-045/post-verification-2026-12-09/historical-sp-045-file-manifest.json'});
const live = json(root + '/docs/sp-045-live-manifest.json');
Object.assign(live, {assessmentDate: '2026-12-09', status: 'SP045_OFFLINE_CONTINUATION_PASS_LIVE_POST_NOT_RUN',
    codeRevision: source, sourceCommit: source, sourceOverlaySha256: overlay,
    sourceManifest: results.sourceManifest, evidence: 'sp-045-remaining-offline-2026-12-09.md',
    previousEvidence: 'docs/sp-045-post-verification-2026-12-09.md',
    validationBasis: 'API37 offline fake and isolated inventory only; six follower GET remain historical source076a16f.',
    blockerOwners: ['Nghị: independent media readback and POST live T1/T2 require a new explicit budget',
        'Reviewers: shared capability JSON format and source; main v7 SHA gates SP-046 production7->8'],
    postBinding: {...results.postBinding, durableVerificationProducer: 'IMPLEMENTED_OFFLINE_FAKE_PASS'},
    metaRequestsThisContinuation: 0});
write(root + '/docs/sp-045-live-manifest.json', live);
fs.writeFileSync(path.join(__dirname, 'source.patch'), cp.execFileSync('git',
    ['-C', root, 'diff', previous, source, '--', 'android']));
fs.copyFileSync(root + '/android/app/build/reports/lint-results-debug.xml', path.join(__dirname, 'lint.xml'));
console.log(JSON.stringify({source, changedFiles: changed.length, allFiles: allFiles.length,
    overlay, jvm, lint, artifacts}, null, 2));
