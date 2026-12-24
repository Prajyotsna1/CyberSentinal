// Static, development-only site. No proxy, account data or request logging.
import { createServer } from 'node:http'
import { readFileSync } from 'node:fs'

const address = '127.0.0.1'
const port = 4176
const pages = new Map([
  ['/', ['text/html', readFileSync(new URL('index.html', import.meta.url))]],
  ['/delete.mjs', ['text/javascript', readFileSync(new URL('delete.mjs', import.meta.url))]],
  ['/style.css', ['text/css', readFileSync(new URL('style.css', import.meta.url))]]
])

createServer((request, response) => {
  const file = pages.get(request.url)
  if (request.headers.host !== address + ':' + port || !file || request.method !== 'GET') {
    response.writeHead(404).end()
    return
  }
  response.writeHead(200, {
    'Content-Type': file[0] + '; charset=utf-8',
    'Content-Security-Policy': "default-src 'none'; script-src 'self'; style-src 'self'; " +
      "connect-src http://127.0.0.1:9099 http://127.0.0.1:5001; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    'X-Content-Type-Options': 'nosniff',
    'Cache-Control': 'no-store',
    'Referrer-Policy': 'no-referrer'
  })
  response.end(file[1])
}).listen(port, address, () => console.info('Local deletion demo at http://127.0.0.1:4176/'))
