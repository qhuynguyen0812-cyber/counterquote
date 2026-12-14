'use strict'
const test = require('node:test')
const assert = require('node:assert/strict')
const {readFileSync} = require('node:fs')
const {join} = require('node:path')
const {webcrypto} = require('node:crypto')
const {check} = require('./seeker/archive.js')
const read = p => readFileSync(join(__dirname, p), 'utf8').replaceAll('\r\n', '\n')
const original = read('2026-12-13.txt')
const script = read('seeker/try.js')

test('page carries the recorded bytes with LF separators', () => {
  const line = script.match(/^const originalText = (.+)$/m)
  assert.equal(JSON.parse(line[1]), original)
})
for (const day of [11,12,13]) {
  const quote = read('2026-12-' + day + '.txt')
  test('Ed25519 matches the recorded quote from December ' + day, async () => {
    assert.equal(await check(quote, webcrypto.subtle), 'valid')
  })
}
for (const index of [3,4,5,6,7,8,9,10]) {
  const lines = original.split('\n')
  lines[index] = index === 3 ? 'Item Jasmine Tea' : lines[index] + '1'
  test('changing signed line ' + (index + 1) + ' invalidates the signature', async () => {
    assert.equal(await check(lines.join('\n'), webcrypto.subtle), 'invalid')
  })
}
test('a different, well-formed signature fails verification', async () => {
  assert.equal(await check(original.slice(0,-1) + 'u', webcrypto.subtle), 'invalid')
})
test('malformed or truncated records never get a verdict of valid', async () => {
  for (const s of [original + '\n', original.slice(0, -25), original.replace('Merchant 8','Merchant 0'),
    original.replace('Merchant 8','Merchant 18'), original.replace('Signature ', 'Signature 1'),
    original.replace('Signature ', 'Signature O'), original.replace('quote only','send'),
    original.replaceAll('\n','\r\n')]) assert.equal(await check(s, webcrypto.subtle),'malformed')
})
test('unsupported Web Crypto is distinguished from a forged signature', async () => {
  assert.equal(await check(original, null), 'unavailable')
  assert.equal(await check(original, {importKey: async () => {throw Error('unsupported')}}), 'unavailable')
})
