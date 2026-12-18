// STRESS: ступінчасте зростання до відмови + фаза відновлення.
// Кожен щабель: 30 с наростання + 90 с утримання (щоб у кожному вікні були "стаціонарні" дані).
// Пороги тут ІНФОРМАЦІЙНІ: червоні пороги в stress-тесті - очікуваний результат.
// Запуск:  k6 run --out csv=results/stress.csv -e LEVELS=100,200,400,600,800,1000 stress-test.js
// Аналіз:  python analyze.py results/stress.csv
import { userJourney, setup, teardown } from '../lib/journey.js';
import { BASE_THRESHOLDS, SUMMARY_STATS, step, sec } from '../lib/profile.js';

const LEVELS = (__ENV.LEVELS || '100,200,400,600,800,1000').split(',').map(Number);
const RECOVERY = parseInt(__ENV.RECOVERY_VUS || '50');

let stages = [];
for (const lvl of LEVELS) stages = stages.concat(step(lvl, 30, 90));
stages.push({ duration: sec(30), target: RECOVERY });   // різкий спад до малого навантаження
stages.push({ duration: sec(300), target: RECOVERY });  // 5 хв: чи відновилась система?
stages.push({ duration: sec(30), target: 0 });

export const options = {
  stages,
  thresholds: BASE_THRESHOLDS,
  summaryTrendStats: SUMMARY_STATS,
};
export { setup, teardown };
export default function (data) { userJourney(data); }
