const assert = require('node:assert/strict');

// Supports both the Fetch Response and Playwright APIResponse interfaces.
async function readEnvelope(response) {
  const status = typeof response.status === 'function' ? response.status() : response.status;
  if (status === 204) {
    assert.equal(await response.text(), '', '204 response body must be empty');
    return null;
  }
  const envelope = await response.json();
  assert.ok(envelope && typeof envelope === 'object' && !Array.isArray(envelope), 'response must use a JSON envelope');
  for (const field of ['statusCode', 'error', 'message', 'data']) {
    assert.ok(Object.hasOwn(envelope, field), `envelope must include ${field}`);
  }
  assert.equal(envelope.statusCode, status, 'envelope statusCode must match HTTP status');
  assert.equal(typeof envelope.message, 'string', 'envelope message must be a string');
  if (status >= 200 && status < 300) {
    assert.equal(envelope.error, null, 'successful envelope error must be null');
  } else {
    assert.equal(envelope.data, null, 'error envelope data must be null');
    assert.ok(envelope.error && typeof envelope.error === 'object', 'error envelope must include error details');
    assert.equal(typeof envelope.error.code, 'string', 'error code must be a string');
  }
  return envelope;
}

module.exports = { readEnvelope };
