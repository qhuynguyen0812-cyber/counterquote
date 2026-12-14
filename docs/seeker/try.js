'use strict'
const byId = id => document.getElementById(id)
const originalText = "Counterquote v1\nPrice quote only. No payment authorization.\nMerchant 8GfxYRr4RWaFMVPaP2oRu8GKJM5WSLaHqN3mL2rcKV1j\nItem Jasmine tea\nPrice VND 45000\nUTC day 2026-12-13\nSOL rate 1489354.388336499\nObserved 1797120000\nLamports 30214434\nIssued 1797120781\nExpires 1797121081\nSignature 3nmti9CAny288fkp3gt5AAnFuqqLudBKR5JE8F9WzwsECGRQLznCbAXT49YqJtwsSTdpUqMgv5iBnBSvzDt9Madv"
const editedText = originalText.replace('Item Jasmine tea\n', 'Item Jasmine Tea\n')
const copyButton = byId('copy')
const originalReason = byId('why').textContent
const originalVerdict = byId('verdict').textContent
let version = 0
async function checkSample(text, selected) {
  const proof = byId('proof')
  proof.hidden = false
  proof.dataset.proof = 'checking'
  proof.textContent = 'Checking the signature locally…'
  let result = 'unavailable'
  try { result = await Archive.check(text) } catch { /* offline or older browser */ }
  // A slow check must never label the other QR after the selection changes.
  if (selected !== version) return
  proof.dataset.proof = result
  proof.textContent = {
    valid: 'Browser check · Valid Ed25519 signature',
    invalid: 'Browser check · Signature mismatch',
    malformed: 'Sample unreadable. Try the Android app.',
    unavailable: 'No browser verification here. Check in the Android app.'
  }[result]
}
function selectQuote(edited) {
  version++
  byId('original').setAttribute('aria-pressed', String(!edited))
  byId('edited').setAttribute('aria-pressed', String(edited))
  byId('item').replaceChildren('Jasmine ')
  const letter = document.createElement('em')
  letter.textContent = edited ? 'T' : 't'
  byId('item').append(letter, 'ea')
  for (const qr of document.querySelectorAll('[data-choice]')) {
    qr.hidden = qr.dataset.choice !== (edited ? 'edited' : 'original')
    if (qr.hidden) qr.removeAttribute('id')
    else qr.id = 'qr'
  }
  byId('verdict').textContent = edited ? 'Expected on Android · Invalid signature' : originalVerdict
  byId('why').textContent = edited
    ? 'Only t changed to T. The amount and signature stayed the same. The app should say “Invalid quote or signature”.'
    : originalReason
  byId('text').hidden = true
  byId('text').value = edited ? editedText : originalText
  checkSample(byId('text').value, version)
  copyButton.textContent = edited ? 'Copy edited text' : 'Copy original text'
}
byId('original').onclick = () => selectQuote(false)
byId('edited').onclick = () => selectQuote(true)
copyButton.onclick = async () => {
  const selected = version
  const box = byId('text')
  try {
    await navigator.clipboard.writeText(box.value)
    if (version === selected) copyButton.textContent = 'Copied · Paste in Buyer'
  } catch {
    if (version !== selected) return
    box.hidden = false
    box.focus()
    box.select()
    copyButton.textContent = 'Select and copy the text below'
  }
}
selectQuote(false)

const amount = byId('amount')
const fiat = byId('fiat')
const examples = {VND: '45000', USD: '2.50'}
let current
let checkedDay

function display(state, label, detail, url = '', sol = '') {
  byId('result').dataset.status = state
  byId('status').textContent = label
  byId('detail').textContent = detail
  byId('sol').hidden = !sol
  byId('sol').textContent = sol
  byId('source').hidden = !url
  amount.setAttribute('aria-invalid', String(state === 'input'))
  if (url) byId('source').href = url
  else byId('source').removeAttribute('href')
}

function preview() {
  if (!current) return
  if (current.day !== utcDay()) return check()
  const {snapshot, day, url} = current
  const currency = fiat.value
  try {
    const units = referenceAt(snapshot, day, currency, amount.value)
    display('ready', 'Merchant preview · ' + day + ' UTC',
      units.toLocaleString('en-US') + ' lamports. CoinGecko daily rate: ' +
      snapshot.prices[currency] + ' ' + currency + ' per SOL.', url, formatSol(units) + ' SOL')
  } catch (err) {
    display('input', 'Check the ' + currency + ' price', err.message)
  }
}

amount.oninput = () => {
  examples[fiat.value] = amount.value
  preview()
}
fiat.onchange = () => {
  amount.value = examples[fiat.value]
  preview()
}
fiat.value = 'VND'
amount.value = examples.VND

async function check() {
  if (byId('retry').disabled) return
  byId('retry').disabled = true
  current = undefined
  checkedDay = utcDay()
  display('checking', 'Checking today’s reference…', '')
  try {
    const r = await readReference(fetch)
    if (r.day !== utcDay()) throw Error('Day changed')
    if (r.state === 'pending') {
      display('pending', 'Daily file not found · ' + r.day + ' UTC',
        'Try Buyer with the saved codes now. Recheck later before using Merchant.')
    } else {
      current = r
      preview()
    }
  } catch {
    display('error', 'Reference unconfirmed', 'We could not verify today’s price. You can still test the two saved quotes in Buyer.')
  } finally {
    byId('retry').disabled = false
  }
}
byId('retry').onclick = check
function updateDay() {
  if (!document.hidden && checkedDay !== utcDay()) check()
}
document.addEventListener('visibilitychange', updateDay)
window.addEventListener('pageshow', updateDay)
setInterval(updateDay, 1000)
check()
