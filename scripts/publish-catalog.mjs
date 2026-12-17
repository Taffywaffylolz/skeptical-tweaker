#!/usr/bin/env node
/**
 * Publish a tweak catalog to the hosted Skeptical API.
 *
 * Usage:
 *   node scripts/publish-catalog.mjs [--policies file] [--logs file] [--extra file] [--note "text"] [--api url]
 *
 * The publish key is read from the SKEPTICAL_CATALOG_KEY environment variable, or from
 * .local/catalog-publish-key.txt in the repository root. Keep that file private.
 *
 * By default this uploads the bundled src/main/resources/catalog/policies.json and
 * logs-universal.json. --extra takes a JSON file like:
 *   { "policies": [ ...policy entries... ], "logs": [ ...log entries... ] }
 * Entries in --extra override bundled entries with the same policy id or logName.
 * Installed apps pick up the new version on their next catalog check; no app update is needed.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');

function parseArgs(argv) {
  const options = {
    policies: path.join(root, 'src/main/resources/catalog/policies.json'),
    logs: path.join(root, 'src/main/resources/catalog/logs-universal.json'),
    extra: null,
    note: '',
    api: process.env.SKEPTICAL_CATALOG_URL || 'https://skeptical-login.onrender.com',
  };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    const next = () => {
      if (i + 1 >= argv.length) throw new Error(`Missing value for ${arg}`);
      return argv[++i];
    };
    if (arg === '--policies') options.policies = path.resolve(next());
    else if (arg === '--logs') options.logs = path.resolve(next());
    else if (arg === '--extra') options.extra = path.resolve(next());
    else if (arg === '--note') options.note = next();
    else if (arg === '--api') options.api = next();
    else if (arg === '--help' || arg === '-h') {
      console.log('Usage: node scripts/publish-catalog.mjs [--policies file] [--logs file] [--extra file] [--note text] [--api url]');
      process.exit(0);
    } else {
      throw new Error(`Unknown option: ${arg}`);
    }
  }
  return options;
}

function readJson(file, fallback) {
  if (!fs.existsSync(file)) return fallback;
  return JSON.parse(fs.readFileSync(file, 'utf8'));
}

function readKey() {
  const envKey = (process.env.SKEPTICAL_CATALOG_KEY || '').trim();
  if (envKey) return envKey;
  const keyFile = path.join(root, '.local', 'catalog-publish-key.txt');
  if (fs.existsSync(keyFile)) {
    const key = fs.readFileSync(keyFile, 'utf8').trim();
    if (key) return key;
  }
  throw new Error('Publish key not found. Set SKEPTICAL_CATALOG_KEY or create .local/catalog-publish-key.txt.');
}

function mergeBy(base, extra, keyOf) {
  const map = new Map();
  for (const item of base) map.set(keyOf(item), item);
  for (const item of extra) map.set(keyOf(item), item);
  return [...map.values()];
}

async function main() {
  const options = parseArgs(process.argv.slice(2));
  const basePolicies = readJson(options.policies, []);
  const baseLogs = readJson(options.logs, []);
  if (!Array.isArray(basePolicies) || !Array.isArray(baseLogs)) throw new Error('Base catalog files must be JSON arrays.');
  let policies = basePolicies;
  let logs = baseLogs;

  if (options.extra) {
    const extra = readJson(options.extra, null);
    if (!extra || typeof extra !== 'object') throw new Error('Extra file must be a JSON object with optional policies and logs arrays.');
    const extraPolicies = Array.isArray(extra.policies) ? extra.policies : [];
    const extraLogs = Array.isArray(extra.logs) ? extra.logs : [];
    policies = mergeBy(policies, extraPolicies, (p) => String(p && p.id || '').toLowerCase());
    logs = mergeBy(logs, extraLogs, (l) => String(l && l.logName || '').toLowerCase());
  }

  const key = readKey();
  const url = options.api.replace(/\/+$/, '') + '/api/catalog/publish';
  const payload = JSON.stringify({ schema: 1, policies, logs, note: options.note });
  const sizeMb = (Buffer.byteLength(payload) / (1024 * 1024)).toFixed(2);
  console.log(`Publishing ${policies.length} policies and ${logs.length} logs (${sizeMb} MB) to ${url} ...`);

  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-API-Key': key },
    body: payload,
    signal: AbortSignal.timeout(180000),
  });
  const text = await res.text();
  let data = null;
  try { data = JSON.parse(text); } catch (_) { /* keep raw text */ }
  if (!res.ok) {
    throw new Error(`Publish failed with HTTP ${res.status()}: ${data && data.error ? data.error : text.slice(0, 300)}`);
  }
  console.log(`Published catalog v${data.version}${data.unchanged ? ' (unchanged)' : ''}`);
  console.log(`  checksum:  ${data.checksum}`);
  console.log(`  policies:  ${data.policyCount}`);
  console.log(`  logs:      ${data.logCount}`);
  console.log(`  published: ${data.publishedAt}`);
}

main().catch((err) => {
  console.error(err.message || err);
  process.exit(1);
});
