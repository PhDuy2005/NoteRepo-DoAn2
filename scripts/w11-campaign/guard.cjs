'use strict';

const http = require('node:http');
const { isIPv4 } = require('node:net');
const { randomUUID } = require('node:crypto');
const { ResourceMonitor, LIMITS } = require('./resources.cjs');

const PATH = '/v1/chat/completions';
const COMPUTE_MS = 55_000;
const STRATEGY_CAPS = Object.freeze({ E0: 0, E1: 4, E2: 12, E3: 20, E4: 20 });
const PHASE_CAPS = new Map([
  ['T06-OPENAI', 300], ['T06-OLLAMA', 300], ['T07-PRODUCT', 1344],
]);
const CAMPAIGN_CAP = 1944;
const MAX_BODY = 1024 * 1024;
const IDENTIFIER = /^[a-zA-Z0-9_-]{1,80}$/;
const DISPATCH_ID = /^[0-9a-f-]{36}$/;

function capped(value, ceiling) {
  if (!Number.isInteger(value) || value < 0 || value > ceiling) {
    throw new RangeError('Invalid dispatch cap');
  }
  return value;
}

class CampaignGuard {
  #manifest;
  #phases;
  #attempts;
  #phase = -1;
  #campaignCount = 0;
  #seen = new Set();
  #stopped = null;
  #stopSnapshot = null;
  #resources;
  #audit;
  #clock;
  #readCampaignCount;
  #sequence;
  #nextAttempt = 0;
  #activeAttempt;
  #pending = new Set();

  constructor({ campaign, cap, model, phases, attempts, resources, dispatchOnly = false, sequential = false },
    { audit = () => {}, clock = Date.now, readCampaignCount = count => count } = {}) {
    if (typeof campaign !== 'string' || !IDENTIFIER.test(campaign) || typeof model !== 'string' || !model) {
      throw new TypeError('Invalid campaign identity or model');
    }
    if (!resources && !dispatchOnly) throw new TypeError('Missing monitored resource limits');
    this.#resources = resources && new ResourceMonitor(resources, phases);
    this.#audit = audit;
    this.#clock = clock;
    this.#readCampaignCount = readCampaignCount;
    this.#manifest = Object.freeze({ campaign, cap: capped(cap, CAMPAIGN_CAP), model });
    this.#phases = new Map(phases.map(({ id, cap: phaseCap }, index) => {
      if (!PHASE_CAPS.has(id)) throw new TypeError('Unknown campaign phase');
      return [id, { index, cap: capped(phaseCap, PHASE_CAPS.get(id)), count: 0 }];
    }));
    this.#attempts = new Map(attempts.map(({
      id, phase, strategy, cap: attemptCap, deadline, expectedProbeStatus, expectedTerminal,
    }) => {
      if (typeof id !== 'string' || !IDENTIFIER.test(id) || !this.#phases.has(phase)
        || !Object.hasOwn(STRATEGY_CAPS, strategy)
        || (sequential ? deadline !== undefined : !Number.isSafeInteger(deadline))
        || (sequential && !['SUCCESS', 'FALLBACK'].includes(expectedTerminal))
        || (expectedProbeStatus !== undefined && (!Number.isInteger(expectedProbeStatus)
          || expectedProbeStatus < 300 || expectedProbeStatus > 599))) {
        throw new TypeError('Invalid attempt binding');
      }
      return [id, { phase, cap: capped(attemptCap, STRATEGY_CAPS[strategy]), deadline,
        count: 0, outcome: null, expectedProbeStatus, expectedTerminal }];
    }));
    if (this.#phases.size === 0 || this.#phases.size !== phases.length
      || this.#attempts.size !== attempts.length) throw new TypeError('Invalid campaign manifest');
    if (sequential) {
      if (!resources || this.#phases.size !== 1 || attempts.length === 0) {
        throw new TypeError('Sequential admission requires one monitored phase with attempts');
      }
      this.#sequence = [...this.#attempts.keys()];
    }
  }

  openPhase(id) {
    if (this.#stopped || this.#phases.get(id)?.index !== this.#phase + 1) {
      throw new Error('Campaign phase is unavailable');
    }
    const blocked = this.#resources?.open(id);
    if (blocked) {
      this.stop(blocked);
      throw new Error(blocked);
    }
    this.#record('phase', { phase: id });
    this.#phase += 1;
  }

  openAttempt(id, acceptedAt) {
    if (!Number.isSafeInteger(acceptedAt)) throw new TypeError('Invalid acceptedAt');
    const deadline = acceptedAt + COMPUTE_MS;
    const now = this.#clock();
    if (this.#stopped || !this.#sequence || !this.#attempts.has(id)
      || this.#activeAttempt !== undefined || this.#pending.size
      || this.#sequence[this.#nextAttempt] !== id || this.#phase !== 0
      || !Number.isSafeInteger(deadline) || acceptedAt > now || deadline <= now) {
      throw new Error('Sequential attempt is unavailable');
    }
    this.#record('attempt-open', { attempt: id, acceptedAt, deadline });
    this.#attempts.get(id).deadline = deadline;
    this.#activeAttempt = id;
  }

  stop(reason) {
    if (this.#stopped) return;
    this.#stopped = reason;
    this.#stopSnapshot = {
      at: this.#clock(), reason, dispatches: this.#campaignCount, resources: this.#resources?.snapshot(),
    };
    try {
      this.#audit({ event: 'stop', ...this.#stopSnapshot });
    } catch {
      // A failed audit sink cannot reopen the gate.
    }
  }

  #record(event, fields) {
    try {
      this.#audit({ event, at: this.#clock(), ...fields });
    } catch (error) {
      this.stop('TRACE_FAILURE');
      throw error;
    }
  }

  #checkCounters() {
    const sum = rows => [...rows.values()].reduce((total, row) => {
      if (!Number.isSafeInteger(row.count) || row.count < 0 || row.count > row.cap) {
        throw new Error('Invalid dispatch counter');
      }
      return total + row.count;
    }, 0);
    try {
      const count = this.#readCampaignCount(this.#campaignCount);
      if (count !== this.#seen.size || count !== sum(this.#phases) || count !== sum(this.#attempts)) {
        throw new Error('Inconsistent dispatch counters');
      }
    } catch (error) {
      this.stop('COUNTER_FAILURE');
      throw error;
    }
  }

  admit({ campaign, phase, attempt, id, model, upstream }, cancelled, send) {
    // Node's event loop serializes this block, including the one-shot handoff.
    // No await or previously granted request can intervene between debit and send.
    if (cancelled()) return 'CANCELLED';
    if (campaign !== this.#manifest.campaign) return 'CAMPAIGN_MISMATCH';
    if (this.#seen.has(id)) {
      this.stop('DUPLICATE_DISPATCH');
      return 'DUPLICATE_DISPATCH';
    }
    if (this.#stopped) return 'CAMPAIGN_STOPPED';
    const binding = this.#attempts.get(attempt);
    const stage = this.#phases.get(phase);
    if (!binding || binding.phase !== phase || stage.index !== this.#phase) return 'ATTEMPT_NOT_OPEN';
    if (this.#sequence && attempt !== this.#activeAttempt) return 'ATTEMPT_NOT_OPEN';
    const route = this.#resources?.route(phase);
    if (route && (upstream.host !== route.host || upstream.port !== route.port)) {
      this.stop('ROUTE_MISMATCH');
      return 'ROUTE_MISMATCH';
    }
    if (model !== (route?.model ?? this.#manifest.model)) {
      this.stop('MODEL_MISMATCH');
      return 'MODEL_MISMATCH';
    }
    if (this.#clock() >= binding.deadline) return 'DEADLINE';
    this.#checkCounters();
    if (this.#campaignCount >= this.#manifest.cap) return 'CAMPAIGN_CAP';
    if (stage.count >= stage.cap) return 'PHASE_CAP';
    if (binding.count >= binding.cap) return 'ATTEMPT_CAP';

    this.#record('admission', { id, attempt, phase, nextCount: this.#campaignCount + 1 });
    this.#seen.add(id);
    this.#campaignCount += 1;
    stage.count += 1;
    binding.count += 1;
    this.#resources?.dispatched(id, phase);
    if (this.#sequence) this.#pending.add(id);
    send(binding.deadline);
    return null;
  }

  observe(id, payload, { attempt, status } = {}) {
    if (!this.#resources) return;
    const reason = this.#resources.complete(id, payload);
    this.#pending.delete(id);
    if (reason) this.stop(reason);
    const expectedStatus = this.#attempts.get(attempt)?.expectedProbeStatus;
    const unexpected = (status !== undefined && (status < 200 || status >= 300) && status !== expectedStatus)
      || (payload?.error != null && (status === undefined || status !== expectedStatus));
    if (unexpected) this.stop('UNEXPECTED_PROVIDER_ERROR');
    this.#record('completion', {
      id, reason: unexpected ? 'UNEXPECTED_PROVIDER_ERROR' : reason, status, usage: this.#resources.usage(id),
    });
  }

  bill(id, account, picoUsd) {
    if (!this.#resources) throw new Error('Resource monitoring is unavailable');
    try {
      const reason = this.#resources.bill(id, account, picoUsd);
      if (reason) this.stop(reason);
      this.#record('billing', { id, reason, picoUsd });
    } catch (error) {
      this.stop('BILLING_FAILURE');
      throw error;
    }
  }

  recordOutcome(attempt, outcome) {
    const binding = this.#attempts.get(attempt);
    if (!binding || binding.outcome !== null || typeof outcome !== 'string' || !outcome
      || (this.#sequence && (attempt !== this.#activeAttempt || this.#pending.size !== 0))) {
      throw new Error('Invalid attempt outcome');
    }
    binding.outcome = outcome;
    this.#record('outcome', { attempt, outcome });
    if (this.#sequence) {
      this.#activeAttempt = undefined;
      this.#nextAttempt += 1;
      if (outcome !== binding.expectedTerminal) this.stop('CANARY_OUTCOME_MISMATCH');
    }
  }

  resourceReport() {
    if (!this.#resources) throw new Error('Resource monitoring is unavailable');
    return {
      stop: this.#stopSnapshot && structuredClone(this.#stopSnapshot),
      current: this.#resources.snapshot(),
      outcomes: Object.fromEntries([...this.#attempts].map(([id, row]) =>
        [id, row.outcome ?? (row.count > 0 ? 'OUTCOME UNKNOWN' : 'NOT RUN')])),
    };
  }

  snapshot() {
    const counts = entries => Object.fromEntries([...entries].map(([id, value]) => [id, value.count]));
    return {
      campaign: this.#campaignCount,
      phases: counts(this.#phases),
      attempts: counts(this.#attempts),
      stopped: this.#stopped,
    };
  }
}

function oneShot(endpoint, headers, body, timeout, signal) {
  // A fresh HTTP/1.1 connection, literal IP, and no SDK, pool, redirect,
  // authentication, retry, or environment proxy handling on either hop.
  return new Promise((resolve, reject) => {
    const call = http.request({
      ...endpoint,
      path: PATH,
      method: 'POST',
      agent: false,
      headers: { ...headers, 'content-type': 'application/json', 'content-length': body.length },
      signal,
    }, async response => {
      try {
        resolve({ status: response.statusCode, body: await readBody(response) });
      } catch (error) {
        reject(error);
      }
    });
    const timer = setTimeout(() => call.destroy(new Error('HTTP deadline')), timeout);
    call.once('close', () => clearTimeout(timer));
    call.once('error', reject);
    call.end(body);
  });
}

async function readBody(stream) {
  const chunks = [];
  let size = 0;
  for await (const chunk of stream) {
    size += chunk.length;
    if (size > MAX_BODY) throw new RangeError('HTTP body too large');
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

function reply(response, status, body) {
  if (response.destroyed) return;
  response.writeHead(status, { 'content-type': 'application/json', 'content-length': body.length });
  response.end(body);
}

function reject(response, status, reason) {
  reply(response, status, Buffer.from(JSON.stringify({ reason })));
}

function createCampaignProxy(guard, upstreamPort, { beforeAdmission = async () => {},
  afterObservation = async () => {}, upstreamBearerToken } = {}) {
  const upstream = { host: '127.0.0.1', port: capped(upstreamPort, 65535) };
  if (upstream.port === 0) throw new RangeError('Invalid upstream port');
  const upstreamHeaders = {};
  if (upstreamBearerToken !== undefined) {
    if (typeof upstreamBearerToken !== 'string' || !/^[A-Za-z0-9._~+\/-]+=*(?![\s\S])/.test(upstreamBearerToken)) {
      throw new TypeError('Invalid gateway bearer token');
    }
    upstreamHeaders.authorization = 'Bearer ' + upstreamBearerToken;
  }
  return http.createServer({ headersTimeout: 5000, requestTimeout: 5000 }, async (request, response) => {
    if (request.method !== 'POST' || request.url !== PATH) return reject(response, 404, 'ROUTE');
    const { 'x-campaign': campaign, 'x-phase': phase, 'x-attempt': attempt,
      'x-dispatch-id': id } = request.headers;
    if (![campaign, phase, attempt].every(value => typeof value === 'string' && IDENTIFIER.test(value))
      || typeof id !== 'string' || !DISPATCH_ID.test(id)) return reject(response, 400, 'IDENTITY');
    let body;
    let model;
    try {
      body = await readBody(request);
      model = JSON.parse(body).model;
    } catch {
      return reject(response, 400, 'BODY');
    }

    const controller = new AbortController();
    response.once('close', () => controller.abort());
    try {
      await beforeAdmission(controller.signal);
      let result;
      const denial = guard.admit({ campaign, phase, attempt, id, model, upstream },
        () => response.destroyed || request.socket.destroyed || controller.signal.aborted,
        deadline => {
          result = oneShot(upstream, { ...upstreamHeaders, 'x-dispatch-id': id }, body,
            Math.max(1, deadline - Date.now()), controller.signal);
        });
      if (denial) return reject(response, 409, denial);
      const upstreamResponse = await result.catch(() => null);
      let payload;
      if (upstreamResponse) {
        try {
          payload = JSON.parse(upstreamResponse.body);
        } catch {
          // The monitor records unknown usage for a non-JSON completion.
        }
      }
      guard.observe(id, payload, { attempt, status: upstreamResponse?.status });
      if (!upstreamResponse) {
        reject(response, 502, 'UPSTREAM_FAILURE');
        return;
      }
      await afterObservation(controller.signal);
      // Relay the status/body only. Do not relay Location, Retry-After or auth challenges.
      reply(response, upstreamResponse.status, upstreamResponse.body);
    } catch {
      guard.stop('GUARD_FAILURE');
      reject(response, 500, 'GUARD_FAILURE');
    }
  });
}

function createCaller({ host, port, campaign, phase, attempt, deadline }) {
  if (!isIPv4(host) || !capped(port, 65535)) throw new TypeError('Invalid proxy address');
  const endpoint = { host, port };
  return payload => {
    // Allocate at logical turn creation. Any accidental retransmission of
    // this turn retains the ID; a new repair or child creates a new turn.
    const id = randomUUID();
    const body = Buffer.from(JSON.stringify(payload));
    const headers = { 'x-campaign': campaign, 'x-phase': phase, 'x-attempt': attempt, 'x-dispatch-id': id };
    return Object.freeze({
      id,
      send(signal) {
        const remaining = deadline - Date.now();
        if (remaining <= 0) return Promise.reject(new Error('HTTP deadline'));
        return oneShot(endpoint, headers, body, remaining, signal);
      },
    });
  };
}

module.exports = { CampaignGuard, createCampaignProxy, createCaller, PATH, STRATEGY_CAPS, PHASE_CAPS, CAMPAIGN_CAP,
  LIMITS, COMPUTE_MS };
