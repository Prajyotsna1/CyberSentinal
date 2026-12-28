import test from 'node:test'
import assert from 'node:assert/strict'
import { randomBytes } from 'node:crypto'
import { setTimeout as sleep } from 'node:timers/promises'
import { harness, other, packet } from './harness.mjs'

// This entry point never constructs a carrier client. All traffic stays on loopback.
test('Local gateway · synthetic voice only · warning mode · no external calls', async t => {
  const h = await harness({ token: randomBytes(32).toString('hex'), auth: randomBytes(32).toString('hex'),
    mode: 'warn', outbound: [], smsWithdrawal: false })
  t.after(() => h.close())
  assert.equal(h.server.address().address, '127.0.0.1')
  const result = await fetch(h.base + '/callback', { method: 'POST', body: other,
    headers: { authorization: h.authorization } })
  assert.equal(result.status, 409)
  await h.incomingCall()
  assert.equal(h.events.starts.length, 0)
  const device = await h.device()
  t.after(() => device.terminate())
  const messages = []
  device.on('message', (data, binary) => messages.push(binary ? data : data.toString()))
  async function waitFor(condition) {
    for (let i = 0; i < 200; i++) {
      if (condition()) return
      await sleep(10)
    }
    assert.fail('Local gateway did not respond')
  }
  device.send(h.bridge.current.pin)
  await waitFor(() => h.events.starts.length === 1)
  const media = await h.media()
  t.after(() => media.terminate())
  const frames = [Buffer.alloc(160, 255), Buffer.alloc(160, 127)]
  media.send(packet(2, 'inbound', 0, frames[0]))
  media.send(packet(3, 'outbound', 0, frames[1]))
  await waitFor(() => messages.length === 4)
  assert.equal(messages[0], 'paired')
  assert.equal(JSON.parse(messages[1]).mode, 'warn')
  for (const [i, frame] of frames.entries()) {
    assert.equal(messages[i + 2][0], 1 - i)
    assert.deepEqual(messages[i + 2].subarray(5), frame)
  }
  device.send('stop')
  await waitFor(() => h.events.stopped.length === 1)
  assert.deepEqual(h.events.callbacks, [])
  assert.deepEqual(h.events.ends, [])
})
