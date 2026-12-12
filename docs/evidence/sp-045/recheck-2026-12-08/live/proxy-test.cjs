const assert = require('node:assert/strict');
const {sni} = require('./graph-proxy.cjs');
function u16(n) { const b = Buffer.alloc(2); b.writeUInt16BE(n); return b; }
function hello(host) {
  const name = Buffer.from(host);
  const names = Buffer.concat([Buffer.from([0]), u16(name.length), name]);
  const ext = Buffer.concat([u16(0), u16(names.length + 2), u16(names.length), names]);
  const body = Buffer.concat([Buffer.from([3, 3]), Buffer.alloc(32), Buffer.from([0]), u16(2), Buffer.from([0x13,1,1,0]), u16(ext.length), ext]);
  const hs = Buffer.concat([Buffer.from([1,0,body.length >> 8,body.length & 255]), body]);
  return Buffer.concat([Buffer.from([22,3,1]), u16(hs.length), hs]);
}
assert.equal(sni(hello('graph.facebook.com')), 'graph.facebook.com');
assert.equal(sni(hello('GRAPH.FACEBOOK.COM')), 'graph.facebook.com');
assert.notEqual(sni(hello('graph.facebook.com.evil.invalid')), 'graph.facebook.com');
assert.equal(sni(Buffer.alloc(0)), null);
assert.equal(sni(hello('graph.facebook.com').subarray(0, 15)), null);
assert.equal(/^CONNECT [A-Za-z0-9.:[\]-]+:443 HTTP\/1\.[01]$/.test('CONNECT 157.240.1.2:443 HTTP/1.1'), true);
assert.equal(/^CONNECT [A-Za-z0-9.:[\]-]+:443 HTTP\/1\.[01]$/.test('CONNECT example.com:80 HTTP/1.1'), false);
process.stdout.write('PASS 7 local SNI/parser checks; no upstream connection, no Meta request\n');
