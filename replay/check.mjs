// Independent replay of three historical VND quotes. Node 20+ with no packages.
import assert from 'node:assert/strict'
import { createPublicKey, verify } from 'node:crypto'
import { readFileSync } from 'node:fs'

const read = path => readFileSync(new URL(path, import.meta.url), 'utf8')
const alphabet = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'

function base58(text, size) {
  let value = 0n
  for (const digit of text) {
    const index = alphabet.indexOf(digit)
    assert.ok(index >= 0, 'Invalid Base58 character')
    value = value * 58n + BigInt(index)
  }
  const bytes = []
  while (value > 0n) {
    bytes.push(Number(value & 255n))
    value >>= 8n
  }
  const zeros = text.match(/^1*/)[0].length
  assert.equal(bytes.length + zeros, size, 'Wrong decoded length')
  return Buffer.concat([Buffer.alloc(zeros), Buffer.from(bytes.reverse())])
}

function replay(day, item, expectedLamports) {
  // Windows checkouts may store the line separators as CRLF.
  const lines = read('./' + day + '.txt').replaceAll('\r\n', '\n').split('\n')
  assert.equal(lines.length, 12)
  const field = (i, prefix) => {
    assert.ok(lines[i].startsWith(prefix), 'Missing ' + prefix)
    return lines[i].slice(prefix.length)
  }
  const pub = base58(field(2, 'Merchant '), 32)
  const key = createPublicKey({
    format: 'der', type: 'spki',
    key: Buffer.concat([Buffer.from('302a300506032b6570032100', 'hex'), pub])
  })
  const signature = base58(field(11, 'Signature '), 64)
  const message = lines.slice(0, 11).join('\n')
  const signed = text => verify(null, Buffer.from(text), key, signature)
  assert.ok(signed(message), 'Signature check failed')
  assert.equal(lines[0], 'Counterquote v1')
  assert.equal(lines[1], 'Price quote only. No payment authorization.')
  assert.equal(field(3, 'Item '), item)
  assert.equal(field(4, 'Price VND '), '45000')
  assert.equal(field(5, 'UTC day '), day)

  const ref = JSON.parse(read('../backend/rates/' + day + '.json'))
  assert.equal(ref.source, 'CoinGecko')
  assert.equal(ref.asset, 'solana')
  assert.equal(ref.day, day)
  assert.equal(ref.observedAt, Date.parse(day + 'T00:00:00Z') / 1000)
  assert.equal(field(7, 'Observed '), String(ref.observedAt))
  const rate = field(6, 'SOL rate ')
  assert.equal(rate, ref.prices.VND)
  assert.match(rate, /^[0-9]+(\.[0-9]+)?$/)
  const [whole, fraction = ''] = rate.split('.')
  const denominator = BigInt(whole + fraction)
  const numerator = 45000n * 1000000000n * 10n ** BigInt(fraction.length)
  // Nearest lamport with a half-lamport rounded up. No floating-point prices.
  const lamports = (2n * numerator + denominator) / (2n * denominator)
  assert.equal(lamports, expectedLamports)
  assert.equal(field(8, 'Lamports '), String(lamports))
  const issued = Number(field(9, 'Issued '))
  const expires = Number(field(10, 'Expires '))
  assert.ok(Number.isSafeInteger(issued))
  assert.equal(new Date(issued * 1000).toISOString().slice(0, 10), day)
  assert.equal(expires, issued + 300)
  if (item === 'Jasmine tea') {
    const edited = message.replace('Item Jasmine tea\n', 'Item Jasmine Tea\n')
    assert.notEqual(edited, message)
    assert.equal(signed(edited), false, 'The edited QR must fail verification')
    console.log('Jasmine tea → Jasmine Tea | single-letter edit rejected')
  }
  for (const line of [3, 4, 6, 8, 10]) {
    assert.equal(signed(message.replace(lines[line], lines[line] + '1')), false)
  }
  console.log(day, item, String(lamports), 'lamports | signature and daily rate match | 5 edits rejected | expired at', new Date(expires * 1000).toISOString())
}

replay('2026-12-11', 'Coffee at the counter', 29877289n)
replay('2026-12-12', 'Lotus tea', 30109201n)
replay('2026-12-13', 'Jasmine tea', 30214434n)
