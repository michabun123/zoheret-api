// Fills a LOCAL database with invented people through the API: node scripts/demo-data.mjs
// Everyone's password is demo. Client: 050-9000001, cleaning ladies: 050-9000011 and up.
const API = process.env.API ?? 'http://localhost:8090/api/v1';
if (!/^http:\/\/(localhost|127\.0\.0\.1)[:/]/.test(API)) throw new Error('Demo data is for a local server only');

async function call(method, path, body, token) {
  const r = await fetch(API + path, { method, body: body && JSON.stringify(body), headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) } });
  const json = await r.json();
  if (!r.ok) throw new Error(`${method} ${path}: ${r.status} ${json.code}`);
  return json.data;
}
// Invented numbers may belong to real people, so nothing may be sent to them
if (!(await (await fetch(`${API}/auth/settings`)).json()).smsTestMode) throw new Error('Demo data needs SMS_PROVIDER=test');
async function person(role, name, phone) {
  try {
    const { testCode: code } = await call('POST', '/auth/codes', { phone, purpose: 'REGISTER', uiLanguage: 'HE' });
    return (await call('POST', '/auth/register', { code, role, name, phone, whatsapp: '', password: 'demo', uiLanguage: 'HE' })).token;
  } catch (e) {
    if (!e.message.includes('PHONE_TAKEN')) throw e;
    try {
      return (await call('POST', '/auth/login', { phone, password: 'demo' })).token;
    } catch (wrong) {
      // Made with another password: choose the demo password again
      if (!wrong.message.includes('BAD_CREDENTIALS')) throw wrong;
      const { testCode: code } = await call('POST', '/auth/codes', { phone, purpose: 'RESET_PASSWORD', uiLanguage: 'HE' });
      return (await call('POST', '/auth/password-reset', { phone, code, password: 'demo' })).token;
    }
  }
}
const days = (names, startTime, endTime) => names.map((dayOfWeek) => ({ dayOfWeek, startTime, endTime }));
const WEEK = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY'];
const cleaners = [
  ['אולנה', ['RUSSIAN', 'UKRAINIAN', 'HEBREW'], [['ashdod', 60, 0], ['ashkelon', 65, 25], ['yavne', 65, 20]], days(WEEK, '08:00', '17:00'), 'WHATSAPP', 'מנקה יסודית עם 8 שנות ניסיון. אוהבת לסדר מטבחים, ומסתדרת מצוין עם כלבים.'],
  ['Марина', ['RUSSIAN', 'HEBREW'], [['ashdod', 55, 15], ['gan-yavne', 60, 25]], days(['SUNDAY', 'TUESDAY', 'THURSDAY'], '09:00', '15:00'), 'PHONE', 'Аккуратно и без спешки. Окна, плитка, глажка.'],
  ['Ioana', ['ROMANIAN', 'ENGLISH', 'HEBREW'], [['tel-aviv', 75, 0], ['ramat-gan', 70, 10], ['givatayim', 70, 10]], days(WEEK, '07:00', '16:00'), 'WHATSAPP', 'Friendly and reliable. I bring my own eco products if you like.'],
  ['רחל', ['HEBREW', 'YIDDISH', 'ENGLISH'], [['bnei-brak', 65, 0], ['jerusalem', 70, 40], ['ashdod', 70, 30]], days(['SUNDAY', 'MONDAY', 'WEDNESDAY'], '08:30', '14:00'), 'PHONE', 'ניקיון לפני שבת וחג, כולל ארונות ומקררים.'],
  ['Nadège', ['FRENCH', 'HEBREW', 'ENGLISH'], [['netanya', 70, 0], ['raanana', 75, 20], ['ashdod', 68, 35]], days([...WEEK, 'FRIDAY'], '08:00', '13:00'), 'SMS', 'Ménage soigné, repassage et organisation.'],
  ['Katrin', ['GERMAN', 'ENGLISH', 'RUSSIAN'], [['haifa', 65, 0], ['nesher', 65, 10]], days(WEEK, '08:00', '18:00'), 'WHATSAPP', 'Punctual and thorough. Offices and private homes.'],
  ['סבטלנה', ['RUSSIAN', 'HEBREW'], [['ariel', 55, 0], ['rosh-haayin', 60, 20]], days(WEEK, '08:00', '16:00'), 'WHATSAPP', 'גרה באריאל. ניקיון שבועי, חלונות וכביסה.'],
  ['מיכל', ['HEBREW', 'ENGLISH'], [['ariel', 65, 0]], days(['SUNDAY', 'TUESDAY', 'THURSDAY'], '08:00', '14:00'), 'PHONE', 'סדר וניקיון לבתים עם ילדים. מביאה חומרים ידידותיים לסביבה.'],
  ['Оксана', ['UKRAINIAN', 'RUSSIAN', 'HEBREW'], [['ariel', 58, 10], ['petah-tikva', 62, 25]], days([...WEEK, 'FRIDAY'], '07:00', '15:00'), 'WHATSAPP', 'Уборка квартир и домов, генеральная уборка, глажка.'],
  ['Elena', ['ROMANIAN', 'HEBREW', 'ENGLISH'], [['ariel', 60, 15], ['tel-aviv', 75, 30]], days(['MONDAY', 'WEDNESDAY', 'FRIDAY'], '08:00', '13:00'), 'SMS', 'Careful with details. Kitchens and bathrooms are my speciality.'],
  ['יעל', ['HEBREW', 'FRENCH'], [['ariel', 70, 0], ['rosh-haayin', 70, 15]], days(['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY'], '09:00', '17:00'), 'WHATSAPP', 'ניקיון יסודי לפני חג ואחרי שיפוץ.'],
  ['Galina', ['RUSSIAN', 'GERMAN', 'HEBREW'], [['ariel', 50, 20]], days(['TUESDAY', 'THURSDAY'], '08:00', '18:00'), 'PHONE', 'Работаю быстро и аккуратно. Есть опыт уборки офисов.'],
];
for (const [i, [name, languages, cities, workDays, contactMethod, about]] of cleaners.entries()) {
  const token = await person('CLEANER', name, `05090000${11 + i}`);
  await call('PUT', '/me/cleaner-profile', { about, languages, workDays, contactMethod, contactFrom: '09:00', contactTo: '20:00', visible: true,
    cities: cities.map(([cityCode, pricePerHour, transportPrice]) => ({ cityCode, pricePerHour, transportPrice })) }, token);
}
const client = await person('CLIENT', 'דנה', '0509000001');
await call('PUT', '/me/client-profile', { cityCode: 'ashdod', address: 'שדרות ירושלים 10', latitude: null, longitude: null, preferredDay: 'TUESDAY', preferredTime: '09:00', durationMinutes: 180, frequency: 'WEEKLY' }, client);
console.log(`Ready: ${cleaners.length} cleaning ladies and 1 client`);
