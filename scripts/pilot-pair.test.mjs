import test from 'node:test'
import assert from 'node:assert/strict'
import { pair } from './pilot-pair.mjs'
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
