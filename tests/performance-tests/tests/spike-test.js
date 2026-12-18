// SPIKE: різкі сплески (два поспіль) і спостереження за відновленням.
// Запуск:  k6 run --out csv=results/spike.csv -e SPIKE_VUS=1000 spike-test.js
// Аналіз:  python analyze.py results/spike.csv --window 10
import { userJourney, setup, teardown } from '../lib/journey.js';
import { BASE_THRESHOLDS, SUMMARY_STATS, sec } from '../lib/profile.js';

const NORMAL = parseInt(__ENV.NORMAL_VUS || '100');
const SPIKE = parseInt(__ENV.SPIKE_VUS || '1000');

export const options = {
  stages: [
    { duration: sec(60), target: NORMAL },    // нормальний рівень (baseline перед сплеском)
    { duration: sec(20), target: SPIKE },     // СПЛЕСК 1: різкий ріст
    { duration: sec(60), target: SPIKE },     // тримаємо пік
    { duration: sec(20), target: NORMAL },    // різкий спад
    { duration: sec(180), target: NORMAL },   // відновлення: коли p95 повернеться до норми?
    { duration: sec(20), target: SPIKE },     // СПЛЕСК 2
    { duration: sec(60), target: SPIKE },
    { duration: sec(20), target: NORMAL },
    { duration: sec(180), target: NORMAL },   // друге відновлення
    { duration: sec(20), target: 0 },
  ],
  thresholds: BASE_THRESHOLDS,
  summaryTrendStats: SUMMARY_STATS,
};
export { setup, teardown };
export default function (data) { userJourney(data); }
