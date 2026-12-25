-- Cloudflare D1 off-site backup and failover mirror schema for Telegyou (telegyou-backups)

CREATE TABLE IF NOT EXISTS backup_snapshots (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  exported_at TEXT NOT NULL,
  trigger_source TEXT NOT NULL,
  payload_sha256 TEXT NOT NULL,
  payload_bytes INTEGER NOT NULL,
  counts_json TEXT NOT NULL,
  payload_json TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_backup_snapshots_exported_at ON backup_snapshots (exported_at DESC);

CREATE TABLE IF NOT EXISTS mirror_state (
  key TEXT PRIMARY KEY,
  value_json TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS mirror_telegram_profiles (
  telegram_user_id INTEGER PRIMARY KEY,
  last_auth_user_id TEXT,
  username TEXT,
  active_badge_name TEXT,
  banner_path TEXT,
  updated_at TEXT
);

CREATE TABLE IF NOT EXISTS mirror_telegram_entitlements (
  telegram_user_id INTEGER NOT NULL,
  item_type TEXT NOT NULL,
  item_key TEXT NOT NULL,
  source TEXT,
  label TEXT,
  icon_url TEXT,
  metadata_json TEXT,
  granted_at TEXT,
  revoked_at TEXT,
  updated_at TEXT,
  PRIMARY KEY (telegram_user_id, item_type, item_key)
);
CREATE INDEX IF NOT EXISTS idx_mirror_entitlements_tg ON mirror_telegram_entitlements (telegram_user_id);

CREATE TABLE IF NOT EXISTS mirror_telegram_quests (
  telegram_user_id INTEGER NOT NULL,
  quest_id TEXT NOT NULL,
  progress INTEGER NOT NULL DEFAULT 0,
  completed_at TEXT,
  updated_at TEXT,
  PRIMARY KEY (telegram_user_id, quest_id)
);
