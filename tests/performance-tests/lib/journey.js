// Реалістичний сценарій: суміш трьох типів користувачів колаборативного планувальника.
//   reader       60% - дивиться плани (GET)
//   planner      25% - створює власний план, додає локації, редагує, видаляє
//   collaborator 15% - працює зі СПІЛЬНИМИ планами (конкуренція за ті самі рядки)
import { sleep } from 'k6';
import {
  health, listPlans, getPlan, createPlan, updatePlan, deletePlan,
  addLocation, updateLocation, deleteLocation,
} from './api.js';
import { generatePlan, generateLocation, randomItem, randomInt, think } from './data.js';

const SHARED_PLANS = parseInt(__ENV.SHARED_PLANS || '50');

// setup() виконується один раз ДО початку навантаження:
// створює спільні плани з 3 "сидовими" локаціями (їх ніхто не видаляє).
export function setup() {
  const h = health();
  if (h.res.status !== 200) {
    throw new Error(`API is not healthy (HTTP ${h.res.status}). Is the app running and API_URL correct?`);
  }
  const plans = [];
  for (let i = 0; i < SHARED_PLANS; i++) {
    const p = createPlan({ ...generatePlan(), title: `K6 shared plan ${i}` });
    if (!p.body) throw new Error('Cannot create shared plan in setup()');
    const seeds = [];
    for (let j = 0; j < 3; j++) {
      const l = addLocation(p.body.id, generateLocation());
      if (!l.body) throw new Error('Cannot create shared location in setup()');
      seeds.push(l.body.id);
    }
    plans.push({ id: p.body.id, seedLocationIds: seeds });
  }
  return { sharedPlans: plans };
}

// teardown() після тесту: прибирає спільні плани (локації видаляються каскадом)
export function teardown(data) {
  for (const p of data.sharedPlans) deletePlan(p.id);
}

function reader(data) {
  getPlan(randomItem(data.sharedPlans).id);
  sleep(think());
  if (Math.random() < 0.3) {
    getPlan(randomItem(data.sharedPlans).id);
    sleep(think());
  }
  // Список без пагінації - найважчий read-запит, тому викликаємо рідко
  if (Math.random() < 0.15) {
    listPlans();
    sleep(think());
  }
}

function planner() {
  const plan = createPlan(generatePlan());
  if (!plan.body) return;
  sleep(think());

  const locations = [];
  const n = randomInt(2, 4);
  for (let i = 0; i < n; i++) {
    const l = addLocation(plan.body.id, generateLocation());
    if (l.body) locations.push(l.body);
    sleep(think() / 2);
  }

  getPlan(plan.body.id);
  sleep(think());

  // Редагування плану з актуальною версією (бюджет змінюємо, версію беремо з відповіді POST)
  updatePlan(plan.body.id, { ...generatePlan(), version: plan.body.version });
  sleep(think());

  if (locations.length > 0) {
    const loc = locations[0];
    updateLocation(loc.id, {
      name: loc.name,
      notes: 'Tickets booked!',
      budget: 75.0,
      version: loc.version,
    });
    sleep(think());
  }

  // Прибираємо за собою: тест не повинен нескінченно роздувати БД
  // (інакше в endurance ми б міряли ріст даних, а не стабільність системи)
  deletePlan(plan.body.id);
}

function collaborator(data) {
  const target = randomItem(data.sharedPlans);
  const read = getPlan(target.id);
  if (!read.body) return;
  sleep(think());

  // 1) Додаємо власну локацію у спільний план (змагання за порядковий номер, проблема 2 з лаби 1)
  const added = addLocation(target.id, generateLocation());
  sleep(think());

  // 2) Редагуємо спільну локацію з версією, яку бачили при читанні (проблема 3).
  //    Якщо хтось встиг раніше - отримаємо 409, перечитуємо план і пробуємо ще раз.
  const seedId = randomItem(target.seedLocationIds);
  const seed = read.body.locations.find((l) => l.id === seedId);
  if (seed) {
    const edit = (version) => updateLocation(seedId, {
      name: seed.name, notes: `Edited ${Date.now()}`, budget: randomInt(10, 200), version,
    });
    const r = edit(seed.version);
    if (r.conflict) {
      const fresh = getPlan(target.id);
      const s2 = fresh.body && fresh.body.locations.find((l) => l.id === seedId);
      if (s2) edit(s2.version);
    }
  }
  sleep(think());

  // 3) Редагуємо сам план (проблема 1) - так само з однією повторною спробою
  const p = updatePlan(target.id, { ...generatePlan(), version: read.body.version });
  if (p.conflict) {
    const fresh = getPlan(target.id);
    if (fresh.body) updatePlan(target.id, { ...generatePlan(), version: fresh.body.version });
  }
  sleep(think());

  // 4) Прибираємо свою тимчасову локацію (спільні плани не повинні рости)
  if (added.body) deleteLocation(added.body.id);
}

export function userJourney(data) {
  const r = Math.random();
  if (r < 0.6) reader(data);
  else if (r < 0.85) planner();
  else collaborator(data);
}
