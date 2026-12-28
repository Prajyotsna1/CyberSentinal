import twilio from 'twilio'

export const number = /^\+[1-9]\d{7,14}$/
export const callId = /^CA[0-9a-f]{32}$/i
export const streamId = /^MZ[0-9a-f]{32}$/i

export function configuration(env) {
  const { PUBLIC_ORIGIN: origin, TWILIO_ACCOUNT_SID: account, TWILIO_AUTH_TOKEN: auth,
    GATEWAY_NUMBER: gateway, SUBSCRIBER_NUMBER: subscriber, DEVICE_TOKEN: token,
    AUTO_MODE: mode = 'warn', SMS_WITHDRAWAL: sms = 'off', OUTBOUND_ALLOWLIST: list = '' } = env
  const outbound = list ? list.split(',') : []
  if (!/^https:\/\/[a-z0-9.-]+$/.test(origin ?? '') || !/^AC[0-9a-f]{32}$/i.test(account ?? '') ||
      !auth || auth.length < 24 || !/^[a-f0-9]{64}$/.test(token ?? '') ||
      ![gateway, subscriber, ...outbound].every(v => number.test(v)) ||
      new Set([gateway, subscriber, ...outbound]).size !== outbound.length + 2 ||
      !['off', 'on'].includes(sms) || !['warn', 'shadow', 'disconnect'].includes(mode)) throw Error('Invalid gateway configuration')
  return { origin, account, auth, gateway, subscriber, token, outbound, mode, smsWithdrawal: sms === 'on' }
}

// No client-supplied CallSid, URL, subscriber or arbitrary dialing target.
export function provider(cfg, httpClient) {
  const api = twilio(cfg.account, cfg.auth, { httpClient, autoRetry: false, timeout: 4000, logLevel: 'error' })
  return {
    async callback(url, statusCallback) {
      const call = await api.calls.create({ from: cfg.gateway, to: cfg.subscriber, url,
        statusCallback, statusCallbackEvent: ['completed'], timeout: 25, timeLimit: 3600 })
      return call.sid
    },
    async start(sid, url) {
      return (await api.calls(sid).streams.create({ url, track: 'both_tracks' })).sid
    },
    async stop(sid, stream) {
      await api.calls(sid).streams(stream).update({ status: 'stopped' })
    },
    async inProgress(parent, child) {
      const [a,b] = await Promise.all([api.calls(parent).fetch(), api.calls(child).fetch()])
      return a.sid === parent && b.sid === child && b.parentCallSid === parent &&
        a.status === 'in-progress' && b.status === 'in-progress'
    },
    async end(sid) {
      const call = await api.calls(sid).update({ status: 'completed' })
      if (call.sid !== sid) return false
      if (call.status === 'completed') return true
      const result = await api.calls(sid).fetch()
      return result.sid === sid && result.status === 'completed'
    }
  }
}
