// Offline replay of filtered SP-045 evidence. Never opens a device, database or network.
// Usage: node docs/verify-sp046-real-evidence.cjs <JDK21-home>
const fs = require('node:fs');
const path = require('node:path');
const cp = require('node:child_process');
const crypto = require('node:crypto');
const assert = require('node:assert/strict');
const root = path.resolve(__dirname, '..');
const source = path.resolve(root, '../Social_Pilot-SP045-production/docs/evidence/sp-045/seven-get-resume-2026-12-11');
const out = path.join(root, 'docs/evidence/sp-046/review-2026-12-11');
const work = path.resolve(root, '../tmp/sp046-review-20261211');
fs.mkdirSync(out, { recursive: true });
fs.mkdirSync(work, { recursive: true });
const hash = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
const files = ['results.json', 'follower-reconciliation.json', 'source-apk-integrity.json',
    'F2.json', 'F3.json', 'I2.json', 'I3.json',
    'restart-F2.json', 'restart-F3.json', 'restart-I2.json', 'restart-I3.json'];
const rows = JSON.parse(fs.readFileSync(path.join(source, 'follower-reconciliation.json')));
const mapping = rows.map((row, i) => {
    const phases = i === 0 ? ['F2', 'F3'] : ['I2', 'I3'];
    for (const [j, phase] of phases.entries()) {
        const capture = JSON.parse(fs.readFileSync(path.join(source, phase + '.json')));
        const restart = JSON.parse(fs.readFileSync(path.join(source, 'restart-' + phase + '.json')));
        const t = row[j === 0 ? 'T1' : 'T2'];
        assert.equal(capture.channelId, row.channelId);
        assert.equal(capture.revision, 1);
        assert.equal(capture.attempts[0].scope.externalAccountId, row.providerAccountId);
        assert.equal(capture.attempts[0].status, t.status);
        assert.equal(capture.attempts[0].attemptId, t.attemptId);
        assert.equal(capture.snapshotId, t.snapshotId);
        assert.equal(capture.collectionId, t.collectionId);
        assert.equal(capture.collectionStartedAt, t.startedAt);
        const sample = capture.samples[0];
        assert.deepEqual(sample.definition, row.definition);
        for (const k of ['value', 'observedAt', 'collectedAt']) assert.equal(sample[k], t[k]);
        assert.equal(sample.source, 'API_THAT');
        assert.equal(sample.observedAtBasis, 'COLLECTION');
        assert.equal(sample.providerApiVersion, 'v27.0');
        for (const k of ['channelId', 'revision', 'collectionId', 'collectionStartedAt', 'snapshotId', 'samples', 'attempts'])
            assert.deepEqual(restart[k], capture[k]);
        assert.equal(restart.sentRequests, 0);
        assert.notEqual(restart.pid, capture.pid);
    }
    assert.notEqual(row.T1.collectionId, row.T2.collectionId);
    assert.equal(row.T2.observedAt - row.T1.observedAt, row.spacingMs);
    assert.ok(row.spacingMs > 96000);
    return { ...row, connectionRevision: 1, apiVersion: 'v27.0', phases,
        expectedDelta: 0, expectedGrowthPercent: 0,
        window: { start: row.T1.observedAt, end: row.T2.observedAt, zone: 'Asia/Ho_Chi_Minh' } };
});
const q = JSON.stringify;
const cases = mapping.map(r => `check(${q(r.platform)}, ${q(r.channelId)}, ${q(r.definition.definitionId)},
    ${q(r.T1.snapshotId)}, ${q(r.T1.collectionId)}, ${r.T1.observedAt}L, ${r.T1.collectedAt}L, ${r.T1.value}L,
    ${q(r.T2.snapshotId)}, ${q(r.T2.collectionId)}, ${r.T2.observedAt}L, ${r.T2.collectedAt}L, ${r.T2.value}L);`).join('\n');
const java = `import java.util.*;
import com.socialpilot.app.domain.analytics.AnalyticsCalculator;
import com.socialpilot.app.domain.analytics.AnalyticsSource.*;
import com.socialpilot.app.domain.contract.analytics.AnalyticsTypes.*;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.Platform;
public class Sp046EvidenceReplay {
 static void require(boolean ok) { if (!ok) throw new AssertionError(); }
 static void check(String platform,String channel,String definition,String s1,String c1,long t1,long a1,long v1,String s2,String c2,long t2,long a2,long v2) {
  var d = new Definition(definition,Key.FOLLOWER,Kind.GAUGE,Subject.CHANNEL,"COUNT",List.of());
  var scope = new ChannelScope(Platform.valueOf(platform),channel,1);
  var x = new Sample(d,Subject.CHANNEL,v1,null,new MetricSource(s1,c1,scope,channel,definition,EvidenceSource.API_THAT,"SP-045:app-follower-v1",t1,ObservedAtBasis.COLLECTION,a1,null,null,"v27.0"),null);
  var y = new Sample(d,Subject.CHANNEL,v2,null,new MetricSource(s2,c2,scope,channel,definition,EvidenceSource.API_THAT,"SP-045:app-follower-v1",t2,ObservedAtBasis.COLLECTION,a2,null,null,"v27.0"),null);
  var delta = AnalyticsCalculator.delta(x,y,false); var growth = AnalyticsCalculator.delta(x,y,true);
  require(delta.reason()==null && delta.value().longValue()==0);
  require(growth.reason()==null && growth.value().doubleValue()==0.0);
  require(delta.provenance().equals(List.of(x.provenance(),y.provenance())));
  var week = AnalyticsCalculator.week(t1,"Asia/Ho_Chi_Minh");
  require(week[0]==1796576400000L && week[1]==1797181200000L);
  System.out.println(platform+" calculator delta=0 growth=0.0% provenance=EXACT zone=PASS");
 }
 public static void main(String[] args) { ${cases} }
}`;
fs.writeFileSync(path.join(work, 'Sp046EvidenceReplay.java'), java);
const jdk = process.argv[2];
assert.ok(jdk, 'Provide existing JDK21 home');
function run(exe, args) {
    const r = cp.spawnSync(path.join(jdk, 'bin', exe), args, { cwd: root, encoding: 'utf8' });
    if (r.status !== 0) throw new Error(r.stderr || r.error || 'Java failed');
    return r.stdout;
}
run('javac.exe', ['-encoding', 'UTF-8', '-d', work, '-sourcepath', path.join(root, 'android/app/src/main/java'), path.join(work, 'Sp046EvidenceReplay.java')]);
const log = run('java.exe', ['-cp', work, 'Sp046EvidenceReplay']);
fs.writeFileSync(path.join(out, 'calculator.txt'), log);
fs.writeFileSync(path.join(out, 'real-input-mapping.json'), JSON.stringify({
    sourceHead: '0fc2c9bbcd4cd5a6dead6f7e006ab70db7bb921e',
    captureSource: '140a2ad134243b7db0d3c9641ff71fbaf7debec2',
    mode: 'OFFLINE_REAL_EVIDENCE_CALCULATOR_REPLAY', newMetaRequests: 0,
    productionProjectionConsumer: 'NOT_RUN_WAIT_MAIN_V7_SHA',
    sourceFiles: files.map(f => ({ path: f, sha256: hash(path.join(source, f)) })),
    inputs: mapping, calculator: 'PASS_TWO_ACCOUNTS_DELTA_GROWTH_PROVENANCE_WEEK',
    limits: 'No Room mapper/repository/production v8 execution. Captured success only; no live null/error or multi-day history. Account verified at input mapping; DTO uses Channel/revision.'
}, null, 2) + '\n');
process.stdout.write(log);
