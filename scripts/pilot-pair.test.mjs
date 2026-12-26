import test from 'node:test'
import { generateKeyPairSync, verify } from 'node:crypto'
import assert from 'node:assert/strict'
import { pair, trial } from './pilot-pair.mjs'
test('one offer and answer per test pair with no cross-session access', () => {
  const { codes: [a,b], exchange, done } = pair()
  const offer = 'v=0\r\no=fixture1'
  const answer = 'v=0\r\no=fixture2'
  assert.deepEqual(exchange(pair().codes[0], '/read', ''), [403])
  assert.deepEqual(exchange(b, '/read', ''), [204])
  assert.deepEqual(exchange(a, '/publish', offer.repeat(5000)), [400])
  assert.deepEqual(exchange(a, '/publish', offer), [204])
  assert.deepEqual(exchange(a, '/publish', offer), [409])
  assert.deepEqual(exchange(a, '/read', ''), [204])
  assert.deepEqual(exchange(b, '/read', ''), [200, offer])
  assert.deepEqual(exchange(b, '/read', ''), [410])
  assert.deepEqual(exchange(a, '/publish', offer), [409])
  assert.deepEqual(exchange(b, '/publish', answer), [204])
  assert.deepEqual(exchange(a, '/read', ''), [200, answer])
  assert.ok(done())
})
test('expiry also blocks a pending delivery', () => {
  let time = 0
  const { codes: [a,b], exchange } = pair(() => time)
  assert.deepEqual(exchange(a, '/publish', 'v=0\r\n'), [204])
  time = 180_000
  assert.deepEqual(exchange(b, '/read', ''), [410])
})

test('no default grant and explicit role, language, route and mode required', () => {
  assert.equal(trial([]), null)
  const args = ['--trial', 'shadow', 'A', 'en', 'earpiece', import.meta.filename]
  for (const index of [0, 1, 2, 3, 4]) {
    const bad = [...args]
    bad[index] = '*'
    assert.throws(() => trial(bad), /Expected/)
  }
  assert.throws(() => trial(args.slice(0, 5)), /Expected/)
})

test('trial signature binds the actor and expires five minutes after issue', () => {
  const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 })
  const issue = trial(['--trial', 'disconnect', 'B', 'en', 'speaker', import.meta.filename], privateKey, 1200)
  const [a, b] = pair().codes.map(issue)
  assert.notEqual(a, b)
  const [body, signature] = b.split('.')
  assert.deepEqual(body.split('|').slice(0, 5), ['pilot-webrtc-49', 'disconnect', 'B', 'en', 'speaker'])
  assert.deepEqual(body.split('|').slice(6, 8), ['1200', '301200'])
  const valid = value => verify('sha256', Buffer.from(value), publicKey, Buffer.from(signature, 'base64'))
  assert.ok(valid(body))
  assert.ok(!valid(body.replace('|B|', '|A|')))
})
