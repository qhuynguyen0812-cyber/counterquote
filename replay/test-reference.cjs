// Run node --test replay/test-reference.cjs. No network access required.
const {test} = require('node:test')
const assert = require('node:assert/strict')
const {referenceAt, readReference, formatSol} = require('./seeker/reference.js')
const ref = require('../backend/rates/2026-12-13.json')
const day = () => ref.day
for (const [date, price] of [['2026-12-11', 29877289n], ['2026-12-12', 30109201n], ['2026-12-13', 30214434n]]) {
  test(date + ' matches the lamports signed on Android', () => {
    assert.equal(referenceAt(require('../backend/rates/' + date + '.json'), date), price)
  })
}
const rated = VND => ({...ref, prices: {...ref.prices, VND}})
test('round once, with exact ties up', () => {
  assert.equal(referenceAt(rated('2000000000000'), day()), 23n)
  assert.equal(referenceAt(rated('2000000000000.0000000001'), day()), 22n)
})
for (const [reason, delta] of Object.entries({
  currency: {prices: {VND: '1'}}, source: {source: 'other'}, asset: {asset: 'other'},
  wrongDay: {day: '2026-12-11'}, time: {observedAt: ref.observedAt + 1},
  zero: rated('0'), negative: rated('-1'), exponent: rated('1e6'), numeric: rated(1),
  precision: rated('123456789.1234567890123456'), scale: rated('0.0000000000000000001'),
  tooSmall: rated('999999999999999999'), tooLarge: rated('0.000000000000000001')
})) test('refuse ' + reason, () => assert.throws(() => referenceAt({...ref, ...delta}, day())))
test('fetch exactly the correct public daily file without credentials', async () => {
  const got = await readReference(async (url, options) => {
    assert.equal(url, 'https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/main/backend/rates/2026-12-13.json')
    assert.equal(options.credentials, 'omit')
    assert.equal(options.redirect, 'error')
    return {status: 200, json: async () => ref}
  }, day)
  assert.equal(got.amount, 30214434n)
})
test('404 is pending and never falls back to the previous rate', async () => {
  let n = 0
  assert.deepEqual(await readReference(async () => { n++; return {status: 404} }, day),
    {state: 'pending', day: day()})
  assert.equal(n, 1)
})
test('503 is not evidence of a missing file', async () => {
  await assert.rejects(readReference(async () => ({status: 503}), day))
})
test('do not show a stale success over UTC midnight', async () => {
  let n = 0
  await assert.rejects(readReference(async () => ({status: 200, json: async () => ref}),
    () => n++ ? '2026-12-14' : day()), /UTC day changed/)
})

const daily = require('../backend/rates/2026-12-14.json')
const price = (currency, value) => referenceAt(daily, daily.day, currency, value)
test('compare the number shown by Android in both supported currencies', () => {
  assert.equal(formatSol(price('VND', '45000')), '0.030039016')
  assert.equal(formatSol(price('USD', '2.50')), '0.043532914')
  assert.equal(price('VND', '45000.00'), price('VND', '45000'))
  assert.equal(price('USD', '2.50'), price('USD', '02.5'))
  assert.equal(price('USD', '0.01'), 174132n)
})
test('format SOL without dropping lamports above the Number precision limit', () => {
  assert.equal(formatSol(price('USD', '1000000000')), '17413165.622503149')
  assert.equal(formatSol(1n), '0.000000001')
  assert.equal(formatSol(1000000000n), '1')
  assert.equal(formatSol(12340000000n), '12.34')
})
test('use the selected price and round half a lamport up once', () => {
  const at = USD => referenceAt({...ref, prices: {...ref.prices, USD}}, day(), 'USD', '0.01')
  assert.equal(at('4000000'), 3n)
  assert.equal(at('4000000.0000000000000001'), 2n)
  assert.throws(() => at('20000001'), /out of range/)
})
test('honor Merchant currency, price limit and whole dong rules', () => {
  assert.throws(() => price('GBP', '1'))
  assert.throws(() => price('VND', '1.01'), /whole/)
  assert.throws(() => price('VND', '0.50'), /whole/)
  for (const value of ['', '0', '0.00', '-1', '1e4', ' 12', '1.', '.5', '10,50',
    '45,000', '4.123', '1000000000.01', '1000000001', '00000000001', 23, null]) {
    assert.throws(() => price('USD', value), String(value))
  }
})
test('reusing the downloaded snapshot does not send input or change the daily price', async () => {
  let calls = 0
  const ref = await readReference(async url => {
    calls++
    assert.ok(url.endsWith('/2026-12-14.json'))
    return {status: 200, json: async () => daily}
  }, () => daily.day)
  assert.equal(referenceAt(ref.snapshot, ref.day, 'USD', '1.23'), 21418194n)
  assert.equal(referenceAt(ref.snapshot, ref.day, 'VND', '45000'), ref.amount)
  assert.equal(calls, 1)
})
