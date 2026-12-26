import { once } from 'node:events'
import twilio from 'twilio'
import WebSocket from 'ws'
import { gateway } from '../server.mjs'
import { configuration } from '../provider.mjs'

export const parent = 'CA'+'1'.repeat(32)
export const child = 'CA'+'2'.repeat(32)
export const stream = 'MZ'+'3'.repeat(32)
export const other = '+12025550113'
export const config = configuration({
  PUBLIC_ORIGIN: 'https://localhost',
  TWILIO_ACCOUNT_SID: 'AC'+'1'.repeat(32), TWILIO_AUTH_TOKEN: 'test'.repeat(8),
  GATEWAY_NUMBER: '+12025550111', SUBSCRIBER_NUMBER: '+12025550112',
  DEVICE_TOKEN: 'a'.repeat(64), OUTBOUND_ALLOWLIST: other, AUTO_MODE: 'disconnect'
})

export function packet(seq, track, timestamp, payload) {
  return JSON.stringify({ event: 'media', streamSid: stream, sequenceNumber: String(seq),
    media: { track, timestamp: String(timestamp), payload: payload.toString('base64') } })
}

export async function harness(options = {}) {
  const cfg = { ...config, ...options }
  let time = 1000
  const events = { ends: [], stopped: [], starts: [], callbacks: [], active: true, confirm: true }
  const api = {
    async callback(url, status) { events.callbacks.push([url, status]); return parent },
    async start(sid, url) { events.starts.push([sid, url]); return stream },
    async inProgress(p,c) { return events.active && p === parent && c === child },
    async stop(sid, streamId) { events.stopped.push([sid, streamId]) },
    async end(sid) { events.ends.push(sid); return events.confirm }
  }
  const { server, bridge } = gateway(cfg, api)
  bridge.now = options.clock ?? (() => time)
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const base = 'http://127.0.0.1:' + server.address().port
  const signed = (path, data) => twilio.getExpectedTwilioSignature(cfg.auth, cfg.origin + path, data)
  const authorization = 'Bearer ' + cfg.token
  async function post(path, values, valid = true) {
    const params = { AccountSid: cfg.account, CallSid: parent, ...values }
    return fetch(base + path, { method: 'POST', body: new URLSearchParams(params),
      headers: { 'X-Twilio-Signature': valid ? signed(path, params) : 'bad' } })
  }
  async function device() {
    const ws = new WebSocket(base.replace('http', 'ws') + '/device', { headers: { authorization } })
    await once(ws, 'open')
    return ws
  }
  async function media() {
    const path = new URL(events.starts[0][1]).pathname
    const ws = new WebSocket(base.replace('http', 'ws') + path,
      { headers: { 'X-Twilio-Signature': signed(path, {}) } })
    await once(ws, 'open')
    ws.send(JSON.stringify({ event: 'connected' }))
    ws.send(JSON.stringify({ event: 'start', sequenceNumber: '1', streamSid: stream,
      start: { accountSid: cfg.account, callSid: parent, streamSid: stream,
        tracks: ['inbound','outbound'], mediaFormat: { encoding: 'audio/x-mulaw', sampleRate: 8000, channels: 1 } } }))
    return ws
  }
  const incoming = { From: other, To: cfg.gateway, Direction: 'inbound' }
  const path = command => '/voice/' + bridge.current.id + '/' + command
  async function incomingCall(agree = true) {
    const prompt = await (await post('/voice', incoming)).text()
    const dial = await (await post(path('vote'), { Digits: agree ? '1' : '2' })).text()
    const whisper = agree ? await (await post(path('answered'),
      { CallSid: child, ParentCallSid: parent, To: cfg.subscriber })).text() : ''
    return { prompt, dial, whisper }
  }
  return { cfg, bridge, api, events, server, base, post, path, incoming, incomingCall, device,
    authorization, media, advance(ms) { time += ms }, close() {
      if (bridge.current) bridge.finish(bridge.current)
      server.close()
      server.closeAllConnections()
    } }
}
