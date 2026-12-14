/* Verify the two bundled examples locally. No camera, wallet, or network. */
'use strict'
const Archive = (() => {
  const alphabet = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'
  function decode(value, size) {
    if (value.length < size || value.length > Math.ceil(size * 1.37)) throw Error('Wrong Base58 length')
    let n = 0n
    for (const char of value) {
      const digit = alphabet.indexOf(char)
      if (digit < 0) throw Error('Invalid Base58')
      n = n * 58n + BigInt(digit)
    }
    const result = new Uint8Array(size)
    let offset = size
    while (n && offset) {
      result[--offset] = Number(n & 255n)
      n >>= 8n
    }
    if (n || offset !== value.match(/^1*/)[0].length) throw Error('Wrong decoded size')
    return result
  }

  async function check(text, subtle = globalThis.crypto?.subtle) {
    const lines = text.split('\n')
    if (lines.length !== 12 || lines[0] !== 'Counterquote v1' ||
        lines[1] !== 'Price quote only. No payment authorization.') return 'malformed'
    const matchKey = /^Merchant (\S+)$/.exec(lines[2])
    const matchSig = /^Signature (\S+)$/.exec(lines[11])
    if (!matchKey || !matchSig) return 'malformed'
    let bytes, signature
    try {
      bytes = decode(matchKey[1], 32)
      signature = decode(matchSig[1], 64)
    } catch { return 'malformed' }
    if (!subtle) return 'unavailable'
    const message = new TextEncoder().encode(lines.slice(0, 11).join('\n'))
    try {
      const key = await subtle.importKey('raw', bytes, 'Ed25519', false, ['verify'])
      const ok = await subtle.verify('Ed25519', key, signature, message)
      return ok ? 'valid' : 'invalid'
    } catch { return 'unavailable' }
  }
  return {check}
})()
if (typeof module !== 'undefined') module.exports = Archive
