# Money Tracker family sync server (Hostinger)

Files: `api.php`, `config.php`, `.htaccess`, `schema.sql`.

1. hPanel > Databases > MySQL Databases: create a database and a user. Note the database name, user and password.
2. hPanel > Databases > phpMyAdmin > open the new database > SQL tab: paste `schema.sql` and click Go.
3. hPanel > Files > File Manager > `public_html`: create a folder `moneytracker` and upload `api.php`, `config.php` and `.htaccess` into it.
4. Edit `config.php` in File Manager: fill in the database name, user and password from step 1. Save.
5. Make sure SSL is active for the domain (hPanel > Security > SSL).
6. In the app: Settings > Family sharing > Server address = `yourdomain.com/moneytracker` > Test server.
