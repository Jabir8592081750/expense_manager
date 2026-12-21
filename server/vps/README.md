# Money Tracker VPS backend (account login + restore)

Runs on the Hostinger VPS at `srv2263680.hstgr.cloud`, isolated from the existing site.

- **api.php** — single POST endpoint (actions: `ping`, `login`, `pull`, `push`, `logout`).
  Deployed to `/var/www/moneytrack/public/api.php`, served at
  `https://srv2263680.hstgr.cloud/api.php` (nginx + Let's Encrypt, dedicated PHP-FPM pool).
- **schema.sql** — the `moneytrack` database tables.
- DB credentials live only in `/etc/moneytrack/config.php` on the server (chmod 640,
  root:www-data) — never in this repo.
- Accounts are seeded server-side with bcrypt password hashes.

The Android app points at `AccountApi.BASE_URL`. On login it pulls the account snapshot
to restore history (if the device is empty), otherwise backs up local data. The app
backs up again whenever it goes to the background.
