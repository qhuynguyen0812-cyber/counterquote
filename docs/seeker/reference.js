/* A read-only smoke check of the reference used by the Android release. */
'use strict'
function referenceAt(data, day) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day) || data?.asset !== 'solana' ||
      data.source !== 'CoinGecko' || data.day !== day ||
      data.observedAt !== Date.parse(day + 'T00:00:00Z') / 1000 ||
      new Date(data.observedAt * 1000).toISOString().slice(0, 10) !== day) {
    throw Error('Wrong reference date or asset')
  }
  function parse(rate) {
    if (typeof rate !== 'string' || !/^(?:0|[1-9]\d{0,17})(?:\.\d{1,18})?$/.test(rate)) {
      throw Error('Unexpected price format')
    }
    const [whole, fraction = ''] = rate.split('.')
    const digits = (whole + fraction).replace(/^0+/, '')
    if (!digits || digits.length > 24) throw Error('Price out of range')
    return [BigInt(digits), 10n ** BigInt(fraction.length)]
  }
  const [price, unit] = parse(data.prices?.VND)
  parse(data.prices?.USD)
  const amount = 45000n * 1000000000n * unit
  const due = (2n * amount + price) / (2n * price)
  if (due < 1n || due > 9223372036854775807n) throw Error('Amount out of range')
  return due
}

const utcDay = () => new Date().toISOString().slice(0, 10)
async function readReference(get, clock = utcDay) {
  const day = clock()
  const url = 'https://raw.githubusercontent.com/qhuynguyen0812-cyber/counterquote/main/backend/rates/' + day + '.json'
  const res = await get(url, {redirect: 'error', cache: 'no-store', credentials: 'omit',
    headers: {Accept: 'application/json'}, signal: AbortSignal.timeout(10000)})
  if (res.status === 404) return {state: 'pending', day}
  if (res.status !== 200) throw Error('Could not check the daily file')
  const snapshot = await res.json()
  const amount = referenceAt(snapshot, day)
  if (clock() !== day) throw Error('UTC day changed during check')
  return {state: 'ready', day, amount, url, price: snapshot.prices.VND}
}

if (typeof module !== 'undefined') module.exports = {referenceAt, readReference}
