import assert from 'node:assert/strict';
import test from 'node:test';

import { applyEmoji, emojiQueryAt, searchEmojis } from '../js/emoji.js';

test('buscar emoji por nombre ignora acentos y mayúsculas', () => {
  assert.equal(searchEmojis('fuego')[0].emoji, '🔥');
  assert.equal(searchEmojis('FUEGO')[0].emoji, '🔥');
  assert.equal(searchEmojis('corazon')[0].emoji, '❤️');
  assert.equal(searchEmojis('pizza')[0].emoji, '🍕');
  assert.deepEqual(searchEmojis(''), []);
  assert.deepEqual(searchEmojis('zzzz'), []);
});

test('detecta el token después de dos puntos sin romper el texto normal', () => {
  assert.deepEqual(emojiQueryAt('Comprar :fue', 12), { query: 'fue', start: 8, end: 12 });
  assert.equal(emojiQueryAt('Comprar :fue', 8), null);
  assert.equal(emojiQueryAt('12:30', 5), null);
  assert.equal(emojiQueryAt('http://hola', 12), null);
  assert.equal(emojiQueryAt(': fuego', 7), null);
  assert.deepEqual(emojiQueryAt(':smile', 6), { query: 'smile', start: 0, end: 6 });
});

test('aplicar el emoji reemplaza solo el token y deja el cursor después', () => {
  const token = emojiQueryAt('Comprar :fue', 12);
  const result = applyEmoji('Comprar :fue y pan', token, '🔥');
  assert.equal(result.value, 'Comprar 🔥 y pan');
  assert.equal(result.caret, 10);
  assert.deepEqual(applyEmoji('texto', null, '🔥'), { value: 'texto', caret: 5 });
});
