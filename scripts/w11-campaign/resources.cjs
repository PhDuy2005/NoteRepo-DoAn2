'use strict';

// USD accounting uses integer pico-USD. A rate of one micro-USD per
// million tokens is one pico-USD per token.
const USD = 1_000_000_000_000n;
const LIMITS = Object.freeze({
  campaign: [15_000_000, 100n * USD],
  'T06-OPENAI': [1_500_000, 10n * USD],
  'T06-OLLAMA': [1_500_000, 0n],
  'T07-PRODUCT': [12_000_000, 90n * USD],
});

function unsigned(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function money(value) {
  if (typeof value !== 'string' || !/^\d{1,30}$/.test(value)) throw new TypeError('Invalid pico-USD amount');
  return BigInt(value);
}

function totals(id, { tokenLimit, costLimitPicoUsd }) {
  const [maxTokens, maxCost] = LIMITS[id];
  const cost = money(costLimitPicoUsd);
  if (!unsigned(tokenLimit) || tokenLimit === 0 || tokenLimit > maxTokens
    || cost > maxCost || (maxCost > 0n && cost === 0n)) throw new RangeError('Invalid resource threshold');
  return { id, input: 0n, output: 0n, estimated: 0n, billed: 0n, cost: 0n,
    tokenLimit: BigInt(tokenLimit), costLimit: cost };
}

function usableCard(route, phase) {
  const card = route.rateCard;
  return card && card.account === route.account && card.route === route.id && card.model === route.model
    && (card.basis === 'OWNER_ESTIMATE' ? phase === 'T06-OPENAI'
      && unsigned(card.cachedInputMicroUsdPerMillion) && unsigned(card.cacheWrite30mMicroUsdPerMillion)
      && unsigned(card.cacheWrite12hMicroUsdPerMillion) : card.allFeesIncluded === true)
    && unsigned(card.inputMicroUsdPerMillion)
    && unsigned(card.outputMicroUsdPerMillion) && typeof card.fixedFeePicoUsd === 'string'
    && /^\d{1,30}$/.test(card.fixedFeePicoUsd);
}

function usageRecord(usage, ownerEstimate) {
  const record = { input: usage.prompt_tokens, output: usage.completion_tokens };
  if (!ownerEstimate) return record;
  const nestedRead = usage.prompt_tokens_details?.cached_tokens;
  const read = usage.cached_tokens ?? nestedRead;
  const write = usage.cache_creation_input_tokens;
  if ((read !== undefined && !unsigned(read)) || (write !== undefined && !unsigned(write))
    || (usage.cached_tokens !== undefined && nestedRead !== undefined && usage.cached_tokens !== nestedRead)
    || (read ?? 0) + (write ?? 0) > record.input) return null;
  return { ...record, cachedInput: read ?? null, cacheWrite: write ?? null };
}

function estimateCost(card, usage, ownerEstimate) {
  let inputCost = BigInt(usage.input) * BigInt(card.inputMicroUsdPerMillion);
  if (ownerEstimate) {
    const read = usage.cachedInput ?? 0;
    const write = usage.cacheWrite ?? 0;
    const writeRate = Math.max(card.cacheWrite30mMicroUsdPerMillion, card.cacheWrite12hMicroUsdPerMillion);
    const remainingRate = usage.cacheWrite === null
      ? Math.max(card.inputMicroUsdPerMillion, card.cachedInputMicroUsdPerMillion, writeRate)
      : Math.max(card.inputMicroUsdPerMillion, usage.cachedInput === null ? card.cachedInputMicroUsdPerMillion : 0);
    inputCost = BigInt(read) * BigInt(card.cachedInputMicroUsdPerMillion) + BigInt(write) * BigInt(writeRate)
      + BigInt(usage.input - read - write) * BigInt(remainingRate);
  }
  return inputCost + BigInt(usage.output) * BigInt(card.outputMicroUsdPerMillion) + money(card.fixedFeePicoUsd);
}

class ResourceMonitor {
  #campaign;
  #phases;
  #dispatches = new Map();

  constructor(limits, phases) {
    this.#campaign = totals('campaign', limits);
    this.#phases = new Map(phases.map(({ id, route, resources }) => {
      if (!route || typeof route.id !== 'string' || !route.id || typeof route.account !== 'string'
        || !route.account || typeof route.model !== 'string' || !route.model
        || !Number.isInteger(route.port) || route.port < 1 || route.port > 65535) {
        throw new TypeError('Missing offline route binding');
      }
      const local = id === 'T06-OLLAMA';
      const costAvailable = local ? route.localVerified === true
        && route.family === 'ollama' && route.host === '127.0.0.1'
        : route.family === 'openai-compatible' && usableCard(route, id);
      return [id, {
        ...totals(id, resources), local, costAvailable: Boolean(costAvailable),
        route: Object.freeze({ ...route, rateCard: route.rateCard && Object.freeze({ ...route.rateCard }) }),
      }];
    }));
  }

  route(phase) {
    return this.#phases.get(phase).route;
  }

  open(phase) {
    return this.#phases.get(phase).costAvailable ? null : 'COST_UNAVAILABLE';
  }

  dispatched(id, phase) {
    this.#dispatches.set(id, { phase, usage: null, completed: false, estimated: null, billed: null });
  }

  usage(id) {
    const usage = this.#dispatches.get(id).usage;
    return usage && { ...usage };
  }

  complete(id, payload) {
    const dispatch = this.#dispatches.get(id);
    if (!dispatch) throw new Error('Unknown completed dispatch');
    dispatch.completed = true;
    const phase = this.#phases.get(dispatch.phase);
    if (payload?.model !== undefined && payload.model !== (phase.route.responseModel ?? phase.route.model)) {
      return 'MODEL_MISMATCH';
    }
    const usage = payload?.usage;
    if (!unsigned(usage?.prompt_tokens) || !unsigned(usage?.completion_tokens)) {
      return dispatch.usage ? null : 'USAGE_UNKNOWN';
    }
    const card = phase.route.rateCard;
    const ownerEstimate = !phase.local && card?.basis === 'OWNER_ESTIMATE';
    const observed = usageRecord(usage, ownerEstimate);
    if (!observed) return 'USAGE_CONFLICT';
    if (dispatch.usage) {
      return Object.entries(observed).every(([key, value]) => dispatch.usage[key] === value)
        ? null : 'USAGE_CONFLICT';
    }
    const input = BigInt(usage.prompt_tokens);
    const output = BigInt(usage.completion_tokens);
    dispatch.usage = observed;
    const estimate = phase.local ? 0n : estimateCost(card, observed, ownerEstimate);
    dispatch.estimated = estimate;
    for (const scope of [phase, this.#campaign]) {
      scope.input += input;
      scope.output += output;
      if (dispatch.billed === null) {
        scope.estimated += estimate;
        scope.cost += estimate;
      }
    }
    return this.#threshold(phase);
  }

  bill(id, account, amount) {
    const dispatch = this.#dispatches.get(id);
    if (!dispatch) return 'BILLING_MISMATCH';
    const phase = this.#phases.get(dispatch.phase);
    if (account !== phase.route.account) return 'BILLING_MISMATCH';
    const billed = money(amount);
    if (dispatch.billed !== null) return dispatch.billed === billed ? null : 'BILLING_CONFLICT';
    const provisional = dispatch.estimated ?? 0n;
    dispatch.billed = billed;
    for (const scope of [phase, this.#campaign]) {
      scope.billed += billed;
      scope.estimated -= provisional;
      scope.cost += billed - provisional;
    }
    return phase.local && billed > 0n ? 'LOCAL_ROUTE_CHARGED' : this.#threshold(phase);
  }

  #threshold(phase) {
    for (const scope of [phase, this.#campaign]) {
      if (scope.input + scope.output >= scope.tokenLimit) return scope.id + ':TOKEN_THRESHOLD';
      if (scope.costLimit > 0n && scope.cost >= scope.costLimit) return scope.id + ':COST_THRESHOLD';
    }
    return null;
  }

  snapshot() {
    const rows = [...this.#dispatches];
    const scopeSummary = (scope, entries) => {
      const inputPlusOutput = scope.input + scope.output;
      return {
        input: String(scope.input), output: String(scope.output),
        tokenLimit: String(scope.tokenLimit), tokenOvershoot: String(inputPlusOutput > scope.tokenLimit
          ? inputPlusOutput - scope.tokenLimit : 0n),
        costLimitPicoUsd: String(scope.costLimit),
        ...(entries.some(([, item]) => item.usage && Object.hasOwn(item.usage, 'cachedInput'))
          ? { includesOwnerEstimate: true } : {}),
        costStatus: entries.some(([, item]) => item.estimated === null && item.billed === null)
          || scope.costAvailable === false ? 'UNAVAILABLE' : 'OBSERVED',
        observedPicoUsd: String(scope.cost), billedPicoUsd: String(scope.billed),
        estimatedPicoUsd: String(scope.estimated),
        costOvershootPicoUsd: String(scope.cost > scope.costLimit ? scope.cost - scope.costLimit : 0n),
        inFlight: entries.filter(([, item]) => !item.completed).map(([id]) => id),
        usageUnknown: entries.filter(([, item]) => !item.usage).map(([id]) => id),
        billingUnreconciled: entries.filter(([, item]) => item.billed === null
          && !this.#phases.get(item.phase).local).map(([id]) => id),
      };
    };
    return {
      campaign: scopeSummary({
        ...this.#campaign, costAvailable: [...this.#phases.values()].every(phase => phase.costAvailable),
      }, rows),
      phases: Object.fromEntries([...this.#phases].map(([id, scope]) =>
        [id, scopeSummary(scope, rows.filter(([, item]) => item.phase === id))])),
      dispatches: Object.fromEntries(rows.map(([id, item]) => [id, {
        phase: item.phase, usage: item.usage && { ...item.usage },
        estimatedPicoUsd: item.estimated?.toString() ?? null, billedPicoUsd: item.billed?.toString() ?? null,
      }])),
    };
  }
}

module.exports = { ResourceMonitor, LIMITS };
