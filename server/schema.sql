-- Money Tracker family sync. Run once in Hostinger hPanel > Databases > phpMyAdmin > SQL.
CREATE TABLE IF NOT EXISTS mt_households (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(60) NOT NULL,
  invite_code CHAR(8) NOT NULL UNIQUE,
  created_at INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mt_members (
  id INT AUTO_INCREMENT PRIMARY KEY,
  household_id INT NOT NULL,
  name VARCHAR(40) NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  sharing TINYINT NOT NULL DEFAULT 0,
  created_at INT NOT NULL,
  last_seen INT NOT NULL,
  INDEX (household_id),
  FOREIGN KEY (household_id) REFERENCES mt_households(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mt_snapshots (
  member_id INT PRIMARY KEY,
  version INT NOT NULL DEFAULT 1,
  data MEDIUMTEXT NOT NULL,
  updated_at INT NOT NULL,
  FOREIGN KEY (member_id) REFERENCES mt_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS mt_join_attempts (
  ip VARCHAR(45) NOT NULL,
  at INT NOT NULL,
  INDEX (ip, at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
