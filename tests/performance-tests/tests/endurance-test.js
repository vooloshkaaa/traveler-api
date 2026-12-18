// ENDURANCE / SOAK: помірне навантаження 30 хв (у реальності - години/доби).
// Рівень VUS беріть приблизно 60-70% від максимуму, що витримав load-test.
// Запуск:  k6 run --out csv=results/endurance.csv -e VUS=300 endurance-test.js
// Аналіз:  python analyze.py results/endurance.csv --window 120
import { userJourney, setup, teardown } from '../lib/journey.js';
import { BASE_THRESHOLDS, SUMMARY_STATS, sec } from '../lib/profile.js';

const VUS = parseInt(__ENV.VUS || '300');
const HOLD_MIN = parseInt(__ENV.HOLD_MIN || '30');

export const options = {
  stages: [
    { duration: sec(120), target: VUS },              // 2 хв наростання
    { duration: sec(HOLD_MIN * 60), target: VUS },    // утримання (30 хв)
    { duration: sec(60), target: 0 },                 // 1 хв спад
  ],
  thresholds: BASE_THRESHOLDS,
  summaryTrendStats: SUMMARY_STATS,
};
export { setup, teardown };
export default function (data) { userJourney(data); }
