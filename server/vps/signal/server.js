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

// Verify the account belongs to the pair identified by room, and return its role.
async function roleInRoom(accountId, room) {
  if (!/^[a-f0-9]{32}$/i.test(room)) return null;
  const [rows] = await pool.query(
    'SELECT host_account_id, viewer_account_id FROM mt_pairs WHERE room_id=?', [room]);
  if (!rows.length) return null;
  const r = rows[0];
  if (r.host_account_id == accountId) return 'host';
  if (r.viewer_account_id == accountId) return 'viewer';
  return null;
}

const server = http.createServer((req, res) => { res.writeHead(200); res.end('signal ok'); });
const wss = new WebSocketServer({ server, path: '/signal', maxPayload: 256 * 1024 });
const rooms = new Map(); // room key -> Set<ws>

function broadcast(set, except, obj) {
  const s = JSON.stringify(obj);
  for (const p of set) if (p !== except && p.readyState === 1) p.send(s);
}

wss.on('connection', async (ws, req) => {
  let key, device, role;
  try {
    const url = new URL(req.url, 'http://x');
    const token = url.searchParams.get('token') || '';
    device = (url.searchParams.get('device') || 'device').slice(0, 40);
    const room = url.searchParams.get('room') || '';
    const acct = await accountForToken(token);
    if (!acct) { ws.close(4001, 'auth'); return; }
    if (room) {
      role = await roleInRoom(acct, room);
      if (!role) { ws.close(4003, 'not a member of this room'); return; }
      key = 'room:' + room;
    } else {
      key = 'acct:' + acct; role = 'self';
    }
  } catch { ws.close(4001, 'auth'); return; }
  let set = rooms.get(key);
  if (!set) { set = new Set(); rooms.set(key, set); }
  if (set.size >= 4) { ws.close(4002, 'full'); return; }
  ws.device = device; ws.role = role; set.add(ws);
  ws.send(JSON.stringify({ type: 'joined', role, peers: [...set].filter(p => p !== ws).map(p => ({ device: p.device, role: p.role })) }));
  broadcast(set, ws, { type: 'peer-join', device, role });
  ws.on('message', (data) => {
    let msg; try { msg = JSON.parse(data.toString()); } catch { return; }
    if (!msg || typeof msg !== 'object') return;
    msg.from = device; msg.fromRole = role;
    broadcast(set, ws, msg);
  });
  ws.on('close', () => {
    set.delete(ws);
    if (set.size === 0) rooms.delete(key); else broadcast(set, ws, { type: 'peer-leave', device, role });
  });
});
server.listen(PORT, '127.0.0.1', () => console.log('signal on ' + PORT));
