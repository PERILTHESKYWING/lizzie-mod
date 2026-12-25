import assert from 'node:assert/strict';
import test from 'node:test';
import { kind } from '../web/js/install.js';

const iphone = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko)';

test('every browser gets the steps it has', () => {
  assert.equal(kind({ userAgent: `${iphone} Version/26.0 Mobile/15E148 Safari/604.1` }), 'safari');
  assert.equal(kind({ userAgent: `${iphone} CriOS/143.0.7499.38 Mobile/15E148 Safari/604.1` }), 'chrome');
  /* a page inside another app */
  assert.equal(kind({ userAgent: `${iphone} Mobile/15E148` }), 'other');
  assert.equal(kind({ userAgent: 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36' }), 'android');
  const mac = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';
  assert.equal(kind({ userAgent: mac, maxTouchPoints: 5 }), 'safari');
  assert.equal(kind({ userAgent: mac, maxTouchPoints: 0 }), 'computer');
});
