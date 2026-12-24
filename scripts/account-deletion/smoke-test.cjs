// Optional browser check. Start serve.mjs and the demo emulators first.
const { chromium } = require('playwright-core')
const assert = require('node:assert/strict')
const { randomUUID } = require('node:crypto')

async function exercise(browser, lang, rejected, interrupted, deleted) {
  const page = await browser.newPage({ viewport: { width: 360, height: 780 } })
  try {
    const email = randomUUID() + '@example.invalid'
    const password = randomUUID()
    const signup = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, redirect: 'error',
      body: JSON.stringify({ email, password, returnSecureToken: true })
    })
    assert.equal(signup.status, 200)
    const requests = []
    page.on('request', request => requests.push(new URL(request.url()).port))
    await page.goto('http://127.0.0.1:4176/')
    await page.selectOption('#language', lang === 'en' ? 'mr' : 'en')
    await page.check('#consent')
    await page.selectOption('#language', lang)
    assert.equal(await page.isChecked('#consent'), false)
    assert.equal(await page.getAttribute('html', 'lang'), lang)
    assert.ok(await page.evaluate(() => [...document.querySelectorAll('[data-copy]')].every(
      node => node.textContent.trim() && node.textContent !== 'undefined')))
    await page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth))
    assert.ok(requests.every(port => port === '4176'))
    async function submit(secret) {
      await page.fill('#email', email)
      await page.fill('#password', secret)
      await page.check('#consent')
      await page.click('button')
    }
    await submit(randomUUID())
    await page.getByText(rejected).waitFor()
    assert.equal(await page.locator('#password').inputValue(), '')
    assert.equal(await page.isChecked('#consent'), false)
    assert.ok(!requests.includes('5001'))
    await page.route('http://127.0.0.1:5001/**', route => route.abort(), { times: 1 })
    await submit(password)
    await page.getByText(interrupted).waitFor()
    assert.equal(await page.locator('#email').inputValue(), '')
    assert.equal(await page.isChecked('#consent'), false)
    await submit(password)
    await page.getByText(deleted).waitFor()
    assert.equal(requests.filter(port => port === '5001').length, 2)
    assert.equal(await page.locator('#password').inputValue(), '')
    assert.equal(await page.evaluate(() => localStorage.length + sessionStorage.length), 0)
    assert.equal(await page.locator('form').isVisible(), false)
    console.info(lang, 'passed for rejection, interruption and confirmed deletion.')
  } finally {
    await page.close()
  }
}

async function main() {
  const browser = await chromium.launch({ channel: 'chrome', headless: true })
  try {
    await exercise(browser, 'en', /No deletion was requested/, /Deletion is unconfirmed/, /Test account and cloud data deleted/)
    await exercise(browser, 'hi', /अनुरोध नहीं भेजा गया/, /मिटने की पुष्टि नहीं हुई/, /क्लाउड डेटा मिट गए/)
    await exercise(browser, 'mr', /विनंती पाठवली नाही/, /हटवल्याची खात्री झाली नाही/, /क्लाउड डेटा हटवला आहे/)
    await exercise(browser, 'hi-Latn', /request nahin bheji/, /Deletion confirm nahin hua/, /cloud data mit gaye/)
  } finally {
    await browser.close()
  }
}

main().catch(() => {
  console.error('Browser test failed. Check the local services and the test browser.')
  process.exitCode = 1
})
