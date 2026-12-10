import assert from 'node:assert/strict';

import { buildElykiaTestReceipt, formatFcfa } from '../src/app/core/printer/elykia-test-receipt.ts';

const operations = buildElykiaTestReceipt(new Date('2026-12-10T07:14:00Z'));
const text = operations
  .filter((operation) => operation.type === 'text')
  .map((operation) => operation.text)
  .join('\n');

assert.match(text, /AMENOUVEVE-YAVEH/);
assert.match(text, /Elykia/);
assert.match(text, /Lomé — Togo/);
assert.match(text, /Reçu test/);
assert.match(text, /2026/);
assert.match(text, /À bientôt/);

const tables = operations.filter((operation) => operation.type === 'table');
const cells = tables.flatMap((operation) => operation.columns).join(' | ');
assert.ok(cells.includes(`Riz 25 kg`));
assert.ok(cells.includes(`${formatFcfa(18_500)} F`));
assert.ok(cells.includes(`${formatFcfa(7_250)} F`));
assert.ok(cells.includes(`${formatFcfa(1_000)} F`));
assert.ok(cells.includes(`${formatFcfa(26_750)} FCFA`));
assert.equal(formatFcfa(18_500).includes('\u202f'), false);
assert.equal(formatFcfa(18_500).includes('\u00a0'), false);

console.log(`elykia test receipt ok (${operations.length} operations)`);
