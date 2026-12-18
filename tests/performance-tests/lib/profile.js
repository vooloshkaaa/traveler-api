// Спільні налаштування для всіх сценаріїв.

// SCALE=0.1 скорочує тривалість усіх етапів у 10 разів (для "сухого" прогону скрипта).
// Для реальних вимірювань SCALE не задавайте (=1).
const SCALE = parseFloat(__ENV.SCALE || '1');

// Тривалість у секундах -> рядок для k6 ('90s'), з урахуванням SCALE.
export function sec(n) {
  return `${Math.max(1, Math.round(n * SCALE))}s`;
}

// Один "щабель" навантаження: плавне наростання + утримання.
export function step(target, rampSec, holdSec) {
  return [
    { duration: sec(rampSec), target },
    { duration: sec(holdSec), target },
  ];
}

// Пороги, що відповідають нефункціональним вимогам з лаби 1: p95 < 200 мс.
// 409 (конфлікт версій) вважається ОЧІКУВАНОЮ відповіддю,
// тому в http_req_failed не потрапляє (див. lib/api.js).
export const BASE_THRESHOLDS = {
  http_req_duration: ['p(95)<200'],
  http_req_failed: ['rate<0.01'],
  checks: ['rate>0.99'],
  'http_req_duration{type:read}': ['p(95)<200'],
  'http_req_duration{type:write}': ['p(95)<200'],
};

export const SUMMARY_STATS = ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'];
