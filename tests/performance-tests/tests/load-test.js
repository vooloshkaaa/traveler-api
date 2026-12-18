// LOAD: очікуване навантаження. Наростання -> утримання -> спад.
// Запуск:  k6 run -e VUS=100 load-test.js
// Повторіть для VUS=100, 250, 500, 750, 1000 і знайдіть найбільше значення, при якому пороги ПРОХОДЯТЬ.
import { userJourney, setup, teardown } from '../lib/journey.js';
import { BASE_THRESHOLDS, SUMMARY_STATS, sec } from '../lib/profile.js';

const VUS = parseInt(__ENV.VUS || '100');

export const options = {
  stages: [
    { duration: sec(300), target: VUS },   // 5 хв наростання
    { duration: sec(600), target: VUS },   // 10 хв утримання
    { duration: sec(300), target: 0 },     // 5 хв спад
  ],
  thresholds: BASE_THRESHOLDS,
  summaryTrendStats: SUMMARY_STATS,
};
export { setup, teardown };
export default function (data) { userJourney(data); }
