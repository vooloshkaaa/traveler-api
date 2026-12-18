// Обгортки над HTTP-викликами API з перевірками (check) і тегами.
import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate } from 'k6/metrics';
import { ENDPOINTS } from '../config/endpoints.js';

// Власні метрики: скільки разів оптимістичне блокування відхилило запис (409)
export const versionConflicts = new Counter('version_conflicts');
export const conflictRate = new Rate('version_conflict_rate');

const HEADERS = { 'Content-Type': 'application/json' };

// За замовчуванням k6 вважає ПОМИЛКОЮ (http_req_failed) будь-який статус >= 400.
// 409 для нас - нормальна, очікувана відповідь оптимістичного блокування, а не збій сервера.
const EXPECT_2XX = http.expectedStatuses({ min: 200, max: 299 });
const EXPECT_2XX_OR_409 = http.expectedStatuses({ min: 200, max: 299 }, 409);

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

// tags.name - шаблон URL. Без нього кожен /travel-plans/<uuid> стає окремою часовою
// серією метрик (тисячі серій -> зайва пам'ять і шум у звіті).
// tags.type - read/write, щоб мати пороги окремо для читання й запису.
function call(method, url, body, name, type, callback) {
  return http.request(method, url, body === undefined ? null : JSON.stringify(body), {
    headers: HEADERS,
    tags: { name, type },
    responseCallback: callback || EXPECT_2XX,
  });
}

function parse(res) {
  try {
    return res.json();
  } catch (e) {
    return null;
  }
}

export function health() {
  const res = call('GET', ENDPOINTS.HEALTH, undefined, 'GET /health', 'read');
  check(res, { 'health: 200': (r) => r.status === 200 });
  return { res, body: parse(res) };
}

export function listPlans() {
  const res = call('GET', ENDPOINTS.TRAVEL_PLANS, undefined, 'GET /api/travel-plans', 'read');
  const body = parse(res);
  check(res, {
    'list plans: 200': (r) => r.status === 200,
    'list plans: is array': () => Array.isArray(body),
  });
  return { res, body };
}

export function getPlan(id) {
  const res = call('GET', ENDPOINTS.TRAVEL_PLAN_BY_ID(id), undefined, 'GET /api/travel-plans/{id}', 'read');
  const body = parse(res);
  check(res, {
    'get plan: 200': (r) => r.status === 200,
    'get plan: has locations array': () => body !== null && Array.isArray(body.locations),
  });
  return { res, body };
}

export function createPlan(data) {
  const res = call('POST', ENDPOINTS.TRAVEL_PLANS, data, 'POST /api/travel-plans', 'write');
  const body = parse(res);
  check(res, {
    'create plan: 201': (r) => r.status === 201,
    'create plan: valid UUID': () => body !== null && UUID_RE.test(body.id),
    'create plan: version = 1': () => body !== null && body.version === 1,
  });
  return { res, body: res.status === 201 ? body : null };
}

// data має містити version, отриману з попереднього GET/POST/PUT
export function updatePlan(id, data) {
  const res = call('PUT', ENDPOINTS.TRAVEL_PLAN_BY_ID(id), data, 'PUT /api/travel-plans/{id}', 'write', EXPECT_2XX_OR_409);
  const body = parse(res);
  const conflict = res.status === 409;
  conflictRate.add(conflict);
  if (conflict) versionConflicts.add(1);
  check(res, { 'update plan: 200 or 409': (r) => r.status === 200 || r.status === 409 });
  return { res, body: res.status === 200 ? body : null, conflict };
}

export function deletePlan(id) {
  const res = call('DELETE', ENDPOINTS.TRAVEL_PLAN_BY_ID(id), undefined, 'DELETE /api/travel-plans/{id}', 'write');
  check(res, { 'delete plan: 204': (r) => r.status === 204 });
  return { res };
}

export function addLocation(planId, data) {
  const res = call('POST', ENDPOINTS.LOCATIONS_FOR_PLAN(planId), data, 'POST /api/travel-plans/{id}/locations', 'write');
  const body = parse(res);
  check(res, {
    'add location: 201': (r) => r.status === 201,
    'add location: visit_order > 0': () => body !== null && body.visit_order > 0,
  });
  return { res, body: res.status === 201 ? body : null };
}

// data має містити version локації (оптимістичне блокування з лаби 1)
export function updateLocation(id, data) {
  const res = call('PUT', ENDPOINTS.LOCATION_BY_ID(id), data, 'PUT /api/locations/{id}', 'write', EXPECT_2XX_OR_409);
  const body = parse(res);
  const conflict = res.status === 409;
  conflictRate.add(conflict);
  if (conflict) versionConflicts.add(1);
  check(res, { 'update location: 200 or 409': (r) => r.status === 200 || r.status === 409 });
  return { res, body: res.status === 200 ? body : null, conflict };
}

export function deleteLocation(id) {
  const res = call('DELETE', ENDPOINTS.LOCATION_BY_ID(id), undefined, 'DELETE /api/locations/{id}', 'write');
  check(res, { 'delete location: 204': (r) => r.status === 204 });
  return { res };
}
