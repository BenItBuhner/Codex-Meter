-- Snapshots contain sealed bodies and readable meter summaries for MCP. Device and agent tokens are hashed.
CREATE TABLE devices (id TEXT PRIMARY KEY, owner TEXT NOT NULL, digest TEXT NOT NULL UNIQUE, data TEXT NOT NULL);
CREATE INDEX devices_owner ON devices(owner);
CREATE TABLE accounts (id TEXT PRIMARY KEY, owner TEXT NOT NULL, ref TEXT NOT NULL, data TEXT NOT NULL, UNIQUE(owner, ref));
CREATE TABLE holdings (
  account TEXT REFERENCES accounts(id) ON DELETE CASCADE,
  device TEXT REFERENCES devices(id) ON DELETE CASCADE,
  data TEXT NOT NULL, PRIMARY KEY(account, device)
);
CREATE INDEX holdings_device ON holdings(device);
CREATE TABLE snapshots (account TEXT PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE, data TEXT NOT NULL);
CREATE TABLE history (
  account TEXT REFERENCES accounts(id) ON DELETE CASCADE,
  bucket INTEGER NOT NULL, sealed TEXT NOT NULL, PRIMARY KEY(account, bucket)
);
CREATE INDEX history_age ON history(bucket);
CREATE TABLE commands (id TEXT PRIMARY KEY, target TEXT, expires INTEGER NOT NULL, data TEXT NOT NULL);
CREATE INDEX command_target ON commands(target, expires);
CREATE INDEX command_age ON commands(expires);
CREATE TABLE grants (id TEXT PRIMARY KEY, owner TEXT NOT NULL, digest TEXT NOT NULL UNIQUE, data TEXT NOT NULL);
CREATE INDEX grants_owner ON grants(owner);
CREATE TABLE ephemeral (key TEXT PRIMARY KEY, value TEXT NOT NULL, expires INTEGER NOT NULL);
CREATE INDEX ephemeral_age ON ephemeral(expires);
