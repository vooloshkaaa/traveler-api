// Smoke: 1 віртуальний користувач, коротко. Перевіряє, що скрипти й API взагалі працюють.
import { userJourney, setup, teardown } from '../lib/journey.js';
import { BASE_THRESHOLDS, SUMMARY_STATS, sec } from '../lib/profile.js';

export const options = {
  vus: 1,
  duration: sec(30),
  thresholds: BASE_THRESHOLDS,
  summaryTrendStats: SUMMARY_STATS,
};
export { setup, teardown };
export default function (data) { userJourney(data); }
