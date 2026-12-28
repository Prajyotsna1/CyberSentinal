// No provider credentials or real calls. The private test CA is used only by the instrumentation client.
import { createServer } from 'node:https'
import { readFileSync, writeFileSync } from 'node:fs'
import { once } from 'node:events'
import { setTimeout as wait } from 'node:timers/promises'
import { harness, packet, parent } from './harness.mjs'

const dir = new URL('../../out/guard/', import.meta.url)
const withdrawal = process.argv[2] === 'withdraw'
const warn = process.argv[2] === 'warn'
const h = await harness({ clock: () => performance.now(), smsWithdrawal:withdrawal,
  mode: warn ? 'warn' : 'disconnect' })
const continuous = process.argv[2] === 'continuous'
function fixture(name, ms) {
  const wav = readFileSync(new URL('../../app/src/lab/assets/exercise/' + name + '.wav', import.meta.url))
  const pcm = wav.subarray(wav.indexOf('data', 36) + 8)
  return ms ? pcm.subarray(0, 32 * ms) : pcm
}
// Remove endpoint silence from the fixed synthetic clips. Keep short inter-clause pauses.
const pcm = continuous ? Buffer.concat([
  fixture('advice', 4300), fixture('near', 2000), fixture('far', 2000), fixture('advice', 4300),
  fixture('far', 2000), fixture('near', 2000), fixture('advice', 3400)
]) : fixture('demand')
function muLaw(sample) {
  const sign = sample < 0 ? 128 : 0
  const biased = Math.min(32635, Math.abs(sample)) + 132
  const exponent = Math.max(0, Math.floor(Math.log2(biased)) - 7)
  const fraction = (biased >> (exponent + 3)) & 15
  return 255 ^ (sign | (exponent << 4) | fraction)
}
const clip = Buffer.alloc(Math.floor(pcm.length / 4))
for (let i=0; i<clip.length; i++)
  clip[i] = muLaw(Math.round((pcm.readInt16LE(i*4) + pcm.readInt16LE(i*4+2))/2))
const tunnel = createServer({
  cert: readFileSync(new URL('fixture.crt', dir)), key: readFileSync(new URL('fixture.key', dir))
})
tunnel.on('upgrade', (req, socket, head) => h.server.emit('upgrade', req, socket, head))
tunnel.listen(18443, '127.0.0.1')
await once(tunnel, 'listening')
await h.incomingCall()
writeFileSync(new URL('test.pin', dir), h.bridge.current.pin, { mode: 0o600 })
const deadline = performance.now() + 65000
while (!h.events.starts.length && performance.now() < deadline) await wait(30)
if (!h.events.starts.length) throw Error('No media request')
const media = await h.media()
let seq = 2
const start = performance.now()
for (let t=0; t<32000 && media.readyState === 1; t+=20) {
  if (withdrawal && h.bridge.current.count != null && performance.now() - h.bridge.current.count > 1000) {
    const response = await h.post('/withdraw', {
      From:h.bridge.current.remote, To:h.cfg.gateway, MessageSid:'SM'+'7'.repeat(32), Body:'NO CHECKS'
    })
    if (response.status !== 200) throw Error('Synthetic withdrawal failed')
    break
  }
  const input = Buffer.alloc(160, 255)
  const offset = (t-3600)*8
  if (offset >= 0 && offset < clip.length) clip.copy(input, 0, offset, offset+160)
  media.send(packet(seq++, 'inbound', t, input))
  media.send(packet(seq++, 'outbound', t, Buffer.alloc(160,255)))
  await wait(Math.max(0, start+t+20-performance.now()))
}
await wait(300)
const kept = h.bridge.current?.kept
const counted = h.bridge.current?.count != null
const stopped = h.bridge.current?.stopped
const withdrawn = h.bridge.current?.consent === false && h.bridge.current?.stopped
h.close()
tunnel.close()
if (warn) {
  if (!kept || counted || !stopped || h.events.ends.length || h.events.stopped.length !== 1)
    throw Error('Expected a warning dismissal and a manual stop without provider disconnect')
  console.log('Warning dismissed and checks stopped without a disconnect')
} else if (withdrawal) {
  if (!withdrawn || h.events.ends.length || h.events.stopped.length !== 1)
    throw Error('Expected a withdrawal and no disconnect')
  console.log('Signed synthetic withdrawal stopped the stream during countdown, no provider disconnect')
} else if (continuous) {
  if (seq < 2402 || h.events.ends.length || h.events.stopped.length !== 1)
    throw Error('Expected uninterrupted audio, manual stop and no provider disconnect')
  console.log('Twenty seconds of uninterrupted speech, no provider disconnect')
} else if (process.argv[2] === 'keep') {
  if (!kept || h.events.ends.length) throw Error('Expected a cancellation and no provider disconnect')
  console.log('Keep cancelled the timer, no provider disconnect')
} else {
  if (h.events.ends.length !== 1 || h.events.ends[0] !== parent) throw Error('Expected one simulated provider disconnect')
  console.log('Gateway confirmed one synthetic provider disconnect')
}
