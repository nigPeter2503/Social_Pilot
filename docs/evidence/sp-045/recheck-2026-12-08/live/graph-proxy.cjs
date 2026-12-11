const net = require('node:net');
const fs = require('node:fs');
const path = require('node:path');
const root = __dirname;
const gatePath = path.join(root, 'wire-gate.json');
const auditPath = path.join(root, 'proxy-audit.jsonl');
const ledgerPath = path.join(root, 'proxy-ledger.json');
const MAX_GRAPH_CONNECTIONS = 6; // User-approved six GET ceiling; one connection per isolated invocation.
const saved = fs.existsSync(ledgerPath) ? JSON.parse(fs.readFileSync(ledgerPath, 'utf8')) : {connections: 0, used: [], channels: {}};
if (!Number.isInteger(saved.connections) || saved.connections < 0 || saved.connections > MAX_GRAPH_CONNECTIONS
    || !Array.isArray(saved.used) || saved.used.length !== saved.connections) throw Error('Invalid proxy budget ledger');
let connections = saved.connections, rejected = 0;
const used = new Set(saved.used);
const channelCounts = saved.channels;
if (!channelCounts || Object.values(channelCounts).some(n => !Number.isInteger(n) || n < 0 || n > 3)
    || Object.values(channelCounts).reduce((a, b) => a + b, 0) !== connections) throw Error('Invalid per-channel budget ledger');
function audit(event, nonce) {
  fs.appendFileSync(auditPath, JSON.stringify({at: new Date().toISOString(), event, nonce, connections, rejected}) + '\n');
}
function gate() {
  try {
    const value = JSON.parse(fs.readFileSync(gatePath, 'utf8'));
    const approved = JSON.parse(fs.readFileSync(path.join(root, 'approved-scope.json'), 'utf8'));
    if (!approved.some(scope => scope.channelId === value.channelId && scope.revision === value.revision
        && scope.apiVersion === value.apiVersion)) return null;
    return value.armed === true && value.limit === 1 && /^[A-Za-z0-9_-]{1,80}$/.test(value.nonce)
      && value.expiresAt > Date.now() && value.expiresAt <= Date.now() + 60000 ? value : null;
  } catch { return null; }
}
function sni(record) {
  if (record.length < 9 || record[0] !== 22 || record[5] !== 1) return null;
  let at = 9 + 2 + 32;
  if (at >= record.length) return null;
  at += 1 + record[at];
  if (at + 2 > record.length) return null;
  at += 2 + record.readUInt16BE(at);
  if (at >= record.length) return null;
  at += 1 + record[at];
  if (at + 2 > record.length) return null;
  const end = at + 2 + record.readUInt16BE(at); at += 2;
  if (end > record.length) return null;
  while (at + 4 <= end) {
    const kind = record.readUInt16BE(at), length = record.readUInt16BE(at + 2); at += 4;
    if (at + length > end) return null;
    if (kind === 0) {
      let item = at + 2;
      while (item + 3 <= at + length) {
        const type = record[item], size = record.readUInt16BE(item + 1); item += 3;
        if (item + size > at + length) return null;
        if (type === 0) return record.subarray(item, item + size).toString('ascii').toLowerCase();
        item += size;
      }
    }
    at += length;
  }
  return null;
}
if (require.main === module) {
  fs.writeFileSync(gatePath, JSON.stringify({armed: false}));
  const server = net.createServer(client => {
    client.setTimeout(30000, () => client.destroy());
    client.on('error', () => client.destroy());
    let header = Buffer.alloc(0), hello = Buffer.alloc(0);
    const deny = () => { rejected++; client.destroy(); };
    function handshake(chunk) {
      hello = Buffer.concat([hello, chunk]);
      if (hello.length > 131072) return deny();
      if (hello.length < 5) return;
      const size = hello.readUInt16BE(3) + 5;
      if (hello.length < size) return;
      const mode = gate();
      if (sni(hello.subarray(0, size)) !== 'graph.facebook.com' || !mode || used.has(mode.nonce)
          || connections >= MAX_GRAPH_CONNECTIONS || (channelCounts[mode.channelId] || 0) >= 3) return deny();
      client.pause(); client.off('data', handshake);
      used.add(mode.nonce); connections++; channelCounts[mode.channelId] = (channelCounts[mode.channelId] || 0) + 1;
      audit('GRAPH_TLS_RESERVED', mode.nonce);
      fs.writeFileSync(ledgerPath + '.next', JSON.stringify({connections, used: [...used], channels: channelCounts}));
      fs.renameSync(ledgerPath + '.next', ledgerPath);
      // TLS remains end-to-end. No HTTP headers, tokens, response bodies or payload bytes are logged/decrypted.
      const upstream = net.connect({host: 'graph.facebook.com', port: 443});
      upstream.setTimeout(30000, () => upstream.destroy());
      upstream.on('error', () => { audit('UPSTREAM_FAILED', mode.nonce); client.destroy(); });
      client.on('close', () => upstream.destroy()); upstream.on('close', () => client.destroy());
      upstream.on('connect', () => {
        upstream.write(hello); client.pipe(upstream); upstream.pipe(client); client.resume();
      });
    }
    function connect(chunk) {
      header = Buffer.concat([header, chunk]);
      if (header.length > 8192) return deny();
      const end = header.indexOf('\r\n\r\n'); if (end < 0) return;
      client.pause(); client.off('data', connect);
      const line = header.subarray(0, end).toString('ascii').split('\r\n')[0];
      if (!/^CONNECT [A-Za-z0-9.:[\]-]+:443 HTTP\/1\.[01]$/.test(line) || !gate()) {
        rejected++; client.end('HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n'); return;
      }
      client.write('HTTP/1.1 200 Connection Established\r\n\r\n'); client.on('data', handshake);
      const remainder = header.subarray(end + 4); header = null;
      if (remainder.length) handshake(remainder);
      client.resume();
    }
    client.on('data', connect);
  });
  server.listen(18899, '127.0.0.1', () => audit('LISTENING_CLOSED_BY_DEFAULT'));
  process.on('SIGINT', () => { audit('STOPPED'); server.close(); process.exit(0); });
}
module.exports = {sni};
