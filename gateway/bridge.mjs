import { createHash, randomBytes, randomInt } from 'node:crypto'
import twilio from 'twilio'
import { number, callId, streamId } from './provider.mjs'

const voice = () => new twilio.twiml.VoiceResponse()
const nonce = () => randomBytes(24).toString('hex')
const open = socket => socket?.readyState === 1
const send = (socket, event) => { if (open(socket)) socket.send(event) }
const wait = ms => new Promise(done => setTimeout(done, ms))

// One process protects one subscriber. This also prevents cross-account pairing.
export class Bridge {
  constructor(cfg, api, clock = () => performance.now()) {
    this.cfg = cfg
    this.api = api
    this.now = clock
    this.recent = new Map()
    this.withdrawals = new Map()
    this.current = null
    this.lastCallback = -Infinity
  }

  create(outgoing, remote, sid) {
    const s = {
      outgoing, remote, sid, id: nonce(), mediaId: nonce(), phase: outgoing ? 'calling' : 'ask',
      pin: String(randomInt(100000, 1000000)), issued: this.now(), attempts: 0, consent: false,
      stopped: false, sent: false, last: [0,0], count: null, approved: null
    }
    this.current = s
    return s
  }

  async callback(destination) {
    if (this.current || !this.cfg.outbound.includes(destination) || this.now() - this.lastCallback < 60000)
      return false
    this.lastCallback = this.now()
    const s = this.create(true, destination, null)
    try {
      const sid = await this.api.callback(this.url(s, 'answer'), this.url(s, 'complete'))
      if (!callId.test(sid) || (s.sid && s.sid !== sid)) throw Error()
      s.sid = sid
      return true
    } catch {
      this.finish(s)
      return false
    }
  }

  url(s, action) { return this.cfg.origin + '/voice/' + s.id + '/' + action }

  ask(s, subscriber) {
    const x = voice()
    const question = subscriber
      ? 'CyberSentinel callback. Press 1 to call the requested destination. Otherwise hang up.'
      : 'CyberSentinel can send both voices through a private gateway for scam checks on the subscriber’s phone. ' +
        'It may automatically hang up after a warning. To stop, say stop analysis or hang up. ' +
        (this.cfg.smsWithdrawal ? 'You can also text the words NO CHECKS from this phone to this number. ' +
          'Text charges and delays may apply. ' : '') +
        'Press 1 to agree. Press 2 or wait to continue without analysis.'
    x.gather({ input: 'dtmf', numDigits: 1, timeout: 6, actionOnEmptyResult: true,
      action: this.url(s, subscriber ? 'confirm' : 'vote'), method: 'POST' }).say(question)
    return x.toString()
  }

  whisper(s, response) {
    const spoken = s.pin.split('').join(', ')
    response.say('Your private Guard code is ' + spoken + '. Again, ' + spoken +
      '. Enter it in Guard only. Do not share this code.')
  }

  dial(s) {
    const x = voice()
    if (s.outgoing) this.whisper(s, x)
    const dial = x.dial({ callerId: this.cfg.gateway, timeout: 28, timeLimit: 3600,
      action: this.url(s, 'done'), method: 'POST' })
    const options = s.outgoing || s.consent ? { url: this.url(s, 'answered'), method: 'POST' } : {}
    dial.number(options, s.outgoing ? s.remote : this.cfg.subscriber)
    s.phase = 'dial'
    return x.toString()
  }

  // Called only after the HTTP layer verifies the exact public URL, account and form signature.
  webhook(path, form) {
    const sid = form.CallSid
    if (!callId.test(sid)) return null
    if (path === '/voice') {
      if (form.To !== this.cfg.gateway || form.Direction !== 'inbound' || form.From === this.cfg.subscriber)
        return null
      const key = createHash('sha256').update(sid).digest('hex')
      if (this.recent.has(key)) return null
      const x = voice()
      if (this.current || this.recent.size >= 512) {
        x.reject({ reason: 'busy' })
        return x.toString()
      }
      this.recent.set(key, this.now())
      const s = this.create(false, form.From, sid)
      if (!number.test(s.remote) || s.remote === this.cfg.gateway) return this.dial(s)
      return this.ask(s, false)
    }
    const s = this.current
    if (path === '/status') {
      // The Dial action is skipped when the original caller hangs up first.
      if (s && !s.outgoing && s.sid === sid && form.To === this.cfg.gateway &&
          ['completed','canceled','failed','busy','no-answer'].includes(form.CallStatus)) this.finish(s)
      return voice().toString()
    }
    if (!s || !path.startsWith('/voice/' + s.id + '/')) return null
    const action = path.split('/')[3]
    const x = voice()
    if (action === 'answer' && s.phase === 'calling' && form.To === this.cfg.subscriber &&
        form.From === this.cfg.gateway && (!s.sid || sid === s.sid)) {
      s.sid = sid
      s.phase = 'confirm'
      return this.ask(s, true)
    }
    if (action === 'complete' && sid === s.sid &&
        ['busy','canceled','completed','failed','no-answer'].includes(form.CallStatus)) {
      this.finish(s)
      return x.toString()
    }
    if (action === 'confirm' && s.phase === 'confirm' && sid === s.sid) {
      if (form.Digits === '1') return this.dial(s)
      this.finish(s)
      x.hangup()
      return x.toString()
    }
    if (action === 'answered' && s.phase === 'dial' && sid !== s.sid &&
        (!form.ParentCallSid || form.ParentCallSid === s.sid) &&
        form.To === (s.outgoing ? s.remote : this.cfg.subscriber)) {
      s.child = sid
      s.phase = s.outgoing ? 'ask' : 'connected'
      if (s.outgoing) return this.ask(s, false)
      if (s.consent && !s.stopped) this.whisper(s, x)
      return x.toString()
    }
    if (action === 'vote' && s.phase === 'ask' && sid === (s.outgoing ? s.child : s.sid)) {
      s.consent = !s.stopped && form.Digits === '1'
      if (!s.outgoing) return this.dial(s)
      s.phase = 'connected'
      if (!s.consent) this.stop(s)
      else this.start(s)
      return x.toString()
    }
    if (action === 'done' && sid === s.sid && (!s.child || s.child === form.DialCallSid)) {
      this.finish(s)
      x.hangup()
      return x.toString()
    }
    return null
  }

  // Called only after verifying the signed inbound messaging webhook. This
  // command can only revoke consent. It never sends a message or ends a call.
  withdraw(form) {
    const s = this.current
    if (!this.cfg.smsWithdrawal || !s || s.stopped || s.sent || !['ask','connected','dial'].includes(s.phase) ||
        form.To !== this.cfg.gateway ||
        !number.test(form.From) || form.From !== s.remote || !/^SM[0-9a-f]{32}$/i.test(form.MessageSid) ||
        !/^no\s+checks$/i.test(form.Body?.trim())) return
    const key = createHash('sha256').update(form.MessageSid).digest('hex')
    if (this.withdrawals.has(key)) return
    if (this.withdrawals.size >= 512) this.withdrawals.delete(this.withdrawals.keys().next().value)
    this.withdrawals.set(key, this.now())
    s.consent = false
    s.approved = null
    send(s.device, 'withdrawn')
    this.stop(s)
  }

  attach(socket) {
    const s = this.current
    if (!s || s.stopped || s.device || !s.sid || this.now() - s.issued > 150000)
      return socket.close(1008)
    const timer = setTimeout(() => socket.close(1008), 5000)
    timer.unref()
    socket.once('message', (data, binary) => {
      clearTimeout(timer)
      if (binary || s !== this.current || s.device || s.stopped || ++s.attempts > 4 ||
          this.now() - s.issued > 150000 || data.toString() !== s.pin ||
          !['connected', 'dial', 'ask'].includes(s.phase) || (!s.outgoing && !s.child))
        return socket.close(1008)
      s.pin = null
      s.device = socket
      s.attached = this.now()
      socket.on('close', () => this.stop(s))
      socket.on('message', (packet, binary) => {
        if (binary) return this.stop(s)
        this.control(s, packet.toString()).catch(() => this.stop(s))
      })
      send(socket, 'paired')
      this.start(s)
    })
  }

  async start(s) {
    if (!open(s.device) || !s.consent || !s.child || s.starting || s.stopped || s.phase !== 'connected') return
    s.starting = true
    try {
      if (!(await this.api.inProgress(s.sid, s.child)) || s.stopped) return this.stop(s)
      const stream = await this.api.start(s.sid, this.cfg.origin.replace('https:', 'wss:') + '/media/' + s.mediaId)
      if (!streamId.test(stream)) throw Error()
      s.stream = stream
      if (s.stopped) return this.api.stop(s.sid, stream).catch(() => {})
      this.ready(s)
    } catch { this.stop(s) }
  }

  ready(s) {
    if (s.stopped || !s.stream || !s.seen || s.started != null) return
    if (s.stream !== s.seen) return this.stop(s)
    s.started = this.now()
    send(s.device, JSON.stringify({ mode: this.cfg.mode, remote: s.remote }))
    for (const data of s.pending) send(s.device, data)
    s.pending = []
  }

  media(socket, path) {
    const s = this.current
    if (!s || path !== '/media/' + s.mediaId || s.media || !s.starting || s.stopped)
      return socket.close(1008)
    s.media = socket
    s.pending = []
    let sequence = 1
    socket.on('close', () => this.stop(s))
    socket.on('message', (data, binary) => {
      try {
        if (binary || s.stopped || !open(s.device)) throw Error()
        const msg = JSON.parse(data)
        if (msg.event === 'connected' && sequence === 1) return
        if (Number(msg.sequenceNumber) !== sequence++) throw Error()
        if (msg.event === 'start' && !s.seen) {
          const v = msg.start
          if (v.accountSid !== this.cfg.account || v.callSid !== s.sid || !streamId.test(v.streamSid) ||
              msg.streamSid !== v.streamSid || v.mediaFormat.encoding !== 'audio/x-mulaw' ||
              v.mediaFormat.sampleRate !== 8000 || v.mediaFormat.channels !== 1 ||
              !v.tracks.includes('inbound') || !v.tracks.includes('outbound')) throw Error()
          s.seen = v.streamSid
          return this.ready(s)
        }
        if (!s.seen || msg.streamSid !== s.seen || msg.event !== 'media') throw Error()
        const { track, timestamp, payload } = msg.media
        if (!['inbound','outbound'].includes(track) || !/^\d{1,9}$/.test(timestamp) ||
            !/^[A-Za-z0-9+/]+={0,2}$/.test(payload)) throw Error()
        const audio = Buffer.from(payload, 'base64')
        if (audio.length < 8 || audio.length > 800 || audio.length % 8 ||
            audio.toString('base64') !== payload || s.device.bufferedAmount > 16000) throw Error()
        const side = track === (s.outgoing ? 'outbound' : 'inbound') ? 1 : 0
        s.last[side] = this.now()
        const out = Buffer.allocUnsafe(5 + audio.length)
        out[0] = side
        out.writeUInt32BE(Number(timestamp), 1)
        audio.copy(out, 5)
        if (s.started != null) send(s.device, out)
        else if (s.pending.length < 100) s.pending.push(out)
        else throw Error()
      } catch { this.stop(s) }
    })
  }

  healthy(s) {
    return s === this.current && !s.stopped && s.consent && s.started != null &&
      open(s.device) && open(s.media) && s.last.every(t => t > 0 && this.now() - t < 500)
  }

  async control(s, command) {
    if (s.stopped || s.sent) return
    if (command === 'stop') return this.stop(s)
    if (command === 'keep') {
      s.kept = true
      return
    }
    if (s.kept || this.cfg.mode === 'warn' || !this.healthy(s)) return this.stop(s)
    if (command === 'count' && s.count == null) {
      s.count = this.now()
      return
    }
    if (command === 'check' && s.count != null && !s.checking) {
      s.checking = true
      const remaining = s.count + 10000 - this.now()
      if (remaining > 500 || remaining < -1000) return this.stop(s)
      if (remaining > 0) await wait(remaining)
      if (!this.healthy(s) || s.kept || !(await this.api.inProgress(s.sid, s.child)) ||
          !this.healthy(s) || s.kept) return this.stop(s)
      s.approved = this.now()
      send(s.device, 'ready')
      return
    }
    if (command !== 'end' || this.cfg.mode !== 'disconnect' || s.approved == null ||
        this.now() - s.approved > 750 || this.now() - s.count > 11500) return this.stop(s)
    s.sent = true
    // Tear down analysis immediately. Keep only the control channel for the REST result.
    this.stop(s)
    const confirmed = await this.api.end(s.sid).catch(() => false)
    send(s.device, confirmed ? 'confirmed' : 'unconfirmed')
    this.stop(s, true)
  }

  stop(s, final = false) {
    if (!s.stopped) {
      s.stopped = true
      for (const packet of s.pending ?? []) packet.fill(0)
      s.pending = []
      s.pin = null
      s.media?.close()
      if (s.stream) this.api.stop(s.sid, s.stream).catch(() => {})
    }
    if (!s.sent || final) s.device?.close()
  }

  finish(s) {
    this.stop(s)
    if (s === this.current) this.current = null
  }

  tick() {
    for (const entries of [this.recent, this.withdrawals])
      for (const [key, time] of entries) if (this.now() - time > 3600000) entries.delete(key)
    const s = this.current
    if (!s) return
    const age = this.now() - s.issued
    // With no consent an inbound Dial skips the private answer hook. Its child ID
    // is unknown even on a connected call. Keep the slot until done or status.
    const unmonitoredDial = !s.outgoing && !s.consent && s.phase === 'dial'
    if (age > 3720000 || (!s.child && !unmonitoredDial && age > 150000)) return this.finish(s)
    if (s.stopped) return
    if ((s.started != null && this.now() - s.started > 1500 && !this.healthy(s)) ||
        (s.started == null && (age > 150000 || this.now() - s.attached > 60000))) this.stop(s)
  }
}
