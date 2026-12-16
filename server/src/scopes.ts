export const SCOPES = {
  'usage:read': { label: 'See usage', default: true, locked: true },
  'usage:refresh': { label: 'Refresh usage', default: true, locked: false },
  'resets:use': { label: 'Use reset credits', default: false, locked: false },
} as const;
export type Scope = keyof typeof SCOPES;
export const ALL_SCOPES = Object.keys(SCOPES) as Scope[];
export const RESETS_OFF_MESSAGE =
  'Using reset credits is turned off for this connection. The account owner can turn it on in Codex Meter, Settings, Connected agents.';
export const REFRESH_OFF_MESSAGE =
  'Refreshing usage is turned off for this connection. The account owner can turn it on in Codex Meter, Settings, Connected agents.';
export function cleanScopes(list: string[]): Scope[] {
  const set = new Set(list.filter((s): s is Scope => s in SCOPES));
  set.add('usage:read');
  return ALL_SCOPES.filter((s) => set.has(s));
}
