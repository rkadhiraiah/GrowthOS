import { randomUUID } from 'node:crypto';

export function uniqueId(): string {
  return randomUUID().slice(0, 8);
}

export function uniquePhone(): string {
  const num = parseInt(randomUUID().replace(/-/g, '').slice(0, 9), 16) % 899_999_999;
  const tail = String(100_000_000 + num).slice(0, 9);
  return `+919${tail}`;
}

export function makeTestUser(prefix = 'e2e') {
  const id = uniqueId();
  return {
    id,
    fullName: `Owner ${id}`,
    email: `${prefix}-${id}@growthos.local`,
    password: `StrongE2E!${id}`,
    businessName: `Clinic ${id}`,
    phone: uniquePhone(),
  };
}

/**
 * Computes YYYY-MM-DD and ISO day-of-week (1=Mon..7=Sun) in the business timezone
 * so E2E fixtures never drift from server-side LocalDate.now(ZoneId.of(businessTz)).
 */
export function businessDatePlusDays(
  timeZone = 'Asia/Kolkata',
  daysToAdd = 1,
  now: Date = new Date(),
): { dateStr: string; isoDow: number } {
  const todayStr = new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(now);
  const [y, m, d] = todayStr.split('-').map(Number);
  const target = new Date(Date.UTC(y, m - 1, d + daysToAdd));
  const dateStr = target.toISOString().slice(0, 10);
  const jsDay = target.getUTCDay();
  const isoDow = jsDay === 0 ? 7 : jsDay;
  return { dateStr, isoDow };
}
