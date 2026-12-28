import { createServer } from 'node:http'
import { timingSafeEqual } from 'node:crypto'
import { pathToFileURL } from 'node:url'
import { spawnSync } from 'node:child_process'
import { WebSocketServer } from 'ws'
import twilio from 'twilio'
import { configuration, provider } from './provider.mjs'
import { Bridge } from './bridge.mjs'

export function gateway(cfg, api = provider(cfg)) {
  const bridge = new Bridge(cfg, api)
  const app = new WebSocketServer({ noServer: true, maxPayload: 64, perMessageDeflate: false })
  const media = new WebSocketServer({ noServer: true, maxPayload: 8192, perMessageDeflate: false })
  const validDevice = req => {
    const sent = Buffer.from(req.headers.authorization ?? '')
    const key = Buffer.from('Bearer ' + cfg.token)
    return sent.length === key.length && timingSafeEqual(sent, key)
  }
  const signed = (req, params) => {
    const signature = req.headers['x-twilio-signature']
    if (!signature) return false
    const url = cfg.origin + req.url
    // The voice provider can canonicalize a WebSocket handshake with a trailing slash.
    return twilio.validateRequest(cfg.auth, signature, url, params) ||
      (req.url.startsWith('/media/') && twilio.validateRequest(cfg.auth, signature, url + '/', params))
  }
  const server = createServer({ requestTimeout: 9000, headersTimeout: 5000 }, async (req, res) => {
    const reply = (status, body = '', type = 'text/plain') => {
      res.writeHead(status, { 'Content-Type': type, 'Cache-Control': 'no-store' })
      res.end(body)
    }
    try {
      if (req.method !== 'POST') return reply(405)
      let body = ''
      for await (const chunk of req) {
        body += chunk.toString('utf8')
        if (body.length > 16384) return reply(413)
      }
      if (req.url === '/info' || req.url === '/callback') {
        if (!validDevice(req)) return reply(403)
        if (req.url === '/info') return reply(200, JSON.stringify({
          number: cfg.gateway, outbound: cfg.outbound.length > 0
        }), 'application/json')
        return reply(await bridge.callback(body) ? 202 : 409)
      }
      const withdrawal = req.url === '/withdraw' && cfg.smsWithdrawal
      if ((!withdrawal && req.url !== '/status' && !/^\/voice(?:\/[a-f0-9]{48}\/(answer|confirm|answered|vote|done|complete))?$/.test(req.url)) ||
          !req.headers['content-type']?.startsWith('application/x-www-form-urlencoded')) return reply(404)
      const fields = new URLSearchParams(body)
      const params = Object.fromEntries(fields)
      if (fields.size !== Object.keys(params).length || params.AccountSid !== cfg.account ||
          !signed(req, params)) return reply(403)
      if (withdrawal) {
        bridge.withdraw(params)
        // No reply SMS and no confirmation of the existence of a call.
        return reply(200, '<Response/>', 'text/xml')
      }
      const xml = bridge.webhook(req.url, params)
      return xml ? reply(200, xml, 'text/xml') : reply(409)
    } catch { reply(400) }
  })
  server.on('upgrade', (req, socket, head) => {
    socket.on('error', () => socket.destroy())
    try {
      const client = req.url === '/device' && validDevice(req)
      if (!client && (!/^\/media\/[a-f0-9]{48}$/.test(req.url) || !signed(req, {})))
        return socket.destroy()
      const ws = client ? app : media
      if (ws.clients.size >= 4) return socket.destroy()
      ws.handleUpgrade(req, socket, head, peer => {
        peer.on('error', () => peer.terminate())
        if (client) bridge.attach(peer)
        else bridge.media(peer, req.url)
      })
    } catch { socket.destroy() }
  })
  const timer = setInterval(() => bridge.tick(), 250)
  timer.unref()
  server.on('close', () => clearInterval(timer))
  return { bridge, server }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const mode = process.env.GATEWAY_MODE ?? (process.env.TWILIO_ACCOUNT_SID ? 'provider' : 'local')
  if (mode === 'local') {
    console.log('Local gateway self-test. No phone number or carrier connection. Exits after checking both audio tracks.')
    const check = spawnSync(process.execPath, ['--test', 'test/local.test.mjs'],
      { cwd: new URL('.', import.meta.url), stdio: 'inherit' })
    process.exitCode = check.status ?? 1
  } else if (mode === 'provider') {
    const { server } = gateway(configuration(process.env))
    server.listen(Number(process.env.PORT ?? 8080), '127.0.0.1', () => console.log('Voice gateway listening on loopback'))
  } else throw Error('Unknown gateway mode')
}
