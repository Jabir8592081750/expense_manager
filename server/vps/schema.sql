-- Money Tracker account backend (VPS). Database: moneytrack (MariaDB/MySQL).
CREATE TABLE IF NOT EXISTS mt_accounts (
  id INT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(190) NOT NULL UNIQUE,
  pass_hash VARCHAR(255) NOT NULL,
  pass_salt VARCHAR(64) NOT NULL,
  created_at INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS mt_tokens (
  token_hash CHAR(64) PRIMARY KEY,
  account_id INT NOT NULL,
  created_at INT NOT NULL,
  last_seen INT NOT NULL,
  INDEX (account_id),
  FOREIGN KEY (account_id) REFERENCES mt_accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS mt_snapshots (
  account_id INT PRIMARY KEY,
  version INT NOT NULL DEFAULT 1,
  data MEDIUMTEXT NOT NULL,
  updated_at INT NOT NULL,
  FOREIGN KEY (account_id) REFERENCES mt_accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
