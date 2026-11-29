// Two portals, one backend: what the merchant does appears on the customer's OPEN page by itself, and what the customer
// does appears on the merchant's OPEN page by itself (pop-up + auto-refreshing list). No page is reloaded after setup.
// Run:  E2E_BASE_URL=<customer site> E2E_MERCHANT_URL=<merchant site> E2E_API_URL=<api> E2E_ADMIN_EMAIL=... E2E_ADMIN_PASSWORD=... node e2e/sync.e2e.mjs
import { chromium } from 'playwright-core';
import fs from 'node:fs';

const BASE = process.env.E2E_BASE_URL ?? 'http://localhost:4200';
const MERCHANT = process.env.E2E_MERCHANT_URL ?? 'http://localhost:4300';
const API = process.env.E2E_API_URL ?? 'http://localhost:8080/api';
const EMAIL = process.env.E2E_ADMIN_EMAIL;
const PASSWORD = process.env.E2E_ADMIN_PASSWORD;
const CHROME = process.env.CHROME_BIN ?? ['C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium'].find((p) => fs.existsSync(p));
const SHOTS = process.env.E2E_SHOTS;
const WAIT = 45000;   // pages re-check every 15 s
if (!EMAIL || !PASSWORD) { console.error('Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD'); process.exit(2); }

let failures = 0;
const check = (name, ok, extra = '') => { console.log((ok ? 'PASS ' : 'FAIL ') + name + (extra ? ' - ' + extra : '')); if (!ok) failures++; };
const shot = async (page, name) => { if (SHOTS) { fs.mkdirSync(SHOTS, { recursive: true }); await page.screenshot({ path: SHOTS + '/' + name + '.png', fullPage: true }); } };
const json = async (res) => (res.status === 204 ? null : res.json());

// ---- API helpers (set-up only: creating bookings quickly, changing one setting)
const login = await json(await fetch(API + '/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: EMAIL, password: PASSWORD }) }));
const auth = { Authorization: 'Bearer ' + login.token, 'Content-Type': 'application/json' };
const services = await json(await fetch(API + '/services'));
const svc = services.find((s) => s.name === "Men's Haircut");
let phoneCounter = Number(String(Date.now()).slice(-4));

async function bookViaApi(label) {
  const phone = '(630) 59' + String(phoneCounter++ % 10) + '-' + String(Date.now()).slice(-4);
  for (let d = 3; d < 30; d++) {
    const date = new Date(Date.now() + d * 86400000).toISOString().slice(0, 10);
    const av = await json(await fetch(API + '/appointments/availability?serviceId=' + svc.id + '&date=' + date));
    if (av.slots && av.slots.length > 5) {
      const slot = av.slots[Math.floor(Math.random() * 4)];
      const res = await fetch(API + '/appointments', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({
        serviceId: svc.id, staffId: null, startsAt: slot.startsAt, fullName: 'Sync ' + label, email: 'sync-e2e@example.com', phone, smsConsent: false, paymentMethod: 'PAY_AT_SALON' }) });
      const body = await json(res);
      if (res.status === 201) return { ref: body.referenceNumber, phone };
    }
  }
  throw new Error('could not create a booking');
}

const browser = await chromium.launch({ executablePath: CHROME, headless: true });
const customer = await (await browser.newContext({ viewport: { width: 1280, height: 900 } })).newPage();
const merchant = await (await browser.newContext({ viewport: { width: 1360, height: 900 } })).newPage();
let settingsBackup = null;

async function customerFind(ref, phone) {
  await customer.goto(BASE + '/appointment/lookup');
  await customer.fill('#l-ref', ref);
  await customer.fill('#l-phone', phone);
  await customer.click('button:has-text("Find appointment")');
  await customer.waitForSelector('.status-panel');
}

try {
  // merchant signs in and keeps its appointments page OPEN
  await merchant.goto(MERCHANT + '/admin/login');
  await merchant.fill('#a-email', EMAIL); await merchant.fill('#a-pass', PASSWORD);
  await merchant.click('button:has-text("Sign in")');
  await merchant.waitForURL('**/admin/dashboard');
  await merchant.goto(MERCHANT + '/admin/appointments');
  await merchant.waitForSelector('table.data');

  // =============================================================== 1. merchant CONFIRMS -> customer's open page updates
  const b1 = await bookViaApi('confirm');
  await customerFind(b1.ref, b1.phone);
  check('customer sees "waiting for the salon to confirm"', (await customer.textContent('.status-panel')).includes('Waiting for the salon to confirm'), b1.ref);

  await merchant.goto(MERCHANT + '/admin/appointments?q=' + b1.ref);
  await merchant.waitForSelector('tr:has-text("' + b1.ref + '")');
  await merchant.click('tr:has-text("' + b1.ref + '") button:has-text("Confirm")');
  await merchant.waitForSelector('tr:has-text("' + b1.ref + '") .badge--CONFIRMED');
  check('merchant confirmed the appointment', true);

  await customer.waitForSelector('text=the salon confirmed your appointment', { timeout: WAIT });   // NO reload of the customer page
  check('customer page updated by itself: "the salon confirmed your appointment"', true);
  check('customer status badge is CONFIRMED and progress moved on', (await customer.locator('.badge--CONFIRMED').count()) >= 1 && (await customer.locator('.status-steps li.is-done').count()) === 2);
  await shot(customer, 's1-customer-confirmed');

  // =============================================================== 2. merchant COMPLETES -> customer updates again
  await merchant.click('tr:has-text("' + b1.ref + '") button:has-text("Complete")');
  await merchant.waitForSelector('#d-amt');
  await merchant.fill('#d-amt', '40');
  await merchant.click('.modal button:has-text("Mark completed")');
  await merchant.waitForSelector('tr:has-text("' + b1.ref + '") .badge--COMPLETED');
  await customer.waitForSelector('text=marked completed', { timeout: WAIT });
  check('customer page updated by itself when the salon marked it completed', (await customer.locator('.badge--COMPLETED').count()) >= 1);

  // =============================================================== 3. CUSTOMER cancels -> merchant's open page pops up + refreshes
  const b2 = await bookViaApi('cancel');
  await merchant.goto(MERCHANT + '/admin/appointments');   // merchant leaves the full list open
  await merchant.waitForSelector('table.data tbody tr');
  await customerFind(b2.ref, b2.phone);
  await customer.click('button:has-text("Cancel appointment")');
  await customer.click('button:has-text("Yes, cancel it")');
  await customer.waitForSelector('.alert--success');
  check('customer cancelled online', true, b2.ref);

  await merchant.waitForSelector('.toast:has-text("Customer cancelled")', { timeout: WAIT });   // NO reload of the merchant page
  check('merchant got a pop-up alert: "Customer cancelled"', (await merchant.textContent('.toast')).includes(b2.ref));
  await shot(merchant, 's2-merchant-toast');
  await merchant.waitForSelector('tr:has-text("' + b2.ref + '") .badge--CANCELLED', { timeout: WAIT });
  check('merchant list refreshed itself and shows it CANCELLED "by customer"', (await merchant.textContent('tr:has-text("' + b2.ref + '")')).includes('by customer'));

  // =============================================================== 4. CUSTOMER asks to cancel INSIDE the policy window -> merchant alerted
  settingsBackup = await json(await fetch(API + '/admin/settings/booking', { headers: auth }));
  await fetch(API + '/admin/settings/booking', { method: 'PUT', headers: auth, body: JSON.stringify({ ...settingsBackup, cancellationMinHoursBefore: 168 }) });
  const b3 = await bookViaApi('late');
  await customerFind(b3.ref, b3.phone);
  await customer.click('button:has-text("Cancel appointment")');
  await customer.click('button:has-text("Yes, cancel it")');
  await customer.waitForSelector('.alert--error');
  check('customer is told the salon has been informed (online cancel is refused inside the window)', (await customer.textContent('.alert--error')).includes('let the salon know'));
  await merchant.waitForSelector('.toast:has-text("Cancellation requested")', { timeout: WAIT });
  check('merchant got a pop-up alert: "Cancellation requested"', (await merchant.textContent('.toast')).includes(b3.ref));
  await shot(merchant, 's3-merchant-cancel-request');
} catch (e) {
  failures++;
  console.error('E2E aborted:', e.message);
  await shot(merchant, 'sync-failure-merchant');
  await shot(customer, 'sync-failure-customer');
} finally {
  if (settingsBackup) await fetch(API + '/admin/settings/booking', { method: 'PUT', headers: auth, body: JSON.stringify(settingsBackup) });   // restore the cancellation window
}
await browser.close();
console.log(failures === 0 ? '\nSYNC E2E PASSED' : '\nSYNC E2E FAILED (' + failures + ' failing)');
process.exit(failures === 0 ? 0 : 1);
