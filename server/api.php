<?php
// Money Tracker family sync API. Single endpoint: POST JSON {"action": "..."}.
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function out(array $data, int $code = 200): void {
    http_response_code($code);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function fail(string $msg, int $code = 400): void { out(['ok' => false, 'error' => $msg], $code); }

if ($_SERVER['REQUEST_METHOD'] !== 'POST') fail('POST only', 405);
if (empty($_SERVER['HTTPS']) && ($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') !== 'https') fail('HTTPS required', 403);

$raw = file_get_contents('php://input', false, null, 0, 3 * 1024 * 1024 + 1);
if ($raw === false || strlen($raw) > 3 * 1024 * 1024) fail('Request too large', 413);
$in = json_decode($raw, true);
if (!is_array($in)) fail('Bad JSON');

$cfg = require __DIR__ . '/config.php';
try {
    $db = new PDO(
        "mysql:host={$cfg['db_host']};dbname={$cfg['db_name']};charset=utf8mb4",
        $cfg['db_user'], $cfg['db_pass'],
        [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC, PDO::ATTR_EMULATE_PREPARES => false]
    );
} catch (Throwable $e) {
    fail('Database connection failed. Check config.php.', 500);
}

function q(PDO $db, string $sql, array $p = []): PDOStatement { $s = $db->prepare($sql); $s->execute($p); return $s; }
function clean_name($v, int $max): string {
    $v = trim((string)$v);
    $v = preg_replace('/[\x00-\x1F\x7F]/u', '', $v) ?? '';
    return mb_substr($v, 0, $max);
}
function new_code(): string {
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // no 0/O/1/I
    $c = '';
    for ($i = 0; $i < 8; $i++) $c .= $alphabet[random_int(0, strlen($alphabet) - 1)];
    return $c;
}
function issue_member(PDO $db, int $householdId, string $name): array {
    $token = bin2hex(random_bytes(32));
    $now = time();
    q($db, 'INSERT INTO mt_members (household_id, name, token_hash, sharing, created_at, last_seen) VALUES (?,?,?,0,?,?)',
        [$householdId, $name, hash('sha256', $token), $now, $now]);
    return ['token' => $token, 'memberId' => (int)$db->lastInsertId()];
}
function auth(PDO $db): array {
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
    if (!preg_match('/^Bearer\s+([a-f0-9]{64})$/i', $h, $m)) fail('Not signed in', 401);
    $me = q($db, 'SELECT * FROM mt_members WHERE token_hash = ?', [hash('sha256', strtolower($m[1]))])->fetch();
    if (!$me) fail('Not a member (removed or left)', 401);
    q($db, 'UPDATE mt_members SET last_seen = ? WHERE id = ?', [time(), $me['id']]);
    return $me;
}
function household_info(PDO $db, array $me): array {
    $h = q($db, 'SELECT * FROM mt_households WHERE id = ?', [$me['household_id']])->fetch();
    $members = q($db, 'SELECT m.id, m.name, m.sharing, m.last_seen, COALESCE(s.version, 0) AS version
                       FROM mt_members m LEFT JOIN mt_snapshots s ON s.member_id = m.id
                       WHERE m.household_id = ? ORDER BY m.id', [$me['household_id']])->fetchAll();
    return [
        'householdId' => (int)$h['id'],
        'householdName' => $h['name'],
        'inviteCode' => $h['invite_code'],
        'me' => (int)$me['id'],
        'members' => array_map(fn($m) => [
            'id' => (int)$m['id'], 'name' => $m['name'], 'sharing' => (bool)$m['sharing'],
            'lastSeen' => (int)$m['last_seen'], 'version' => (int)$m['version'],
        ], $members),
    ];
}

$action = (string)($in['action'] ?? '');
$ip = $_SERVER['REMOTE_ADDR'] ?? '';

switch ($action) {
    case 'ping':
        out(['ok' => true, 'app' => 'money-tracker-sync', 'v' => 1]);

    case 'create': {
        $name = clean_name($in['name'] ?? '', 40);
        $hname = clean_name($in['householdName'] ?? 'Family', 60);
        if ($name === '') fail('Name required');
        $db->beginTransaction();
        do { $code = new_code(); } while (q($db, 'SELECT 1 FROM mt_households WHERE invite_code = ?', [$code])->fetch());
        q($db, 'INSERT INTO mt_households (name, invite_code, created_at) VALUES (?,?,?)', [$hname ?: 'Family', $code, time()]);
        $mem = issue_member($db, (int)$db->lastInsertId(), $name);
        $db->commit();
        $me = q($db, 'SELECT * FROM mt_members WHERE id = ?', [$mem['memberId']])->fetch();
        out(['ok' => true, 'token' => $mem['token']] + household_info($db, $me));
    }

    case 'join': {
        q($db, 'DELETE FROM mt_join_attempts WHERE at < ?', [time() - 3600]);
        $tries = (int)q($db, 'SELECT COUNT(*) c FROM mt_join_attempts WHERE ip = ? AND at > ?', [$ip, time() - 900])->fetch()['c'];
        if ($tries >= 10) fail('Too many attempts. Try again in 15 minutes.', 429);
        $name = clean_name($in['name'] ?? '', 40);
        $code = strtoupper(preg_replace('/[^A-Za-z0-9]/', '', (string)($in['inviteCode'] ?? '')));
        if ($name === '') fail('Name required');
        $h = q($db, 'SELECT id FROM mt_households WHERE invite_code = ?', [$code])->fetch();
        if (!$h) {
            q($db, 'INSERT INTO mt_join_attempts (ip, at) VALUES (?,?)', [$ip, time()]);
            fail('Invite code not found', 404);
        }
        $count = (int)q($db, 'SELECT COUNT(*) c FROM mt_members WHERE household_id = ?', [$h['id']])->fetch()['c'];
        if ($count >= 8) fail('This household is full (8 people)', 409);
        $mem = issue_member($db, (int)$h['id'], $name);
        $me = q($db, 'SELECT * FROM mt_members WHERE id = ?', [$mem['memberId']])->fetch();
        out(['ok' => true, 'token' => $mem['token']] + household_info($db, $me));
    }

    case 'status': {
        $me = auth($db);
        out(['ok' => true] + household_info($db, $me));
    }

    case 'push': {
        // The member's full shared snapshot. sharing=false deletes it from the server.
        $me = auth($db);
        $sharing = (bool)($in['sharing'] ?? false);
        if (!$sharing) {
            q($db, 'DELETE FROM mt_snapshots WHERE member_id = ?', [$me['id']]);
            q($db, 'UPDATE mt_members SET sharing = 0 WHERE id = ?', [$me['id']]);
            out(['ok' => true, 'sharing' => false]);
        }
        $snap = $in['snapshot'] ?? null;
        if (!is_array($snap)) fail('snapshot required');
        $json = json_encode($snap, JSON_UNESCAPED_UNICODE);
        if ($json === false || strlen($json) > 3 * 1024 * 1024) fail('Snapshot too large', 413);
        q($db, 'UPDATE mt_members SET sharing = 1 WHERE id = ?', [$me['id']]);
        q($db, 'INSERT INTO mt_snapshots (member_id, version, data, updated_at) VALUES (?, 1, ?, ?)
                ON DUPLICATE KEY UPDATE version = version + 1, data = VALUES(data), updated_at = VALUES(updated_at)',
            [$me['id'], $json, time()]);
        out(['ok' => true, 'sharing' => true]);
    }

    case 'pull': {
        // known: {memberId: version}. Returns household info plus snapshots that changed.
        $me = auth($db);
        $known = is_array($in['known'] ?? null) ? $in['known'] : [];
        $info = household_info($db, $me);
        $snapshots = [];
        foreach ($info['members'] as $m) {
            if ($m['id'] === (int)$me['id'] || !$m['sharing'] || $m['version'] === 0) continue;
            if ((int)($known[(string)$m['id']] ?? -1) === $m['version']) continue;
            $row = q($db, 'SELECT version, data FROM mt_snapshots WHERE member_id = ?', [$m['id']])->fetch();
            if ($row) $snapshots[] = ['memberId' => $m['id'], 'version' => (int)$row['version'], 'data' => json_decode($row['data'], true)];
        }
        out(['ok' => true, 'snapshots' => $snapshots] + $info);
    }

    case 'newcode': {
        $me = auth($db);
        do { $code = new_code(); } while (q($db, 'SELECT 1 FROM mt_households WHERE invite_code = ?', [$code])->fetch());
        q($db, 'UPDATE mt_households SET invite_code = ? WHERE id = ?', [$code, $me['household_id']]);
        out(['ok' => true] + household_info($db, $me));
    }

    case 'leave': {
        $me = auth($db);
        q($db, 'DELETE FROM mt_members WHERE id = ?', [$me['id']]);
        $left = (int)q($db, 'SELECT COUNT(*) c FROM mt_members WHERE household_id = ?', [$me['household_id']])->fetch()['c'];
        if ($left === 0) q($db, 'DELETE FROM mt_households WHERE id = ?', [$me['household_id']]);
        out(['ok' => true]);
    }

    default:
        fail('Unknown action');
}
