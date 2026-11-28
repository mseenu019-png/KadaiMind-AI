export function inr(paise) {
  if (paise === null || paise === undefined) return '—';
  const cents = Number(paise);
  return new Intl.NumberFormat('en-IN', {
    style: 'currency', currency: 'INR', maximumFractionDigits: cents % 100 ? 2 : 0, minimumFractionDigits: cents % 100 ? 2 : 0,
  }).format(cents / 100);
}

export function toPaise(value) {
  const raw = String(value).trim().replace(/^₹\s*/, '').replaceAll(',', '');
  if (!/^\d+(?:\.\d{1,2})?$/.test(raw)) return undefined;
  const [whole, cents = ''] = raw.split('.');
  const n = Number(whole) * 100 + Number(cents.padEnd(2, '0'));
  return n >= 1 && n <= 100000000 ? n : undefined;
}

/** @param {string|null|undefined} value @param {Intl.DateTimeFormatOptions} options */
export function businessDate(value, options = {day: 'numeric', month: 'short'}) {
  if (!value) return '—';
  return new Intl.DateTimeFormat('en-IN', {...options, timeZone:'Asia/Kolkata'}).format(new Date(value.length === 10 ? value + 'T12:00:00+05:30' : value));
}

export function normalizeCommand(value) {
  return value.normalize('NFKC').toLocaleLowerCase().trim().replace(/[.?!।]+$/, '').trim();
}

export function upsertOperations(current, incoming) {
  const byId = new Map(current.map(item => [item.id, item]));
  for (const item of incoming) byId.set(item.id, item);
  return [...byId.values()];
}
