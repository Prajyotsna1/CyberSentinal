const form = document.querySelector('#request')
const status = document.querySelector('[role=status]')
const button = form.querySelector('button')

const language = document.querySelector('#language')
const labels = [...document.querySelectorAll('[data-copy]')]
const english = Object.fromEntries(labels.map(node => [node.dataset.copy, node.textContent]))
const copy = {
  en: {
    ...english,
    checking: 'Checking your test account…',
    requesting: 'Requesting deletion…',
    deleted: 'Test account and cloud data deleted. Local device copies are unchanged.',
    interrupted: 'Deletion is unconfirmed. Check the emulator job before trying again.',
    rejected: 'Could not verify this test account. No deletion was requested.'
  },
  hi: {
    test: 'स्थानीय परीक्षण', language: 'भाषा', title: 'परीक्षण खाता मिटाएँ',
    effect: 'स्थानीय Firebase एमुलेटर से आपका खाता, सिंक किए गए सारांश और मिटाने के रिकॉर्ड हमेशा के लिए हटा दिए जाएँगे।',
    copies: 'डिवाइस पर रखी प्रतियाँ अपनी मूल समय सीमा तक रहेंगी। उन्हें पहले मिटाने के लिए हर डिवाइस पर सहेजी गई जाँचें खोलें।',
    note: 'सिर्फ़ परीक्षण के लिए @example.invalid ईमेल और पासवर्ड इस्तेमाल करें। यह पेज केवल स्थानीय डेमो में काम करता है।',
    email: 'परीक्षण ईमेल', password: 'परीक्षण पासवर्ड',
    confirm: 'मुझे पता है कि यह कार्रवाई वापस नहीं ली जा सकती।',
    submit: 'खाता और क्लाउड डेटा मिटाएँ', checking: 'परीक्षण खाते की जाँच हो रही है…',
    requesting: 'मिटाने का अनुरोध भेजा जा रहा है…',
    deleted: 'परीक्षण खाता और क्लाउड डेटा मिट गए। डिवाइस पर रखी प्रतियाँ नहीं बदली हैं।',
    interrupted: 'मिटने की पुष्टि नहीं हुई। दोबारा कोशिश करने से पहले एमुलेटर में अनुरोध की स्थिति जाँचें।',
    rejected: 'परीक्षण खाते की पुष्टि नहीं हुई। मिटाने का अनुरोध नहीं भेजा गया।'
  },
  mr: {
    test: 'स्थानिक चाचणी', language: 'भाषा', title: 'चाचणी खाते हटवा',
    effect: 'स्थानिक Firebase एम्युलेटरमधून तुमचे खाते, सिंक केलेले सारांश आणि हटवण्याच्या नोंदी कायमच्या हटवल्या जातील.',
    copies: 'डिव्हाइसवरील प्रती त्यांची मूळ मुदत संपेपर्यंत राहतील. त्याआधी त्या हटवण्यासाठी प्रत्येक डिव्हाइसवर जतन केलेल्या तपासण्या उघडा.',
    note: 'चाचणीसाठीच @example.invalid ईमेल आणि पासवर्ड वापरा. हे पान फक्त स्थानिक डेमोमध्ये चालते.',
    email: 'चाचणी ईमेल', password: 'चाचणी पासवर्ड',
    confirm: 'ही कृती पूर्ववत करता येणार नाही हे मला समजले आहे.',
    submit: 'खाते आणि क्लाउड डेटा हटवा', checking: 'चाचणी खाते तपासत आहोत…',
    requesting: 'हटवण्याची विनंती पाठवत आहोत…',
    deleted: 'चाचणी खाते आणि क्लाउड डेटा हटवला आहे. डिव्हाइसवरील प्रती तशाच आहेत.',
    interrupted: 'खाते हटवल्याची खात्री झाली नाही. पुन्हा प्रयत्न करण्यापूर्वी एम्युलेटरमध्ये विनंतीची स्थिती तपासा.',
    rejected: 'चाचणी खात्याची खात्री झाली नाही. हटवण्याची विनंती पाठवली नाही.'
  },
  'hi-Latn': {
    test: 'Local test', language: 'Bhasha', title: 'Test account mitaayein',
    effect: 'Local Firebase emulator se account, synced summaries aur deletion records hamesha ke liye mit jaayenge.',
    copies: 'Device par saved copies apni original expiry tak rahengi. Pehle mitaane ke liye har device par Saved checks kholein.',
    note: 'Sirf test ke liye @example.invalid email aur password use karein. Yeh page sirf local demo mein chalta hai.',
    email: 'Test email', password: 'Test password', confirm: 'Mujhe pata hai ki ise undo nahin kar sakte.',
    submit: 'Account aur cloud data mitaayein', checking: 'Test account check ho raha hai…',
    requesting: 'Deletion request bhej rahe hain…',
    deleted: 'Test account aur cloud data mit gaye. Device ki copies mein koi badlaav nahin hua.',
    interrupted: 'Deletion confirm nahin hua. Dobara try karne se pehle emulator mein request check karein.',
    rejected: 'Test account verify nahin hua. Deletion request nahin bheji gayi.'
  }
}

let message
function show(key) {
  message = key
  status.textContent = copy[language.value][key]
}

function translate() {
  const strings = copy[language.value]
  document.documentElement.lang = language.value
  document.title = strings.title + ' · CyberSentinel'
  for (const node of labels) node.textContent = strings[node.dataset.copy]
  // Confirm the consequence in the selected language before sending.
  form.querySelector('#consent').checked = false
  if (message) show(message)
}
language.addEventListener('change', translate)
translate()
form.hidden = false

async function post(url, body, token) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = 'Bearer ' + token
  const response = await fetch(url, {
    method: 'POST', headers, body: JSON.stringify(body), cache: 'no-store',
    credentials: 'omit', redirect: 'error', signal: AbortSignal.timeout(30000)
  })
  return response.ok ? response.json() : null
}

window.addEventListener('pagehide', () => form.reset())
form.addEventListener('submit', async event => {
  event.preventDefault()
  if (button.disabled || !form.reportValidity()) return
  for (const field of form.elements) field.disabled = true
  show('checking')
  let requested = false
  try {
    const email = form.querySelector('#email').value
    const signIn = post('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=demo',
      { email, password: form.querySelector('#password').value, returnSecureToken: true })
    form.reset()
    const session = await signIn
    if (!session?.idToken || session.email?.toLowerCase() !== email.toLowerCase()) throw new Error()
    requested = true
    show('requesting')
    const response = await post('http://127.0.0.1:5001/demo-cybersentinel/us-central1/account',
      { data: { op: 'deleteAccount', confirm: true } }, session.idToken)
    if (response?.result?.deleted !== true) throw new Error()
    form.hidden = true
    show('deleted')
  } catch {
    show(requested ? 'interrupted' : 'rejected')
  } finally {
    form.reset()
    for (const field of form.elements) field.disabled = false
    status.focus()
  }
})
