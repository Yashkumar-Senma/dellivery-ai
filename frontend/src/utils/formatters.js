export function formatNumber(value) {
  if (value === null || value === undefined) return '-';

  const number = Number(value);

  return Number.isFinite(number)
    ? new Intl.NumberFormat('en-IN').format(number)
    : '-';
}

export function formatCurrency(value) {
  if (value === null || value === undefined) return '-';

  const number = Number(value);

  if (!Number.isFinite(number)) return '-';

  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(number);
}

export function formatDateTime(value) {
  if (!value) return '-';

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return '-';

  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
    timeZone: 'Asia/Kolkata',
  }).format(date);
}

export function formatLabel(value) {
  if (!value) return 'Unknown';

  return String(value)
    .toLowerCase()
    .replace(/[_-]+/g, ' ')
    .replace(/\b\w/g, char => char.toUpperCase());
}

export function formatLanguage(value) {
  const languages = {
    en: 'English',
    hi: 'Hindi',
    hinglish: 'Hinglish',
    ta: 'Tamil',
  };

  return languages[String(value).toLowerCase()]
    || formatLabel(value);
}