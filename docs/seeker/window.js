'use strict'
// Replay only the signed Jasmine fixture. The rate is a copy of the recorded
// CoinGecko point in backend/rates/2026-12-13.json, independent of QR text.
const ReceiptReplay = (() => {
  const saved = {
  "asset": "solana",
  "source": "CoinGecko",
  "day": "2026-12-13",
  "observedAt": 1797120000,
  "prices": {
    "USD": "57.094399506294025",
    "VND": "1489354.388336499"
  },
  "endpoint": "market_chart"
}
  const calculate = typeof module !== 'undefined' ? require('./reference.js').referenceAt : referenceAt
  function inspect(text, trust, age, snapshot = saved) {
    // Amounts and dates from an altered or unverified message stay untrusted.
    if (trust !== 'valid') return {state: 'unverified'}
    if (!Number.isSafeInteger(age) || age < -1 || age > 172800) throw Error('Outside replay range')
    const lines = text.split('\n')
    const issued = 1797120781
    const day = '2026-12-13'
    const count = calculate(snapshot, day, 'VND', '45000')
    const fields = ['Item Jasmine tea', 'Price VND 45000', 'UTC day ' + day,
      'SOL rate ' + snapshot.prices.VND, 'Observed ' + snapshot.observedAt,
      'Lamports ' + count, 'Issued ' + issued, 'Expires ' + (issued + 300)]
    if (lines.length !== 12 || fields.some((line, i) => line !== lines[3 + i])) {
      return {state: 'mismatch'}
    }
    const stamp = new Date((issued + age) * 1000).toISOString()
    const today = stamp.slice(0, 10)
    const previous = new Date((issued + age - 86400) * 1000).toISOString().slice(0, 10)
    return {state: 'matched', count, stamp, price: snapshot.prices.VND,
      inLookup: day === today || day === previous,
      time: age < 0 ? 'Before issue' : age >= 300 ? 'Expired' : 'Within 5 minutes'}
  }
  return {inspect, saved}
})()
if (typeof module !== 'undefined') module.exports = ReceiptReplay
