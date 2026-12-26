import json
import sqlite3
import tempfile

from pathlib import Path
if not __debug__:
    raise RuntimeError('Assertions must be enabled')
o = Path(__file__).resolve().parent
root = o.parents[1]
schema = json.loads((root / 'android/app/schemas/com.socialpilot.app.data.local.AppDatabase/8.json').read_text('utf8'))['database']
ddl = []
for entity in schema['entities']:
    for item in [entity] + entity.get('indices', []):
        ddl.append(item['createSql'].replace('${TABLE_NAME}', entity['tableName']))
with tempfile.TemporaryDirectory() as tmp:
    path = Path(tmp) / 'test.db'
    db = sqlite3.connect(path)
    q = db.execute
    q('PRAGMA foreign_keys=ON')
    db.executescript(';\n'.join(ddl) + ';')
    db.executescript((o / 'candidate.sql').read_text('utf8'))
    for name, in q("select name from sqlite_master where type='table' and name not like 'sqlite_%'").fetchall():
        q('EXPLAIN DELETE FROM ' + name).fetchall()
    assert not q('PRAGMA foreign_key_check').fetchall()
    print('schema', len(ddl), 'reply schema loaded')
    with db:
        q("insert into reply_drafts values('d','c',1,'{}',1,1,'text')")
        q("insert into reply_approvals values('d',1,1,'text','hash','{}')")
        q("insert into quota_buckets values('qa','FACEBOOK','PAGE','a','2026-12-21','Asia/Ho_Chi_Minh',0,0)")


    def reserve(limit):
        with db:
            q("insert into reply_attempts values('i','key','target','d',1,1,1,'hash','RESERVED')")
            q("insert into reply_attempt_payload values('i','d',1)")
            q("insert into reply_claims values('key','target','i',1,'RESERVED')")
            if q('update quota_buckets set reserved=reserved+1 where used+reserved<?', (limit,)).rowcount != 1:
                raise ValueError
            q("insert into quota_reservations select 'i',namespace,platform,accountType,accountId,localDate,zoneId,'RESERVED' from quota_buckets")
    try:
        reserve(0)
    except ValueError:
        pass
    assert not q('select * from reply_attempts').fetchall()
    reserve(1)
    try:
        with db:
            q("insert into reply_attempts values('j','other','target','new',1,1,1,'hash','RESERVED')")
            q("insert into reply_claims values('other','target','j',1,'RESERVED')")
    except sqlite3.IntegrityError:
        pass
    assert q('select count(*) from reply_attempts').fetchone() == (1,)
    with db:
        q("update reply_claims set state='DISPATCHING',casVersion=2")
        q("update reply_attempts set state='DISPATCHING'")


    def settle(draft):
        with db:
            if not q("update reply_claims set state='SUCCESS',casVersion=3 where currentAttemptId='i' and casVersion=2 and state='DISPATCHING'").rowcount:
                return False
            q("update reply_attempts set state='SUCCESS' where attemptId='i'")
            q("insert into reply_receipts values('i',?,'reply','NOT_CHECKED')", (draft,))
            assert q("update quota_reservations set state='USED' where attemptId='i' and state='RESERVED'").rowcount == 1
            q('update quota_buckets set reserved=reserved-1,used=used+1')
            return True
    try:
        settle('missing')
    except sqlite3.IntegrityError:
        pass
    assert q('select state from reply_attempts').fetchone() == ('DISPATCHING',)
    assert settle('d') and (not settle('d'))
    assert q('select used,reserved from quota_buckets').fetchone() == (1, 0)
    db.close()
    db = sqlite3.connect(path)
    q = db.execute
    q('pragma foreign_keys=on')
    assert q('select replyId from reply_receipts').fetchone() == ('reply',)
    with db:
        # Same statement as ReplyBinding.remember. A reconnect and second disconnect 20 days later
        # must keep the first disconnect time, so retention never exceeds 30 days (issue #26).
        for disconnected in (100, 100 + 20 * 86400000):
            q("insert or ignore into retired_reply_markers select actionKey,state,? from reply_claims "
              "where actionKey='key' and state in ('REVOKED','UNKNOWN','SUCCESS')", (disconnected,))
        assert q('select disconnectedAtMs from retired_reply_markers').fetchall() == [(100,)]
        q("delete from reply_drafts where draftId='d'")
        for table in ['reply_receipts', 'reply_attempt_payload', 'reply_approvals']:
            assert not q('select * from ' + table).fetchall()
        assert q('select count(*) from reply_claims').fetchone() == (1,)
        q("delete from quota_reservations where state='USED'")
        q('delete from reply_claims')
        q('delete from reply_attempts')
        for now, count in [(2592000099, 0), (2592000100, 1)]:
            assert q('delete from retired_reply_markers where disconnectedAtMs<=?', (now - 2592000000,)).rowcount == count
    assert not q('pragma foreign_key_check').fetchall()
    db.close()
    print('PASS rollback, duplicate, stale CAS, receipt, settlement, restart, cleanup, first-disconnect TTL')
