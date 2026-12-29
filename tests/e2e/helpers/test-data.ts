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
