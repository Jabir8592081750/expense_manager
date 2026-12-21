const http = require('http');
const { WebSocketServer } = require('ws');
const mysql = require('mysql2/promise');
const crypto = require('crypto');

const PORT = 8081;
const pool = mysql.createPool({
  host: process.env.DB_HOST || '127.0.0.1',
  user: process.env.DB_USER, password: process.env.DB_PASS,
  database: process.env.DB_NAME || 'moneytrack',
  waitForConnections: true, connectionLimit: 5,
});

async function accountForToken(token) {
  if (!/^[a-f0-9]{64}$/i.test(token)) return null;
  const hash = crypto.createHash('sha256').update(token.toLowerCase()).digest('hex');
  const [rows] = await pool.query('SELECT account_id FROM mt_tokens WHERE token_hash=?', [hash]);
  return rows.length ? rows[0].account_id : null;
}

const server = http.createServer((req, res) => { res.writeHead(200); res.end('signal ok'); });
const wss = new WebSocketServer({ server, path: '/signal', maxPayload: 256 * 1024 });
const rooms = new Map(); // accountId -> Set<ws>

function broadcast(set, except, obj) {
  const s = JSON.stringify(obj);
  for (const p of set) if (p !== except && p.readyState === 1) p.send(s);
}

wss.on('connection', async (ws, req) => {
  let acct, device;
  try {
    const url = new URL(req.url, 'http://x');
    const token = url.searchParams.get('token') || '';
    device = (url.searchParams.get('device') || 'device').slice(0, 40);
    acct = await accountForToken(token);
  } catch { acct = null; }
  if (!acct) { ws.close(4001, 'auth'); return; }
  let set = rooms.get(acct);
  if (!set) { set = new Set(); rooms.set(acct, set); }
  if (set.size >= 4) { ws.close(4002, 'full'); return; }
  ws.device = device; set.add(ws);
  ws.send(JSON.stringify({ type: 'joined', peers: [...set].filter(p => p !== ws).map(p => p.device) }));
  broadcast(set, ws, { type: 'peer-join', device });
  ws.on('message', (data) => {
    let msg; try { msg = JSON.parse(data.toString()); } catch { return; }
    if (!msg || typeof msg !== 'object') return;
    msg.from = device;
    broadcast(set, ws, msg);
  });
  ws.on('close', () => {
    set.delete(ws);
    if (set.size === 0) rooms.delete(acct); else broadcast(set, ws, { type: 'peer-leave', device });
  });
});
server.listen(PORT, '127.0.0.1', () => console.log('signal on ' + PORT));
