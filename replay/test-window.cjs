'use strict'
const test = require('node:test')
const assert = require('node:assert/strict')
const {readFileSync} = require('node:fs')
const {join} = require('node:path')
const {inspect,saved} = require('./seeker/window.js')
const {check} = require('./seeker/archive.js')
const read = name => readFileSync(join(__dirname, name),'utf8').replaceAll('\r\n','\n')
const original = read('2026-12-13.txt')
const snapshot = JSON.parse(read('../backend/rates/2026-12-13.json'))
test('the copy and the dated rate file agree on every field', () => assert.deepEqual(saved,snapshot))
test('check the real signature before replaying the amount', async () => {
  const state = await check(original)
  assert.equal(state,'valid')
  assert.equal(inspect(original,state,299).count,30214434n)
})
test('switching to the edited card removes the clock and the amount', async () => {
  const edit = original.replace('Jasmine tea','Jasmine Tea')
  const state = await check(edit)
  assert.equal(state,'invalid')
  assert.deepEqual(inspect(edit,state,1),{state:'unverified'})
})
for (const reason of ['checking','malformed','unavailable']) {
  test('no price during ' + reason, () => assert.deepEqual(inspect(original,reason,0),{state:'unverified'}))
}
for (const [age,time,lookup,stamp] of [
  [-1,'Before issue',true,'13T00:13:00'],
  [0,'Within 5 minutes',true,'13T00:13:01'],
  [299,'Within 5 minutes',true,'13T00:18:00'],
  [300,'Expired',true,'13T00:18:01'],
  [86400,'Expired',true,'14T00:13:01'],
  [172018,'Expired',true,'14T23:59:59'],
  [172019,'Expired',false,'15T00:00:00'],
  [172800,'Expired',false,'15T00:13:01']
]) {
  test('signed quote at offset ' + age, () => {
    const result = inspect(original,'valid',age)
    assert.equal(result.state,'matched')
    assert.equal(result.stamp,'2026-12-' + stamp + '.000Z')
    assert.equal(result.inLookup,lookup)
    assert.equal(result.time,time)
  })
}
test('changing a recorded rate by less than a lamport still breaks the match', () => {
  const other = structuredClone(snapshot)
  other.prices.VND += '1'
  assert.equal(inspect(original,'valid',0,other).state,'mismatch')
})
test('amount and validity fields must match the sample', () => {
  for (const token of ['Jasmine tea','45000','1797120000','30214434','1797120781','1797121081']) {
    assert.equal(inspect(original.replace(token,token+'1'),'valid',0).state,'mismatch')
  }
})
test('reject an unknown age or invalid date rather than displaying a stale result', () => {
  for (const age of [NaN,1.1,-2,172801]) assert.throws(() => inspect(original,'valid',age))
  assert.throws(() => inspect(original,'valid',0,{ ...snapshot, day:'2026-12-14' }))
})
