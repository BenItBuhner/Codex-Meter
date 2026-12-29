import { createInterface } from 'node:readline';
import assert from 'node:assert/strict';
import { setup, connectAgent, mcpCall } from '../../../protocol/server/test/helpers.ts';

const t = setup();
const user = 'user_android';
const phones = [await t.device(user, 'android'), await t.device(user, 'android')];
const agent = await connectAgent(t, user, { 'usage:refresh': false, 'resets:use': false });
assert.equal(agent.scope, 'usage:read');
for await (const line of createInterface({ input: process.stdin })) {
  const { phone, method, path, body } = JSON.parse(line);
  if (method === 'usage') {
    const result = await mcpCall(t, agent.token, 'get_usage');
    assert.equal(result.structuredContent.accounts.length, 1);
    console.log(JSON.stringify(result.structuredContent.accounts[0].limits[0]));
  } else if (method === 'clock') {
    t.advance(body.advance);
    console.log(JSON.stringify({ now: t.now() }));
  } else {
    const response = await t.call(method, path, phones[phone].token, body ?? undefined);
    assert.equal(response.status, 200);
    console.log(JSON.stringify(response.data));
  }
}
