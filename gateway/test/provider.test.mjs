import test from 'node:test'
import assert from 'node:assert/strict'
import { provider } from '../provider.mjs'
import { config, parent, child, stream } from './harness.mjs'

// Exercise the pinned SDK's actual URL and form serialization without a network connection.
test('provider scopes both-track media and one completion to the correct parent', async () => {
  const calls = 'https://api.twilio.com/2010-04-01/Accounts/' + config.account + '/Calls'
  const requests = []
  let related = true
  let completed = false
  const api = provider(config, {
    async request({ uri, method, data }) {
      requests.push({ uri, method, data })
      const isChild = uri === calls + '/' + child + '.json'
      const isStream = uri.includes('/Streams')
      const body = { sid: isStream ? stream : isChild ? child : parent,
        parent_call_sid: isChild && related ? parent : null,
        status: completed ? 'completed' : 'in-progress' }
      return { statusCode: 200, body: JSON.stringify(body), headers: {} }
    }
  })
  const answer = config.origin + '/voice/test/answer'
  const status = config.origin + '/voice/test/complete'
  assert.equal(await api.callback(answer, status), parent)
  assert.equal(requests[0].uri, calls + '.json')
  assert.equal(requests[0].data.From, config.gateway)
  assert.equal(requests[0].data.To, config.subscriber)
  assert.equal(requests[0].data.Url, answer)
  assert.equal(requests[0].data.StatusCallback, status)
  assert.equal(requests[0].data.Record, undefined)
  assert.equal(await api.inProgress(parent,child), true)
  related = false
  assert.equal(await api.inProgress(parent,child), false)
  const media = 'wss://voice.example.org/media/test'
  assert.equal(await api.start(parent, media), stream)
  assert.equal(requests.at(-1).uri, calls + '/' + parent + '/Streams.json')
  assert.equal(requests.at(-1).data.Track, 'both_tracks')
  assert.equal(requests.at(-1).data.Url, media)
  await api.stop(parent,stream)
  assert.equal(requests.at(-1).uri, calls + '/' + parent + '/Streams/' + stream + '.json')
  assert.equal(requests.at(-1).data.Status, 'stopped')
  assert.equal(await api.end(parent), false)
  assert.equal(requests.at(-2).data.Status,'completed')
  assert.equal(requests.at(-1).method.toUpperCase(),'GET')
  completed = true
  assert.equal(await api.end(parent), true)
  assert.equal(requests.at(-1).uri, calls + '/' + parent + '.json')
  assert.equal(requests.at(-1).data.Status,'completed')
})
