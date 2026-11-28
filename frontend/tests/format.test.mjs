import test from 'node:test';
import assert from 'node:assert/strict';
import { businessDate, inr, normalizeCommand, toPaise, upsertOperations } from '../src/format.mjs';

test('formats paise without inventing values',()=>{
  assert.equal(inr(30000),'₹300');
  assert.equal(inr(5000),'₹50');
  assert.equal(inr(120050),'₹1,200.50');
  assert.equal(inr(null),'—');
});
test('reads an exact currency amount and rejects invalid quantities',()=>{
  assert.equal(toPaise('₹1,200.50'),120050);
  assert.equal(toPaise('0.01'),1);
  for (const invalid of ['', '-2', '0', '1.001', 'NaN', '1e3', '1000000.01']) assert.equal(toPaise(invalid),undefined);
});
test('formats dates in Kolkata and normalizes spoken confirmations',()=>{
  assert.equal(businessDate('2026-11-30T20:30:00Z'),'1 Dec');
  assert.equal(normalizeCommand(' YES! '),'yes');
  assert.equal(normalizeCommand('हाँ।'),'हाँ');
});
test('replaces a confirmed operation without appending a duplicate',()=>{
  assert.deepEqual(upsertOperations([{id:'a',version:1},{id:'b',version:1}],[{id:'a',version:2}]),
    [{id:'a',version:2},{id:'b',version:1}]);
});
