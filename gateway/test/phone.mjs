// No provider credentials or real calls. The private test CA is used only by the instrumentation client.
import { createServer } from 'node:https'
import { readFileSync, writeFileSync } from 'node:fs'
import { once } from 'node:events'
import { setTimeout as wait } from 'node:timers/promises'
import { harness, packet, parent } from './harness.mjs'

const dir = new URL('../../out/guard/', import.meta.url)
const h = await harness({ clock: () => performance.now() })
const fixture = readFileSync(new URL('../../app/src/lab/assets/exercise/demand.wav', import.meta.url))
const pcm = fixture.subarray(fixture.indexOf('data', 36) + 8)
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
  const input = Buffer.alloc(160, 255)
  const offset = (t-3600)*8
  if (offset >= 0 && offset < clip.length) clip.copy(input, 0, offset, offset+160)
  media.send(packet(seq++, 'inbound', t, input))
  media.send(packet(seq++, 'outbound', t, Buffer.alloc(160,255)))
  await wait(Math.max(0, start+t+20-performance.now()))
}
await wait(300)
const kept = h.bridge.current?.kept
h.close()
tunnel.close()
if (process.argv[2] === 'keep') {
  if (!kept || h.events.ends.length) throw Error('Expected a cancellation and no provider disconnect')
  console.log('Keep cancelled the timer, no provider disconnect')
} else {
  if (h.events.ends.length !== 1 || h.events.ends[0] !== parent) throw Error('Expected one simulated provider disconnect')
  console.log('Gateway confirmed one synthetic provider disconnect')
}
