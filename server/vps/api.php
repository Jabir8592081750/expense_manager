<?php
// Money Tracker account API: login, per-account snapshot, device pairing, WebRTC ICE.
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function out($d, $c = 200) { http_response_code($c); echo json_encode($d, JSON_UNESCAPED_UNICODE); exit; }
function fail($m, $c = 400) { out(['ok' => false, 'error' => $m], $c); }

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') fail('POST only', 405);
$raw = file_get_contents('php://input', false, null, 0, 3 * 1024 * 1024 + 1);
if ($raw === false || strlen($raw) > 3 * 1024 * 1024) fail('Request too large', 413);
$in = json_decode($raw, true);
if (!is_array($in)) fail('Bad JSON');

$cfg = require '/etc/moneytrack/config.php';
try {
    $db = new PDO(
        "mysql:host={$cfg['db_host']};dbname={$cfg['db_name']};charset=utf8mb4",
        $cfg['db_user'], $cfg['db_pass'],
        [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC, PDO::ATTR_EMULATE_PREPARES => false]
    );
} catch (Throwable $e) { fail('Database connection failed', 500); }

function q($db, $sql, $p = []) { $s = $db->prepare($sql); $s->execute($p); return $s; }
function bearer() {
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
    return preg_match('/^Bearer\s+([a-f0-9]{64})$/i', $h, $m) ? strtolower($m[1]) : '';
}
function auth($db) {
    $t = bearer();
    if ($t === '') fail('Not signed in', 401);
    $row = q($db, 'SELECT a.* FROM mt_tokens t JOIN mt_accounts a ON a.id = t.account_id WHERE t.token_hash = ?', [hash('sha256', $t)])->fetch();
    if (!$row) fail('Session expired. Please sign in again.', 401);
    q($db, 'UPDATE mt_tokens SET last_seen = ? WHERE token_hash = ?', [time(), hash('sha256', $t)]);
    return $row;
}

switch ((string)($in['action'] ?? '')) {
    case 'ping':
        out(['ok' => true, 'app' => 'money-tracker', 'v' => 1]);

    case 'login': {
        $email = strtolower(trim((string)($in['email'] ?? '')));
        $pass = (string)($in['password'] ?? '');
        if ($email === '' || $pass === '') fail('Email and password required');
        $a = q($db, 'SELECT * FROM mt_accounts WHERE email = ?', [$email])->fetch();
        if (!$a || !password_verify($pass, $a['pass_hash'])) { usleep(300000); fail('Wrong email or password', 401); }
        $token = bin2hex(random_bytes(32));
        q($db, 'INSERT INTO mt_tokens (token_hash, account_id, created_at, last_seen) VALUES (?,?,?,?)', [hash('sha256', $token), $a['id'], time(), time()]);
        $snap = q($db, 'SELECT version FROM mt_snapshots WHERE account_id = ?', [$a['id']])->fetch();
        out(['ok' => true, 'token' => $token, 'email' => $email, 'hasSnapshot' => (bool)$snap, 'version' => $snap ? (int)$snap['version'] : 0]);
    }

    case 'pull': {
        $a = auth($db);
        $row = q($db, 'SELECT version, data FROM mt_snapshots WHERE account_id = ?', [$a['id']])->fetch();
        if (!$row) out(['ok' => true, 'version' => 0, 'snapshot' => null]);
        out(['ok' => true, 'version' => (int)$row['version'], 'snapshot' => json_decode($row['data'], true)]);
    }

    case 'push': {
        $a = auth($db);
        $snap = $in['snapshot'] ?? null;
        if (!is_array($snap)) fail('snapshot required');
        $json = json_encode($snap, JSON_UNESCAPED_UNICODE);
        if ($json === false || strlen($json) > 3 * 1024 * 1024) fail('Snapshot too large', 413);
        q($db, 'INSERT INTO mt_snapshots (account_id, version, data, updated_at) VALUES (?, 1, ?, ?)
                ON DUPLICATE KEY UPDATE version = version + 1, data = VALUES(data), updated_at = VALUES(updated_at)', [$a['id'], $json, time()]);
        $v = q($db, 'SELECT version FROM mt_snapshots WHERE account_id = ?', [$a['id']])->fetch();
        out(['ok' => true, 'version' => (int)$v['version']]);
    }

    // --- Device pairing for screen viewing (item 8) ---
    // pair_start runs on the device to be VIEWED (the host): it shows a one-time code.
    case 'pair_start': {
        $a = auth($db);
        $label = substr(trim((string)($in['label'] ?? 'This phone')), 0, 64);
        q($db, 'DELETE FROM mt_pair_codes WHERE host_account_id = ? OR expires_at < ?', [$a['id'], time()]);
        $code = str_pad((string)random_int(0, 999999), 6, '0', STR_PAD_LEFT);
        $exp = time() + 600; // 10 minutes
        q($db, 'INSERT INTO mt_pair_codes (code, host_account_id, host_label, expires_at) VALUES (?,?,?,?)', [$code, $a['id'], $label, $exp]);
        out(['ok' => true, 'code' => $code, 'expiresInSec' => 600]);
    }

    // pair_claim runs on the VIEWING device: it redeems the code and creates the link.
    case 'pair_claim': {
        $a = auth($db);
        $code = preg_replace('/\D/', '', (string)($in['code'] ?? ''));
        $label = substr(trim((string)($in['label'] ?? 'My phone')), 0, 64);
        if (strlen($code) !== 6) fail('Enter the 6-digit code');
        $pc = q($db, 'SELECT * FROM mt_pair_codes WHERE code = ? AND expires_at >= ?', [$code, time()])->fetch();
        if (!$pc) fail('That code is wrong or has expired', 404);
        if ((int)$pc['host_account_id'] === (int)$a['id']) fail('You cannot pair a phone with itself');
        $room = bin2hex(random_bytes(16));
        q($db, 'INSERT INTO mt_pairs (room_id, host_account_id, viewer_account_id, host_label, viewer_label, created_at)
                VALUES (?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE room_id = VALUES(room_id), host_label = VALUES(host_label), viewer_label = VALUES(viewer_label), created_at = VALUES(created_at)',
                [$room, $pc['host_account_id'], $a['id'], $pc['host_label'], $label, time()]);
        q($db, 'DELETE FROM mt_pair_codes WHERE code = ?', [$code]);
        $row = q($db, 'SELECT room_id, host_label FROM mt_pairs WHERE host_account_id = ? AND viewer_account_id = ?', [$pc['host_account_id'], $a['id']])->fetch();
        out(['ok' => true, 'roomId' => $row['room_id'], 'peerLabel' => $row['host_label'], 'role' => 'viewer']);
    }

    // List this account's pairs. role=host => this phone can BE viewed; role=viewer => it can view peer.
    case 'pairs': {
        $a = auth($db);
        $rows = q($db, 'SELECT room_id, host_account_id, viewer_account_id, host_label, viewer_label FROM mt_pairs WHERE host_account_id = ? OR viewer_account_id = ?', [$a['id'], $a['id']])->fetchAll();
        $out = [];
        foreach ($rows as $r) {
            $isHost = (int)$r['host_account_id'] === (int)$a['id'];
            $out[] = ['roomId' => $r['room_id'], 'role' => $isHost ? 'host' : 'viewer', 'peerLabel' => $isHost ? $r['viewer_label'] : $r['host_label']];
        }
        out(['ok' => true, 'pairs' => $out]);
    }

    case 'unpair': {
        $a = auth($db);
        $room = (string)($in['roomId'] ?? '');
        q($db, 'DELETE FROM mt_pairs WHERE room_id = ? AND (host_account_id = ? OR viewer_account_id = ?)', [$room, $a['id'], $a['id']]);
        out(['ok' => true]);
    }

    case 'ice': {
        // Short-lived coturn credentials (REST API: username = expiry, credential = HMAC-SHA1).
        auth($db);
        $secret = (string)($cfg['turn_secret'] ?? '');
        $host = (string)($cfg['turn_host'] ?? 'srv2263680.hstgr.cloud');
        if ($secret === '') fail('TURN not configured', 500);
        $user = (string)(time() + 12 * 3600);
        $cred = base64_encode(hash_hmac('sha1', $user, $secret, true));
        out(['ok' => true, 'iceServers' => [
            ['urls' => "stun:$host:3478"],
            ['urls' => ["turn:$host:3478?transport=udp", "turn:$host:3478?transport=tcp", "turns:$host:5349?transport=tcp"],
             'username' => $user, 'credential' => $cred],
        ]]);
    }

    case 'logout': {
        auth($db);
        q($db, 'DELETE FROM mt_tokens WHERE token_hash = ?', [hash('sha256', bearer())]);
        out(['ok' => true]);
    }

    default:
        fail('Unknown action');
}
