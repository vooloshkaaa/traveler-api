// Генерація тестових даних, що ЗАВЖДИ проходять валідацію API
// (title <= 200, budget >= 0 з 2 знаками, end_date >= start_date, координати в межах).
const ADJECTIVES = ['Amazing', 'Budget', 'Cultural', 'Family', 'Romantic', 'Hidden', 'Classic', 'Wild'];
const CITIES = ['Paris', 'Rome', 'Madrid', 'Barcelona', 'Vienna', 'Prague', 'Lisbon', 'Kyiv', 'Lviv', 'Berlin'];
const PLACES = ['Museum', 'Old Town', 'Central Park', 'Cathedral', 'Market', 'Castle', 'Harbor', 'Opera House'];
const CURRENCIES = ['USD', 'EUR', 'UAH', 'GBP'];

export const randomItem = (arr) => arr[Math.floor(Math.random() * arr.length)];
export const randomInt = (min, max) => Math.floor(Math.random() * (max - min + 1)) + min;
const money = (min, max) => Number((Math.random() * (max - min) + min).toFixed(2));
const isoDate = (d) => d.toISOString().slice(0, 10);

// "Час на подумати" користувача між діями: 0.5–2 с. Без нього VU стає не "людиною",
// а генератором запитів, і результат не відповідає поняттю "N одночасних користувачів".
export const think = () => 0.5 + Math.random() * 1.5;

export function generatePlan() {
  const city = randomItem(CITIES);
  const days = randomInt(3, 14);
  const start = new Date(Date.now() + randomInt(10, 300) * 86400000);
  const end = new Date(start.getTime() + days * 86400000);
  return {
    title: `${randomItem(ADJECTIVES)} ${city} Trip`,
    description: `A ${days}-day adventure in ${city}`,
    start_date: isoDate(start),
    end_date: isoDate(end),
    budget: money(300, 5000),
    currency: randomItem(CURRENCIES),
    is_public: Math.random() < 0.3,
  };
}

export function generateLocation() {
  const arrival = new Date(Date.now() + randomInt(10, 300) * 86400000);
  const departure = new Date(arrival.getTime() + randomInt(1, 6) * 3600000);
  return {
    name: `${randomItem(CITIES)} ${randomItem(PLACES)}`,
    address: `${randomInt(1, 200)} Test Street`,
    latitude: Number((Math.random() * 180 - 90).toFixed(6)),
    longitude: Number((Math.random() * 360 - 180).toFixed(6)),
    arrival_date: arrival.toISOString(),
    departure_date: departure.toISOString(),
    budget: money(5, 200),
    notes: `Note ${randomInt(1, 100000)}`,
  };
}
