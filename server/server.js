'use strict';

/**
 * Skeptical hosted auth API.
 * Works on Render as a Node web service with a managed PostgreSQL database.
 *
 * Environment:
 *   DATABASE_URL  PostgreSQL connection string (Render sets this from the blueprint)
 *   PORT          HTTP port (Render sets this, default 3000)
 */

const http = require('node:http');
const crypto = require('node:crypto');
const { promisify } = require('node:util');
const scrypt = promisify(crypto.scrypt);
const PORT = Number(process.env.PORT || 3000);
const DATABASE_URL = process.env.DATABASE_URL;
const SESSION_DAYS = 30;
const SCRYPT_KEYLEN = 64;
const MAX_BODY_BYTES = 32 * 1024;
const EMAIL_RE = /^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$/;

if (!DATABASE_URL) {
  console.error('DATABASE_URL is not set. Create a PostgreSQL database and connect it to this service.');
  process.exit(1);
}

let pool;
if (DATABASE_URL.startsWith('memory://')) {
  // Local development and tests only: in-memory PostgreSQL emulator (pg-mem).
  const { newDb } = require('pg-mem');
  const mem = newDb();
  const MemPool = mem.adapters.createPg().Pool;
  pool = new MemPool();
} else {
  const { Pool } = require('pg');
  const needsSsl = /sslmode=require/i.test(DATABASE_URL);
  pool = new Pool({
    connectionString: DATABASE_URL,
    ssl: needsSsl ? { rejectUnauthorized: false } : false,
    max: 5,
    idleTimeoutMillis: 30000,
  });
}

// ----------------------------------------------------------------- helpers

async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const hash = await scrypt(password, salt, SCRYPT_KEYLEN, { N: 16384, r: 8, p: 1 });
  return `scrypt$${salt.toString('hex')}$${hash.toString('hex')}`;
}

async function verifyPassword(password, stored) {
  try {
    const parts = String(stored).split('$');
    if (parts.length !== 3 || parts[0] !== 'scrypt') return false;
    const salt = Buffer.from(parts[1], 'hex');
    const expected = Buffer.from(parts[2], 'hex');
    const actual = await scrypt(password, salt, expected.length, { N: 16384, r: 8, p: 1 });
    return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
  } catch (_) {
    return false;
  }
}

function sha256(value) {
  return crypto.createHash('sha256').update(value).digest('hex');
}

function normalizeEmail(email) {
  return String(email || '').trim().toLowerCase();
}

function validateEmail(email) {
  if (!email) return 'Enter an email address.';
  if (email.length > 254 || !EMAIL_RE.test(email)) return 'Enter a valid email address, for example name@example.com.';
  return null;
}

function validatePassword(password) {
  if (typeof password !== 'string') return 'Enter a password.';
  if (password.length < 8) return 'Use at least 8 characters.';
  if (password.length > 128) return 'Use no more than 128 characters.';
  if (!/[A-Za-z]/.test(password) || !/[0-9]/.test(password)) return 'Include at least one letter and one number.';
  return null;
}

function validateDisplayName(name) {
  const trimmed = String(name || '').trim();
  if (trimmed.length < 2) return 'Enter a display name with at least 2 characters.';
  if (trimmed.length > 40) return 'Use a display name with 40 characters or fewer.';
  return null;
}

function userJson(row) {
  return {
    id: String(row.id),
    email: row.email,
    displayName: row.display_name,
    createdAt: row.created_at instanceof Date ? row.created_at.toISOString() : String(row.created_at),
  };
}

function json(res, status, body) {
  const payload = JSON.stringify(body);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(payload),
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  });
  res.end(payload);
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(Object.assign(new Error('Request body is too large.'), { status: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (chunks.length === 0) return resolve({});
      try {
        const parsed = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
          reject(Object.assign(new Error('Body must be a JSON object.'), { status: 400 }));
          return;
        }
        resolve(parsed);
      } catch (_) {
        reject(Object.assign(new Error('Body must be valid JSON.'), { status: 400 }));
      }
    });
    req.on('error', reject);
  });
}

// Small in-memory rate limit for auth endpoints per client IP.
const rateBuckets = new Map();
function rateLimit(req, limit = 30, windowMs = 5 * 60 * 1000) {
  const forward = String(req.headers['x-forwarded-for'] || '').split(',')[0].trim();
  const ip = forward || req.socket.remoteAddress || 'unknown';
  const now = Date.now();
  let bucket = rateBuckets.get(ip);
  if (!bucket || bucket.resetAt < now) {
    bucket = { count: 0, resetAt: now + windowMs };
    rateBuckets.set(ip, bucket);
  }
  bucket.count += 1;
  if (rateBuckets.size > 5000) {
    for (const [key, value] of rateBuckets) {
      if (value.resetAt < now) rateBuckets.delete(key);
    }
  }
  return bucket.count <= limit;
}

async function createSession(client, userId) {
  const token = crypto.randomBytes(32).toString('base64url');
  const expires = new Date(Date.now() + SESSION_DAYS * 24 * 60 * 60 * 1000);
  await client.query('DELETE FROM sessions WHERE expires_at < now()');
  await client.query('INSERT INTO sessions(token_hash, user_id, expires_at) VALUES($1, $2, $3)', [sha256(token), userId, expires]);
  return token;
}

async function authenticate(req) {
  const header = String(req.headers.authorization || '');
  const match = /^Bearer\s+(.+)$/i.exec(header);
  if (!match) return null;
  const tokenHash = sha256(match[1].trim());
  const result = await pool.query(
    `SELECT u.id, u.email, u.display_name, u.created_at
       FROM sessions s JOIN users u ON u.id = s.user_id
      WHERE s.token_hash = $1 AND s.expires_at > now()`,
    [tokenHash],
  );
  if (result.rowCount === 0) return null;
  return { row: result.rows[0], tokenHash };
}

function errorResult(res, status, code, message) {
  json(res, status, { error: message, code });
}

// ----------------------------------------------------------------- handlers

async function handleRegister(req, res) {
  const body = await readJson(req);
  const email = normalizeEmail(body.email);
  const displayName = String(body.displayName || '').trim();
  const password = body.password;
  const emailError = validateEmail(email);
  if (emailError) return errorResult(res, 400, 'INVALID_EMAIL', emailError);
  const nameError = validateDisplayName(displayName);
  if (nameError) return errorResult(res, 400, 'INVALID_DISPLAY_NAME', nameError);
  const passwordError = validatePassword(password);
  if (passwordError) return errorResult(res, 400, 'WEAK_PASSWORD', passwordError);

  const passwordHash = await hashPassword(password);
  const client = await pool.connect();
  try {
    const existing = await client.query('SELECT id FROM users WHERE email = $1', [email]);
    if (existing.rowCount > 0) return errorResult(res, 409, 'EMAIL_TAKEN', 'An account with this email already exists.');
    await client.query('BEGIN');
    const inserted = await client.query(
      'INSERT INTO users(email, display_name, password_hash) VALUES($1, $2, $3) RETURNING id, email, display_name, created_at',
      [email, displayName, passwordHash],
    );
    const user = inserted.rows[0];
    const token = await createSession(client, user.id);
    await client.query('COMMIT');
    json(res, 201, { token, user: userJson(user) });
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    if (err && err.code === '23505') return errorResult(res, 409, 'EMAIL_TAKEN', 'An account with this email already exists.');
    throw err;
  } finally {
    client.release();
  }
}

async function handleLogin(req, res) {
  const body = await readJson(req);
  const email = normalizeEmail(body.email);
  const password = typeof body.password === 'string' ? body.password : '';
  const emailError = validateEmail(email);
  if (emailError) return errorResult(res, 400, 'INVALID_EMAIL', emailError);
  if (!password) return errorResult(res, 400, 'WEAK_PASSWORD', 'Enter your password.');

  const found = await pool.query('SELECT id, email, display_name, created_at, password_hash FROM users WHERE email = $1', [email]);
  if (found.rowCount === 0) return errorResult(res, 401, 'INVALID_CREDENTIALS', 'Email or password is incorrect.');
  const row = found.rows[0];
  const ok = await verifyPassword(password, row.password_hash);
  if (!ok) return errorResult(res, 401, 'INVALID_CREDENTIALS', 'Email or password is incorrect.');

  const client = await pool.connect();
  try {
    const token = await createSession(client, row.id);
    json(res, 200, { token, user: userJson(row) });
  } finally {
    client.release();
  }
}

async function handleMe(req, res) {
  const auth = await authenticate(req);
  if (!auth) return errorResult(res, 401, 'UNAUTHORIZED', 'Your session has expired. Please sign in again.');
  json(res, 200, { user: userJson(auth.row) });
}

async function handleLogout(req, res) {
  const auth = await authenticate(req);
  if (auth) await pool.query('DELETE FROM sessions WHERE token_hash = $1', [auth.tokenHash]);
  json(res, 200, { ok: true });
}

async function handleProfile(req, res) {
  const auth = await authenticate(req);
  if (!auth) return errorResult(res, 401, 'UNAUTHORIZED', 'Your session has expired. Please sign in again.');
  const body = await readJson(req);
  const displayName = String(body.displayName || '').trim();
  const nameError = validateDisplayName(displayName);
  if (nameError) return errorResult(res, 400, 'INVALID_DISPLAY_NAME', nameError);
  const updated = await pool.query(
    'UPDATE users SET display_name = $1 WHERE id = $2 RETURNING id, email, display_name, created_at',
    [displayName, auth.row.id],
  );
  json(res, 200, { user: userJson(updated.rows[0]) });
}

async function handleChangePassword(req, res) {
  const auth = await authenticate(req);
  if (!auth) return errorResult(res, 401, 'UNAUTHORIZED', 'Your session has expired. Please sign in again.');
  const body = await readJson(req);
  const current = typeof body.currentPassword === 'string' ? body.currentPassword : '';
  const next = body.newPassword;
  const passwordError = validatePassword(next);
  if (passwordError) return errorResult(res, 400, 'WEAK_PASSWORD', passwordError);
  const found = await pool.query('SELECT password_hash FROM users WHERE id = $1', [auth.row.id]);
  const ok = await verifyPassword(current, found.rows[0].password_hash);
  if (!ok) return errorResult(res, 401, 'INVALID_CREDENTIALS', 'Current password is incorrect.');
  const nextHash = await hashPassword(next);
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    await client.query('UPDATE users SET password_hash = $1 WHERE id = $2', [nextHash, auth.row.id]);
    await client.query('DELETE FROM sessions WHERE user_id = $1', [auth.row.id]);
    await client.query('COMMIT');
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    throw err;
  } finally {
    client.release();
  }
  json(res, 200, { ok: true, message: 'Password changed. Sign in again with your new password.' });
}

async function handleResetRequest(req, res) {
  await readJson(req).catch(() => ({}));
  // No email provider is configured on the server, so codes are never shown or mailed here.
  errorResult(res, 501, 'RESET_UNAVAILABLE', 'Password reset by code is not available for cloud accounts yet.');
}

// ----------------------------------------------------------------- server

const routes = {
  'POST /api/auth/register': handleRegister,
  'POST /api/auth/login': handleLogin,
  'GET /api/auth/me': handleMe,
  'POST /api/auth/logout': handleLogout,
  'PATCH /api/auth/profile': handleProfile,
  'POST /api/auth/change-password': handleChangePassword,
  'POST /api/auth/reset/request': handleResetRequest,
};

const server = http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
    const path = url.pathname.replace(/\/+$/, '') || '/';
    if (req.method === 'GET' && (path === '/' || path === '/health')) {
      return json(res, 200, { name: 'Skeptical Auth API', status: 'ok', health: true });
    }
    const route = routes[`${req.method} ${path}`];
    if (!route) return errorResult(res, 404, 'NOT_FOUND', 'Endpoint not found.');
    const isAuthAttempt = ['/api/auth/login', '/api/auth/register', '/api/auth/reset/request'].includes(path);
    if (isAuthAttempt && !rateLimit(req)) {
      return errorResult(res, 429, 'RATE_LIMITED', 'Too many attempts. Wait a few minutes and try again.');
    }
    await route(req, res);
  } catch (err) {
    const status = err && err.status ? err.status : 500;
    if (status >= 500) console.error('Request failed:', err);
    if (!res.headersSent) {
      errorResult(res, status, status === 500 ? 'INTERNAL' : 'BAD_REQUEST', status === 500 ? 'The account server hit an unexpected error.' : (err.message || 'Bad request.'));
    } else {
      res.end();
    }
  }
});

async function initDatabase() {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS users (
      id BIGSERIAL PRIMARY KEY,
      email TEXT NOT NULL UNIQUE,
      display_name TEXT NOT NULL,
      password_hash TEXT NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );
    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
      expires_at TIMESTAMPTZ NOT NULL
    );
    CREATE INDEX IF NOT EXISTS sessions_user_idx ON sessions(user_id);
  `);
}

initDatabase()
  .then(() => {
    server.listen(PORT, '0.0.0.0', () => {
      console.log(`Skeptical auth API listening on port ${PORT}`);
    });
  })
  .catch((err) => {
    console.error('Database initialization failed:', err);
    process.exit(1);
  });

process.on('SIGTERM', () => {
  server.close(() => pool.end().then(() => process.exit(0)));
});
