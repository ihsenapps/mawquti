// Génère les horaires de référence avec le code JavaScript d'origine
// (adhan-extended 6.1.0 + la logique de réglages d'al-azan, recopiée telle quelle).
// Usage (dans Docker) : node gen.cjs <dossier adhan-extended> <dossier de sortie>
'use strict';
const fs = require('fs');
const path = require('path');
const A = require(path.resolve(process.argv[2], 'lib/cjs/Adhan.js'));
const OUT = process.argv[3];
const {
  CalculationMethod, CalculationParameters, PrayerTimes, SunnahTimes, Coordinates,
  HighLatitudeRule, Madhab, Shafaq, PolarCircleResolution,
} = A;

// ---- al-azan src/adhan/calculation_methods.ts (fonctions get) ----
const M = {
  Custom: CalculationMethod.Other,
  MoonsightingCommittee: CalculationMethod.MoonsightingCommittee,
  MuslimWorldLeague: CalculationMethod.MuslimWorldLeague,
  Egyptian: CalculationMethod.Egyptian,
  Karachi: CalculationMethod.Karachi,
  UmmAlQura: CalculationMethod.UmmAlQura,
  NorthAmerica: CalculationMethod.NorthAmerica,
  Gulf: () => new CalculationParameters('Other', 19.5, undefined, 90),
  Dubai: CalculationMethod.Dubai,
  Kuwait: CalculationMethod.Kuwait,
  Qatar: CalculationMethod.Qatar,
  Singapore: CalculationMethod.Singapore,
  France: () => new CalculationParameters('Other', 12.0, 12.0),
  France15: () => new CalculationParameters('Other', 15.0, 15.0),
  France18: () => new CalculationParameters('Other', 18.0, 18.0),
  Turkey: CalculationMethod.Turkey,
  Russia: () => new CalculationParameters('Other', 16.0, 15.0),
  Jafari: () => new CalculationParameters('Other', 16.0, 14.0, 0, 4.0),
  Tehran: CalculationMethod.Tehran,
  Kemenag: () => new CalculationParameters('Other', 20.0, 18.0),
  Algeria: () => {
    const params = new CalculationParameters('Other', 18.0, 17.0);
    params.methodAdjustments = {...params.methodAdjustments, sunset: 3, maghrib: 3};
    return params;
  },
  Brunei: () => new CalculationParameters('Other', 20.0, 18.0),
  Tunisia: () => new CalculationParameters('Other', 18.0, 18.0),
};

// ---- calendrier hégirien comme al-azan (Intl, calendrier « islamic ») ----
const hijriMonth = new Intl.DateTimeFormat('en-u-ca-islamic', {month: 'numeric'});
function addDays(d, n) { const r = new Date(d.valueOf()); r.setDate(r.getDate() + n); return r; }
function isRamadan(date, hijriAdj) { return hijriMonth.format(addDays(date, hijriAdj)) === '9'; }

// ---- al-azan src/adhan/prayer_times.ts ----
function calculate(state, date) {
  const p = M[state.CALCULATION_METHOD_KEY]();
  const coordinates = new Coordinates(state.lat, state.long);
  p.rounding = state.ROUNDING_METHOD || p.rounding;
  p.adjustments = {
    fajr: state.FAJR_ADJUSTMENT, sunrise: state.SUNRISE_ADJUSTMENT, dhuhr: state.DHUHR_ADJUSTMENT,
    asr: state.ASR_ADJUSTMENT, sunset: state.SUNSET_ADJUSTMENT, maghrib: state.MAGHRIB_ADJUSTMENT,
    isha: state.ISHA_ADJUSTMENT,
  };
  p.fajrAngle = state.FAJR_ANGLE_OVERRIDE || p.fajrAngle;
  p.ishaAngle = state.ISHA_ANGLE_OVERRIDE || p.ishaAngle;
  p.ishaInterval = state.ISHA_INTERVAL_OVERRIDE || p.ishaInterval;
  p.maghribAngle = state.MAGHRIB_ANGLE_OVERRIDE || p.maghribAngle;
  switch (state.HIGH_LATITUDE_RULE) {
    case HighLatitudeRule.MiddleOfTheNight: p.highLatitudeRule = HighLatitudeRule.MiddleOfTheNight; break;
    case HighLatitudeRule.SeventhOfTheNight: p.highLatitudeRule = HighLatitudeRule.SeventhOfTheNight; break;
    case HighLatitudeRule.TwilightAngle: p.highLatitudeRule = HighLatitudeRule.TwilightAngle; break;
    default: p.highLatitudeRule = HighLatitudeRule.recommended(coordinates);
  }
  p.madhab = state.ASR_CALCULATION === Madhab.Hanafi ? Madhab.Hanafi : Madhab.Shafi;
  p.shafaq = state.SHAFAQ === Shafaq.Abyad ? Shafaq.Abyad : state.SHAFAQ === Shafaq.Ahmer ? Shafaq.Ahmer : Shafaq.General;
  p.polarCircleResolution =
    state.POLAR_RESOLUTION === PolarCircleResolution.AqrabBalad ? PolarCircleResolution.AqrabBalad
    : state.POLAR_RESOLUTION === PolarCircleResolution.AqrabYaum ? PolarCircleResolution.AqrabYaum
    : PolarCircleResolution.Unresolved;

  const ram = isRamadan(date, state.HIJRI_DATE_ADJUSTMENT);
  if (state.CALCULATION_METHOD_KEY === 'UmmAlQura' && ram) p.ishaInterval = 120;
  if (state.CALCULATION_METHOD_KEY === 'Turkey' && coordinates.latitude >= 62) coordinates.latitude = 62;

  const pt = new PrayerTimes(coordinates, date, p);
  const st = new SunnahTimes(pt, state.MIDNIGHT_METHOD);
  const midnight = new Date(st.middleOfTheNight.getTime() + state.MIDNIGHT_ADJUSTMENT * 60 * 1000);
  return {ram, t: [pt.fajr, pt.sunrise, pt.dhuhr, pt.asr, pt.sunset, pt.maghrib, pt.isha, midnight, st.lastThirdOfTheNight]};
}

// ---- jeux d'essai ----
const CITIES = {
  lyon: [45.764, 4.8357], paris: [48.8566, 2.3522], makkah: [21.4225, 39.8262],
  jakarta: [-6.2088, 106.8456], montreal: [45.5017, -73.5673], istanbul: [41.0082, 28.9784],
  oslo: [59.9139, 10.7522], tromso: [69.6492, 18.9553], svalbard: [78.2232, 15.6267],
  santiago: [-33.4489, -70.6693],
};
const DEFAULT = {
  HIGH_LATITUDE_RULE: undefined, ASR_CALCULATION: 'shafi', SHAFAQ: 'general', POLAR_RESOLUTION: 'Unresolved',
  MIDNIGHT_METHOD: 'SunsetToFajr', ROUNDING_METHOD: undefined,
  FAJR_ANGLE_OVERRIDE: undefined, ISHA_ANGLE_OVERRIDE: undefined, MAGHRIB_ANGLE_OVERRIDE: undefined, ISHA_INTERVAL_OVERRIDE: undefined,
  FAJR_ADJUSTMENT: 0, SUNRISE_ADJUSTMENT: 0, DHUHR_ADJUSTMENT: 0, ASR_ADJUSTMENT: 0, SUNSET_ADJUSTMENT: 0,
  MAGHRIB_ADJUSTMENT: 0, ISHA_ADJUSTMENT: 0, MIDNIGHT_ADJUSTMENT: 0, HIJRI_DATE_ADJUSTMENT: 0,
};
const cases = [];
const add = (city, method, extra = {}) =>
  cases.push({id: cases.length, city, ...DEFAULT, lat: CITIES[city][0], long: CITIES[city][1], CALCULATION_METHOD_KEY: method, ...extra});

const methods = Object.keys(M);
for (const c of ['lyon', 'paris', 'makkah', 'jakarta', 'montreal', 'istanbul', 'oslo', 'santiago']) for (const m of methods) add(c, m);
for (const m of methods) add('lyon', m, {ASR_CALCULATION: 'hanafi'});
for (const c of ['oslo', 'paris']) for (const r of ['middleofthenight', 'seventhofthenight', 'twilightangle'])
  for (const m of ['MuslimWorldLeague', 'France', 'France18', 'Egyptian', 'UmmAlQura', 'Jafari']) add(c, m, {HIGH_LATITUDE_RULE: r});
for (const c of ['lyon', 'oslo', 'jakarta', 'santiago']) for (const s of ['general', 'ahmer', 'abyad']) add(c, 'MoonsightingCommittee', {SHAFAQ: s});
for (const c of ['tromso', 'svalbard']) for (const pr of ['Unresolved', 'AqrabBalad', 'AqrabYaum'])
  for (const m of ['MuslimWorldLeague', 'France', 'Turkey', 'UmmAlQura', 'MoonsightingCommittee', 'Tehran']) add(c, m, {POLAR_RESOLUTION: pr});
for (const r of ['up', 'none', 'nearest']) for (const m of ['France', 'Singapore']) add('lyon', m, {ROUNDING_METHOD: r});
add('lyon', 'France', {FAJR_ANGLE_OVERRIDE: 13.5, ISHA_ANGLE_OVERRIDE: 0, MAGHRIB_ANGLE_OVERRIDE: 3});
add('lyon', 'MuslimWorldLeague', {ISHA_INTERVAL_OVERRIDE: 75});
add('lyon', 'UmmAlQura', {ISHA_INTERVAL_OVERRIDE: 100, HIJRI_DATE_ADJUSTMENT: -1});
add('makkah', 'UmmAlQura', {HIJRI_DATE_ADJUSTMENT: 2});
add('lyon', 'France', {FAJR_ADJUSTMENT: 2, SUNRISE_ADJUSTMENT: -1, DHUHR_ADJUSTMENT: 3, ASR_ADJUSTMENT: -2, SUNSET_ADJUSTMENT: 1,
  MAGHRIB_ADJUSTMENT: 4, ISHA_ADJUSTMENT: 5, MIDNIGHT_ADJUSTMENT: 10, MIDNIGHT_METHOD: 'SunsetToSunrise'});
add('oslo', 'MuslimWorldLeague', {MIDNIGHT_METHOD: 'SunsetToSunrise', FAJR_ADJUSTMENT: -3});

fs.mkdirSync(OUT, {recursive: true});
fs.writeFileSync(path.join(OUT, 'cases.json'), JSON.stringify(cases, null, 0));
const COLS = ['id', 'lat', 'long', 'CALCULATION_METHOD_KEY', 'HIGH_LATITUDE_RULE', 'ASR_CALCULATION', 'SHAFAQ',
  'POLAR_RESOLUTION', 'MIDNIGHT_METHOD', 'ROUNDING_METHOD', 'FAJR_ANGLE_OVERRIDE', 'ISHA_ANGLE_OVERRIDE',
  'MAGHRIB_ANGLE_OVERRIDE', 'ISHA_INTERVAL_OVERRIDE', 'FAJR_ADJUSTMENT', 'SUNRISE_ADJUSTMENT', 'DHUHR_ADJUSTMENT',
  'ASR_ADJUSTMENT', 'SUNSET_ADJUSTMENT', 'MAGHRIB_ADJUSTMENT', 'ISHA_ADJUSTMENT', 'MIDNIGHT_ADJUSTMENT', 'HIJRI_DATE_ADJUSTMENT'];
fs.writeFileSync(path.join(OUT, 'cases.tsv'),
  cases.map(c => COLS.map(k => (c[k] === undefined ? '' : c[k])).join('\t')).join('\n') + '\n');
const lines = [];
const start = new Date(2026, 0, 1);
for (const c of cases) {
  for (let d = new Date(start.valueOf()); d.getFullYear() < 2028; d = addDays(d, 1)) {
    const {ram, t} = calculate(c, d);
    const iso = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    lines.push([c.id, iso, ram ? 1 : 0, ...t.map(x => (isNaN(x.valueOf()) ? 'NaN' : x.valueOf()))].join('\t'));
  }
}
fs.writeFileSync(path.join(OUT, 'times.tsv'), lines.join('\n') + '\n');
console.log(`${cases.length} cas, ${lines.length} jours`);
