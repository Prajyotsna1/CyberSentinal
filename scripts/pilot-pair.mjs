// One private test pair per process. SDP and optional scoped trial permissions only.
import { execFileSync } from 'node:child_process'
import { createHash, randomBytes, sign } from 'node:crypto'
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:https'
import { isIPv4 } from 'node:net'
import { pathToFileURL, fileURLToPath } from 'node:url'

const dir = fileURLToPath(new URL('../out/pilot-link/', import.meta.url))
const lifetime = 180_000
const limit = 32_768

export function pair(now = Date.now) {
  const expires = now() + lifetime
  const codes = ['A', 'B'].map(role => role + randomBytes(16).toString('hex'))
  const descriptions = [null, null]
  const delivered = [false, false]
  function exchange(code, path, body) {
    const i = codes.indexOf(code)
    if (i < 0) return [403]
    if (now() >= expires) return [410]
    if (path === '/publish') {
      if (descriptions[i] !== null || delivered[1-i]) return [409]
      if (!body.length || body.length > limit || !body.startsWith('v=0\r\n')) return [400]
      descriptions[i] = body
      return [204]
    }
    if (path !== '/read' || body.length) return [400]
    if (delivered[i]) return [410]
    if (!descriptions[1-i]) return [204]
    delivered[i] = true
    const remote = descriptions[1-i]
    descriptions[1-i] = null
    return [200, remote]
  }
  return { codes, exchange, done: () => delivered.every(Boolean) }
}

function init(address) {
  if (!isIPv4(address) || !/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(address))
    throw new Error('Use 10.0.2.2 for emulators or a private lab IPv4 address')
  mkdirSync(dir, { recursive: true, mode: 0o700 })
  mkdirSync(dir + 'public', { recursive: true })
  execFileSync('openssl', ['req', '-newkey', 'rsa:3072', '-nodes', '-x509', '-days', '7',
    '-subj', '/CN=CyberSentinel temporary test host', '-addext', 'subjectAltName=IP:' + address,
    '-keyout', dir + 'host.key', '-out', dir + 'public/pilot-host.pem'], { stdio: 'ignore' })
  writeFileSync(dir + 'public/pilot-origin.txt', 'https://' + address + ':8643')
}

// The client also checks the installed APK, invitation, route and time on device.
// Nothing in the peer-supplied SDP can opt a phone into the trial.
export function trial(args, key, now = Date.now()) {
  if (!args.length) return null
  const [flag, mode, actor, language, route, apk] = args
  if (args.length !== 6 || flag !== '--trial' || !['shadow', 'disconnect'].includes(mode) ||
      !['A', 'B'].includes(actor) || !['en', 'hi', 'mr', 'hi-Latn'].includes(language) ||
      !['earpiece', 'speaker', 'wired', 'bluetooth'].includes(route))
    throw new Error('Expected --trial shadow|disconnect A|B language route path-to-approved-apk')
  const digest = data => createHash('sha256').update(data).digest('hex')
  const scope = ['pilot-webrtc-49', mode, actor, language, route, digest(readFileSync(apk)), now, now + 300_000]
  return code => {
    const value = [...scope, digest(code)].join('|')
    return value + '.' + sign('sha256', Buffer.from(value), key).toString('base64')
  }
}

function serve() {
  const config = { key: readFileSync(dir + 'host.key'), cert: readFileSync(dir + 'public/pilot-host.pem'),
    minVersion: 'TLSv1.2', requestTimeout: 6000, headersTimeout: 5000, maxHeaderSize: 2048 }
  const host = new URL(readFileSync(dir + 'public/pilot-origin.txt', 'utf8')).hostname
  const permit = trial(process.argv.slice(3), config.key)
  const link = pair()
  const server = createServer(config, async (req, res) => {
    res.setHeader('Cache-Control', 'no-store')
    res.setHeader('Connection', 'close')
    const auth = req.headers.authorization ?? ''
    if (req.method !== 'POST' || !/^Bearer [AB][0-9a-f]{32}$/.test(auth)) return res.writeHead(403).end()
    const code = auth.slice(7)
    if (!link.codes.includes(code)) return res.writeHead(403).end()
    try {
      let data = ''
      for await (const chunk of req) {
        data += chunk.toString('latin1')
        if (data.length > limit) return res.writeHead(413).end()
      }
      const [status, value] = link.exchange(code, req.url, data)
      if (status === 200 && permit) res.setHeader('X-Pilot-Trial', permit(code))
      res.writeHead(status).end(value, 'latin1')
      if (link.done()) server.close()
    } catch { res.destroy() }
  })
  server.maxConnections = 8
  server.listen(8643, host === '10.0.2.2' ? '127.0.0.1' : host, () => {
    // Display once to the operator. Never print request data or media.
    console.log('Give one invitation to each test device. Valid for three minutes.')
    for (const code of link.codes) console.log(code)
  })
  setTimeout(() => { server.close(); server.closeAllConnections() }, lifetime).unref()
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  if (process.argv[2] === 'init') init(process.argv[3] ?? '10.0.2.2')
  else if (process.argv[2] === 'start') serve()
  else throw new Error('Use init [private address] or start')
}
