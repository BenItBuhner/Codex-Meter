import type { Store, Device, Account, Holding, Snapshot, Command, Grant } from './store.ts';

// The subset of D1 also exercised against SQLite in CI.
type Value = string | number | null;
interface Statement {
  bind(...values: Value[]): Statement;
  all<T>(): Promise<{ results: T[] }>;
  run(): Promise<{ meta: { changes: number } }>;
}
export interface Database {
  prepare(sql: string): Statement;
  batch(statements: Statement[]): Promise<{ meta: { changes: number } }[]>;
}

export class D1Store implements Store {
  private db: Database;
  constructor(db: Database) { this.db = db; }

  private async rows<T>(sql: string, ...values: Value[]): Promise<T[]> {
    const { results } = await this.db.prepare(sql).bind(...values).all<{ data: string }>();
    return results.map(row => JSON.parse(row.data));
  }
  private async one<T>(sql: string, ...values: Value[]): Promise<T | null> {
    return (await this.rows<T>(sql, ...values))[0] ?? null;
  }
  private async change(sql: string, ...values: Value[]) {
    return (await this.db.prepare(sql).bind(...values).run()).meta.changes > 0;
  }

  async putDevice(d: Device) {
    await this.change('INSERT INTO devices VALUES(?,?,?,?)', d.id, d.userId, d.tokenHash, JSON.stringify(d));
  }
  touchDevice(d: Device) {
    return this.change("UPDATE devices SET data=json_set(data,'$.lastSeen',?) WHERE id=? AND owner=?", d.lastSeen, d.id, d.userId);
  }
  deviceByTokenHash(hash: string) { return this.one<Device>('SELECT data FROM devices WHERE digest=?', hash); }
  devices(owner: string) { return this.rows<Device>('SELECT data FROM devices WHERE owner=?', owner); }
  deleteDevice(owner: string, id: string) {
    return this.change('DELETE FROM devices WHERE owner=? AND id=?', owner, id);
  }

  accountByRef(owner: string, ref: string) {
    return this.one<Account>('SELECT data FROM accounts WHERE owner=? AND ref=?', owner, ref);
  }
  accounts(owner: string) { return this.rows<Account>('SELECT data FROM accounts WHERE owner=?', owner); }
  async putAccount(a: Account) {
    // Concurrent first reports must converge on the same account id. Never overwrite a live lease.
    const result = await this.one<Account>(`INSERT INTO accounts VALUES(?,?,?,?)
      ON CONFLICT(owner,ref) DO UPDATE SET data=CASE WHEN ?='' THEN accounts.data
      ELSE json_set(accounts.data,'$.labelSealed',?) END RETURNING data`,
      a.id, a.userId, a.ref, JSON.stringify(a), a.labelSealed, a.labelSealed);
    if (!result) throw new Error('Account write failed');
    return result;
  }
  casFetcher(id: string, expected: string | null, next: string | null, now: number) {
    return this.change(`UPDATE accounts SET data=json_set(data,'$.fetcherDeviceId',?,'$.fetcherSince',?,'$.lastUpload',?)
      WHERE id=? AND json_extract(data,'$.fetcherDeviceId') IS ?`, next, now, now, id, expected);
  }
  async putHolding(h: Holding) {
    await this.change('INSERT OR REPLACE INTO holdings VALUES(?,?,?)', h.accountId, h.deviceId, JSON.stringify(h));
  }
  holdings(id: string) { return this.rows<Holding>('SELECT data FROM holdings WHERE account=?', id); }
  async deleteHoldingsFor(id: string) { await this.change('DELETE FROM holdings WHERE device=?', id); }

  async putSnapshot(s: Snapshot) {
    const result = await this.db.batch([
      this.db.prepare(`INSERT OR REPLACE INTO snapshots SELECT id,? FROM accounts
        WHERE id=? AND json_extract(data,'$.fetcherDeviceId')=?
        AND EXISTS(SELECT 1 FROM holdings WHERE account=? AND device=? AND json_extract(data,'$.healthy')=1)`)
        .bind(JSON.stringify(s), s.accountId, s.deviceId, s.accountId, s.deviceId),
      this.db.prepare(`UPDATE accounts SET data=json_set(data,'$.lastUpload',?)
        WHERE id=? AND changes()=1`).bind(s.takenAt, s.accountId),
    ]);
    return result[0].meta.changes === 1;
  }
  latest(id: string) { return this.one<Snapshot>('SELECT data FROM snapshots WHERE account=?', id); }
  putHistory(id: string, bucket: number, body: string) {
    return this.change('INSERT OR IGNORE INTO history VALUES(?,?,?)', id, bucket, body);
  }
  async history(id: string, from: number, to: number) {
    return (await this.db.prepare('SELECT bucket, sealed AS bodySealed FROM history WHERE account=? AND bucket BETWEEN ? AND ? ORDER BY bucket')
      .bind(id, from, to).all<{ bucket: number; bodySealed: string }>()).results;
  }

  async putCommand(c: Command) {
    await this.change(`INSERT INTO commands VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET data=excluded.data
      WHERE json_extract(commands.data,'$.state') IN ('pending','delivered')`,
      c.id, c.targetDeviceId, c.expires, JSON.stringify(c));
  }
  command(id: string) { return this.one<Command>('SELECT data FROM commands WHERE id=?', id); }
  commandsFor(id: string) {
    return this.rows<Command>("SELECT data FROM commands WHERE target=? AND json_extract(data,'$.state') IN ('pending','delivered')", id);
  }

  async putGrant(g: Grant) {
    await this.change('INSERT INTO grants VALUES(?,?,?,?)', g.id, g.userId, g.tokenHash, JSON.stringify(g));
  }
  // Activity and permission edits must never recreate revoked grants or overwrite each other.
  touchGrant(g: Grant) {
    return this.change("UPDATE grants SET data=json_set(data,'$.lastUsed',?) WHERE id=? AND owner=?", g.lastUsed, g.id, g.userId);
  }
  setGrantScopes(g: Grant) {
    return this.change("UPDATE grants SET data=json_set(data,'$.scopes',json(?)) WHERE id=? AND owner=?", JSON.stringify(g.scopes), g.id, g.userId);
  }
  grantByTokenHash(hash: string) { return this.one<Grant>('SELECT data FROM grants WHERE digest=?', hash); }
  grants(owner: string) { return this.rows<Grant>('SELECT data FROM grants WHERE owner=?', owner); }
  deleteGrant(owner: string, id: string) { return this.change('DELETE FROM grants WHERE owner=? AND id=?', owner, id); }

  async putKv(k: string, value: string, expires: number) {
    await this.change('INSERT OR REPLACE INTO ephemeral VALUES(?,?,?)', k, value, expires);
  }
  async getKv(k: string, now: number) {
    return (await this.db.prepare('SELECT value FROM ephemeral WHERE key=? AND expires>?').bind(k, now).all<{ value: string }>()).results[0]?.value ?? null;
  }
  async takeKv(k: string, now: number) {
    return (await this.db.prepare('DELETE FROM ephemeral WHERE key=? AND expires>? RETURNING value').bind(k, now).all<{ value: string }>()).results[0]?.value ?? null;
  }
  async prune(now: number) {
    const day = 86400000;
    await this.db.batch([
      this.db.prepare('DELETE FROM ephemeral WHERE expires<=?').bind(now),
      this.db.prepare('DELETE FROM commands WHERE expires<?').bind(now - day),
      this.db.prepare('DELETE FROM history WHERE bucket<?').bind(now - 90 * day),
      this.db.prepare("DELETE FROM grants WHERE json_extract(data,'$.created')<=?").bind(now - 90 * day),
    ]);
  }
}
