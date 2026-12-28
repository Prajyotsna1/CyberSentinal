import test from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { setTimeout as sleep } from 'node:timers/promises'
import { harness, packet, parent, child, stream, other } from './harness.mjs'
import { configuration } from '../provider.mjs'

async function setup(t, opts) {
  const h = await harness(opts)
  t.after(() => h.close())
  return h
}
async function until(test) {
  for (let i=0; i<100; i++) {
    if (test()) return
    await sleep(10)
  }
  assert.fail('Timed out waiting for test event')
}

async function joined(t, h) {
  const ws = await h.device()
  t.after(() => ws.terminate())
  const messages = []
  ws.on('message', (data, binary) => messages.push(binary ? data : data.toString()))
  ws.send(h.bridge.current.pin)
  await until(() => h.events.starts.length === 1)
  const media = await h.media()
  t.after(() => media.terminate())
  await until(() => messages.length === 2)
  assert.equal(messages[0], 'paired')
  assert.equal(JSON.parse(messages[1]).mode, h.cfg.mode)
  let seq = 2
  const pulse = async () => {
    const n = messages.length
    for (const side of ['inbound','outbound'])
      media.send(packet(seq++, side, 0, Buffer.alloc(160, 255)))
    await until(() => messages.length === n + 2)
  }
  await pulse()
  return { ws, media, pulse, messages }
}

test('invalid provisioning, unsigned webhook, stale SID and unauthorized callback are refused', async t => {
  assert.throws(() => configuration({}))
  const h = await setup(t)
  assert.equal((await h.post('/voice', h.incoming, false)).status, 403)
  assert.equal((await fetch(h.base+'/callback', { method:'POST', body:other })).status, 403)
  assert.equal((await h.post('/voice', h.incoming)).status, 200)
  assert.equal((await h.post('/voice', h.incoming)).status, 409)
  assert.equal((await h.post(h.path('vote'), { CallSid:child, Digits:'1' })).status, 409)
  assert.equal(h.events.starts.length, 0)
})

test('only an authenticated terminal notification for this incoming call frees the line', async t => {
  const h = await setup(t)
  await h.incomingCall()
  const { ws } = await joined(t, h)
  const completed = { To:h.cfg.gateway, CallStatus:'completed' }
  assert.equal((await h.post('/status', completed, false)).status,403)
  for (const change of [{ To:other }, { CallSid:child }, { CallStatus:'ringing' }]) {
    await h.post('/status', { ...completed, ...change })
    assert.ok(h.bridge.current)
  }
  const closed = once(ws,'close')
  assert.equal((await h.post('/status', completed)).status,200)
  await closed
  assert.equal(h.bridge.current,null)
  assert.equal((await h.post('/status', completed)).status,200)
  assert.deepEqual(h.events.ends,[])
  assert.deepEqual(h.events.stopped,[[parent,stream]])
  assert.equal((await h.post('/voice',h.incoming)).status,409)
  assert.equal((await h.post('/voice',{ ...h.incoming, CallSid:child })).status,200)
})

test('media ends immediately and a delayed provider rejection is never reported as success', async t => {
  const h = await setup(t)
  await h.incomingCall()
  const { ws, pulse, messages } = await joined(t,h)
  ws.send('count')
  await until(() => h.bridge.current.count != null)
  h.advance(10000)
  await pulse()
  ws.send('check')
  await until(() => messages.includes('ready'))
  let respond
  h.api.end = () => new Promise(resolve => { respond = resolve })
  ws.send('end')
  await until(() => h.events.stopped.length === 1 && respond)
  await h.post('/status', { To:h.cfg.gateway, CallStatus:'completed' })
  assert.equal(ws.readyState,1)
  respond(false)
  await until(() => messages.includes('unconfirmed'))
  assert.ok(!messages.includes('confirmed'))
})

test('decline still dials the fixed subscriber without enabling media', async t => {
  const h = await setup(t)
  const result = await h.incomingCall(false)
  assert.match(result.prompt, /Gather/)
  assert.ok(result.dial.includes(h.cfg.subscriber))
  assert.ok(!result.dial.includes('answered'))
  h.advance(151000)
  h.bridge.tick()
  assert.ok(h.bridge.current)
  assert.match(await (await h.post('/voice',{ ...h.incoming, CallSid:child })).text(), /busy/)
  await h.post(h.path('done'), { DialCallSid:child })
  assert.equal(h.bridge.current,null)
  assert.equal(h.events.starts.length, 0)
  assert.equal(h.events.ends.length, 0)
})

test('wrong PIN and old websocket cannot pair. Keep cancels even after final readiness', async t => {
  const h = await setup(t)
  const { whisper } = await h.incomingCall()
  assert.ok(whisper.includes(h.bridge.current.pin.split('').join(', ')))
  const bad = await h.device()
  bad.send('000000')
  await once(bad, 'close')
  assert.equal(h.events.starts.length, 0)
  const { ws, pulse, messages } = await joined(t, h)
  assert.equal(messages[2][0], 1)
  ws.send('count')
  await until(() => h.bridge.current.count != null)
  h.advance(10000)
  await pulse()
  ws.send('check')
  await until(() => messages.includes('ready'))
  ws.send('keep')
  ws.send('end')
  await until(() => h.events.stopped.length > 0)
  assert.deepEqual(h.events.ends, [])
})

test('authorized callback requires subscriber confirmation and remote consent, tracks reversed', async t => {
  const h = await setup(t)
  const request = body => fetch(h.base + '/callback', { method:'POST', body,
    headers:{ Authorization:h.authorization } })
  assert.equal((await request('+12025550118')).status,409)
  assert.equal((await request(other)).status,202)
  assert.equal((await request(other)).status,409)
  const answer = await h.post(h.path('answer'), { From:h.cfg.gateway, To:h.cfg.subscriber })
  assert.match(await answer.text(), /Press 1/)
  const dial = await h.post(h.path('confirm'), { Digits:'1' })
  assert.ok((await dial.text()).includes(other))
  await h.post(h.path('answered'), { CallSid:child, To:other, ParentCallSid:parent })
  assert.equal(h.events.starts.length, 0)
  await h.post(h.path('vote'), { CallSid:child, Digits:'1' })
  const { messages, ws } = await joined(t, h)
  assert.equal(messages[2][0],0)
  assert.equal(messages[3][0],1)
  ws.send('stop')
  await until(() => h.events.stopped.length === 1)
  assert.deepEqual(h.events.stopped, [[parent,stream]])
  assert.deepEqual(h.events.ends, [])
})

for (const mode of ['disconnect','shadow','warn','rejected','expired','early','lost','gap']) {
  test('provider dispatch guard · '+mode, async t => {
    const h = await setup(t, { mode:['warn','shadow'].includes(mode) ? mode : 'disconnect' })
    await h.incomingCall()
    const { ws, media, pulse, messages } = await joined(t,h)
    if (mode === 'gap') media.send(packet(7,'outbound',20,Buffer.alloc(160)))
    else if (mode === 'early' || mode === 'warn') ws.send('end')
    else {
      ws.send('count')
      await until(() => h.bridge.current.count != null)
      h.advance(10000)
      await pulse()
      if (mode === 'lost') h.events.active = false
      ws.send('check')
      if (mode !== 'lost') {
        await until(() => messages.includes('ready'))
        if (mode === 'expired') h.advance(900)
        if (mode === 'rejected') h.events.confirm = false
        ws.send('end')
        ws.send('end')
      }
    }
    await until(() => h.events.stopped.length === 1)
    const sent = ['disconnect','rejected'].includes(mode)
    assert.deepEqual(h.events.ends, sent ? [parent] : [])
    if (sent) await until(() => messages.includes(mode === 'disconnect' ? 'confirmed' : 'unconfirmed'))
    assert.equal(messages.includes('confirmed'), mode === 'disconnect')
  })
}

const withdraw = h => ({ From:other, To:h.cfg.gateway, MessageSid:'SM'+'5'.repeat(32), Body:' NO CHECKS ' })

test('messaging withdrawal is opt-in, signed, scoped to the remote and stop-only', async t => {
  const off = await setup(t)
  assert.doesNotMatch((await off.incomingCall()).prompt, /NO CHECKS/)
  assert.equal((await off.post('/withdraw', withdraw(off))).status, 404)
  const h = await setup(t, { smsWithdrawal:true })
  assert.match((await h.incomingCall()).prompt, /NO CHECKS/)
  const s = h.bridge.current
  assert.equal((await h.post('/withdraw', withdraw(h), false)).status, 403)
  for (const bad of [{ From:h.cfg.subscriber }, { To:other }, { MessageSid:parent },
    { Body:'keep' }, { Body:'no checks please' }]) {
    assert.equal((await h.post('/withdraw', { ...withdraw(h), ...bad })).status, 200)
    assert.equal(s.stopped,false)
  }
  const code = s.pin
  const receipt = await h.post('/withdraw', withdraw(h))
  assert.equal(await receipt.text(), '<Response/>')
  assert.equal(s.pin,null)
  assert.equal(s.consent,false)
  assert.equal(s.stopped,true)
  assert.equal(h.bridge.current,s)
  assert.equal(h.events.starts.length,0)
  const ws = await h.device()
  const closed = once(ws,'close')
  ws.send(code)
  await closed
  assert.deepEqual(h.events.ends,[])
})

test('withdrawal before the vote or private answer survives a late affirmative vote', async t => {
  for (const beforeVote of [true,false]) {
    const h = await setup(t, { smsWithdrawal:true })
    await h.post('/voice', h.incoming)
    if (beforeVote) await h.post('/withdraw', withdraw(h))
    const response = await h.post(h.path('vote'), { Digits:'1' })
    assert.ok((await response.text()).includes(h.cfg.subscriber))
    if (!beforeVote) {
      await h.post('/withdraw', withdraw(h))
      const answer = await h.post(h.path('answered'), { CallSid:child, ParentCallSid:parent, To:h.cfg.subscriber })
      assert.doesNotMatch(await answer.text(), /code/)
    }
    assert.equal(h.bridge.current.consent,false)
    assert.equal(h.events.starts.length,0)
    assert.deepEqual(h.events.ends,[])
  }
})

for (const phase of ['speech','countdown','checking','approved']) {
  test('withdrawal prevents all further audio and dispatch during '+phase, async t => {
    const h = await setup(t, { smsWithdrawal:true })
    await h.incomingCall()
    const { ws, pulse, messages } = await joined(t,h)
    const s = h.bridge.current
    let release
    if (phase !== 'speech') {
      ws.send('count')
      await until(() => s.count != null)
    }
    if (phase === 'checking' || phase === 'approved') {
      h.advance(10000)
      await pulse()
      if (phase === 'checking') h.api.inProgress = () => new Promise(resolve => { release = resolve })
      ws.send('check')
      await until(() => release || messages.includes('ready'))
    }
    const n = messages.filter(Buffer.isBuffer).length
    const closed = once(ws,'close')
    await h.post('/withdraw',withdraw(h))
    if (release) release(true)
    await h.bridge.control(s,'end')
    await h.post('/withdraw',withdraw(h))
    await closed
    assert.ok(messages.includes('withdrawn'))
    assert.equal(messages.filter(Buffer.isBuffer).length,n)
    if (phase === 'checking') assert.ok(!messages.includes('ready'))
    assert.equal(s.approved,null)
    assert.equal(s.stopped,true)
    assert.equal(s.consent,false)
    assert.deepEqual(h.events.stopped,[[parent,stream]])
    assert.deepEqual(h.events.ends,[])
  })
}

test('outgoing remote can stop a pending stream without hanging up or forwarding buffered audio', async t => {
  const h = await setup(t, { smsWithdrawal:true })
  assert.ok(await h.bridge.callback(other))
  await h.post(h.path('answer'), { From:h.cfg.gateway, To:h.cfg.subscriber })
  await h.post(h.path('confirm'), { Digits:'1' })
  const prompt = await h.post(h.path('answered'), { CallSid:child, To:other, ParentCallSid:parent })
  assert.match(await prompt.text(), /NO CHECKS/)
  await h.post(h.path('vote'), { CallSid:child, Digits:'1' })
  let release
  h.api.start = (sid, url) => new Promise(resolve => {
    h.events.starts.push([sid,url])
    release = resolve
  })
  const ws = await h.device()
  const messages = []
  ws.on('message', (data, binary) => messages.push(binary ? data : data.toString()))
  ws.send(h.bridge.current.pin)
  await until(() => release)
  const media = await h.media()
  media.send(packet(2,'outbound',0,Buffer.alloc(160,255)))
  await until(() => h.bridge.current.pending.length === 1)
  const buffered = h.bridge.current.pending[0]
  const closed = once(ws,'close')
  await h.post('/withdraw',withdraw(h))
  release(stream)
  await closed
  await until(() => h.events.stopped.length === 1)
  assert.deepEqual(buffered,Buffer.alloc(buffered.length))
  assert.deepEqual(messages,['paired','withdrawn'])
  assert.deepEqual(h.events.ends,[])
  assert.deepEqual(h.events.stopped,[[parent,stream]])
})
