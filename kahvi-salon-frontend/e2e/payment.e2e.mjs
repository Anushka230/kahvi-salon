// End-to-end: online payment (MOCK gateway), customer cancellation, refund flow, and in-salon payment methods.
// Needs the backend started with the MOCK payment gateway (dev profile, or PAYMENTS_MOCK=true) and the frontend on :4200.
// Run:  E2E_ADMIN_EMAIL=... E2E_ADMIN_PASSWORD=... node e2e/payment.e2e.mjs
import { chromium } from 'playwright-core';
import fs from 'node:fs';

const BASE = process.env.E2E_BASE_URL ?? 'http://localhost:4200';
// The merchant portal is a SEPARATE site (own address); it shares the backend/database with the customer site.
const MERCHANT = process.env.E2E_MERCHANT_URL ?? 'http://localhost:4300';
const API = process.env.E2E_API_URL ?? 'http://localhost:8080/api';
const EMAIL = process.env.E2E_ADMIN_EMAIL;
const PASSWORD = process.env.E2E_ADMIN_PASSWORD;
const CHROME = process.env.CHROME_BIN ?? ['C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium'].find((p) => fs.existsSync(p));
const SHOTS = process.env.E2E_SHOTS;
if (!EMAIL || !PASSWORD) { console.error('Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD'); process.exit(2); }

let failures = 0;
const check = (name, ok, extra = '') => { console.log((ok ? 'PASS ' : 'FAIL ') + name + (extra ? ' - ' + extra : '')); if (!ok) failures++; };
const norm = (s) => s.replace(/\s+/g, ' ');
const shot = async (page, name) => { if (SHOTS) { fs.mkdirSync(SHOTS, { recursive: true }); await page.screenshot({ path: SHOTS + '/' + name + '.png', fullPage: true }); } };

// ---- admin API helpers (to give one service a price for the test, and restore it afterwards)
const login = await (await fetch(API + '/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: EMAIL, password: PASSWORD }) })).json();
const auth = { Authorization: 'Bearer ' + login.token, 'Content-Type': 'application/json' };
const services = await (await fetch(API + '/admin/services', { headers: auth })).json();
const svc = services.find((s) => s.name === "Men's Haircut");
const putService = (price) => fetch(API + '/admin/services/' + svc.id, { method: 'PUT', headers: auth, body: JSON.stringify({
  categoryId: svc.categoryId, name: svc.name, description: svc.description, price, durationMinutes: svc.durationMinutes, imageUrl: svc.imageUrl, active: svc.active, sortOrder: svc.sortOrder }) });
const originalPrice = svc.price;
await putService(40);

const browser = await chromium.launch({ executablePath: CHROME, headless: true });
const ctx = await browser.newContext({ viewport: { width: 1360, height: 900 } });
const page = await ctx.newPage();
page.on('dialog', (d) => d.accept());   // the "Mark refunded" confirmation

/** Picks the first day (a few days ahead, so the 24h cancellation window is respected) that has bookable times; moves to later months if needed. */
async function pickBookableDay(pg) {
  for (let month = 0; month < 3; month++) {
    const days = pg.locator('.calendar__day:not([disabled])');
    const n = await days.count();
    for (let i = month === 0 ? 3 : 0; i < n; i++) {
      await days.nth(i).click();
      await pg.waitForTimeout(600);
      if ((await pg.locator('.slot').count()) > 0) return true;
    }
    await pg.click('[aria-label="Next month"]');
    await pg.waitForTimeout(250);
  }
  return false;
}

async function book({ online, phone, name }) {
  await page.goto(BASE + '/book');
  await page.waitForSelector('.option-card');
  await page.click(".option-card:has(strong:text-is(\"Men's Haircut\"))");
  await page.click('button:has-text("Continue")');
  await page.waitForSelector('.option-card:has-text("Any available stylist")');
  await page.click('.option-card:has-text("Any available stylist")');
  await page.click('button:has-text("Continue")');
  await page.waitForSelector('.calendar__day');
  if (!(await pickBookableDay(page))) throw new Error('no bookable day found');
  await page.locator('.slot').nth(Math.floor(Math.random() * 3)).click();
  await page.click('button:has-text("Continue")');
  await page.fill('#b-name', name);
  await page.fill('#b-email', 'pay-e2e@example.com');
  await page.fill('#b-phone', phone);
  if (online) {
    await page.waitForSelector('#pay-online', { state: 'attached' });
    await page.click('label:has(#pay-online)');
    await page.click('button:has-text("Confirm & pay")');
  } else {
    await page.click('button:has-text("Confirm booking")');
  }
}

const stamp = String(Date.now()).slice(-6);
const phone1 = '(630) 56' + stamp.slice(0, 1) + '-' + stamp.slice(1, 5);
const phone2 = '(630) 57' + stamp.slice(0, 1) + '-' + stamp.slice(1, 5);
let ref1, ref2;

try {
  // ============================================================ 1. customer pays online
  await book({ online: true, phone: phone1, name: 'Pay Online E2E' });
  await page.waitForURL('**/pay/mock**');
  check('online booking sends the customer to the (mock) payment page', true);
  await shot(page, 'p1-mock-checkout');
  await page.click('button:has-text("Simulate successful payment")');
  await page.waitForURL('**/booking/confirmation**');
  await page.waitForSelector('.confirm-card__ref');
  ref1 = (await page.textContent('.confirm-card__ref')).trim();
  await page.waitForSelector('text=Booking & payment received');
  check('confirmation shows the payment as received', norm(await page.textContent('.detail-list')).includes('Paid online by card'), ref1);
  await shot(page, 'p2-confirmation-paid');

  // ============================================================ 2. admin sees method + status + alert
  await page.goto(MERCHANT + '/admin/login');
  await page.fill('#a-email', EMAIL); await page.fill('#a-pass', PASSWORD);
  await page.click('button:has-text("Sign in")');
  await page.waitForURL('**/admin/dashboard');
  await page.goto(MERCHANT + '/admin/appointments?q=' + ref1);
  await page.waitForSelector('tr:has-text("' + ref1 + '")');
  const row1 = norm(await page.textContent('tr:has-text("' + ref1 + '")'));
  check('admin sees payment mode "Online card" and status PAID', row1.includes('Online card') && row1.includes('PAID') && row1.includes('via Online (card)'));
  await shot(page, 'p3-admin-paid');
  await page.click('.bell__btn');
  await page.waitForSelector('.bell__item');
  check('admin got a "Payment received" alert', (await page.locator('.bell__item:has-text("Payment received ' + ref1 + '")').count()) >= 1);

  // ============================================================ 3. customer cancels -> admin sees it
  await page.goto(BASE + '/appointment/lookup');
  await page.fill('#l-ref', ref1); await page.fill('#l-phone', phone1);
  await page.click('button:has-text("Find appointment")');
  await page.waitForSelector('.confirm-card .detail-list');
  await page.click('button:has-text("Cancel appointment")');
  await page.click('button:has-text("Yes, cancel it")');
  await page.waitForSelector('.alert--success');
  check('customer is told the salon will refund the online payment', (await page.textContent('.alert--success')).includes('refund'));

  await page.goto(MERCHANT + '/admin/appointments?q=' + ref1);
  await page.waitForSelector('tr:has-text("' + ref1 + '") .badge--CANCELLED');
  const row2 = norm(await page.textContent('tr:has-text("' + ref1 + '")'));
  check('admin sees the booking as CANCELLED, by customer, with REFUND_DUE', row2.includes('CANCELLED') && row2.includes('by customer') && row2.includes('REFUND_DUE'));
  await page.click('.bell__btn');
  await page.waitForSelector('.bell__item');
  check('admin got a "Cancelled by customer ... REFUND DUE" alert', (await page.locator('.bell__item:has-text("Cancelled by customer ' + ref1 + '")').count()) >= 1);
  await shot(page, 'p4-admin-cancelled-refund');
  await page.keyboard.press('Escape');
  await page.click('tr:has-text("' + ref1 + '") button:has-text("Mark refunded")');
  await page.waitForSelector('tr:has-text("' + ref1 + '") .badge--REFUNDED');
  check('admin can mark the refund as done', true);

  // ============================================================ 4. pay at salon, admin records the method
  const guest = await browser.newContext({ viewport: { width: 1360, height: 900 } });
  const gp = await guest.newPage();
  const keep = page;
  // (use a fresh customer context so the admin session is not involved)
  await gp.goto(BASE + '/book');
  await gp.waitForSelector('.option-card');
  await gp.click(".option-card:has(strong:text-is(\"Men's Haircut\"))");
  await gp.click('button:has-text("Continue")');
  await gp.waitForSelector('.option-card:has-text("Any available stylist")');
  await gp.click('.option-card:has-text("Any available stylist")');
  await gp.click('button:has-text("Continue")');
  await gp.waitForSelector('.calendar__day');
  if (!(await pickBookableDay(gp))) throw new Error('no bookable day found (guest)');
  await gp.locator('.slot').nth(5).click();
  await gp.click('button:has-text("Continue")');
  await gp.fill('#b-name', 'Pay Salon E2E'); await gp.fill('#b-email', 'pay-e2e@example.com'); await gp.fill('#b-phone', phone2);
  check('pay-at-salon is selected by default', await gp.locator('#pay-salon').isChecked());
  await gp.click('button:has-text("Confirm booking")');
  await gp.waitForSelector('.confirm-card__ref');
  ref2 = (await gp.textContent('.confirm-card__ref')).trim();
  check('pay-at-salon confirmation shows "Pay at the salon"', norm(await gp.textContent('.detail-list')).includes('Pay at the salon'), ref2);
  await guest.close();

  await keep.goto(MERCHANT + '/admin/appointments?q=' + ref2);
  await keep.waitForSelector('tr:has-text("' + ref2 + '")');
  const row3 = norm(await keep.textContent('tr:has-text("' + ref2 + '")'));
  check('admin sees payment mode "At the salon", UNPAID', row3.includes('At the salon') && row3.includes('UNPAID'));
  await keep.click('tr:has-text("' + ref2 + '") button:has-text("Complete")');
  await keep.waitForSelector('#d-method');
  await keep.fill('#d-amt', '40');
  await keep.selectOption('#d-method', 'CARD');
  await shot(keep, 'p5-admin-complete');
  await keep.click('.modal button:has-text("Mark completed")');
  await keep.waitForSelector('tr:has-text("' + ref2 + '") .badge--COMPLETED');
  const row4 = norm(await keep.textContent('tr:has-text("' + ref2 + '")'));
  check('admin sees the in-salon payment recorded as PAID via Card (in salon)', row4.includes('PAID') && row4.includes('via Card (in salon)'));
  await shot(keep, 'p6-admin-instore-paid');
} catch (e) {
  failures++;
  console.error('E2E aborted:', e.message);
  await shot(page, 'p-failure');
} finally {
  await putService(originalPrice);   // restore the service price
}
await browser.close();
console.log(failures === 0 ? '\nPAYMENT E2E PASSED' : '\nPAYMENT E2E FAILED (' + failures + ' failing)');
process.exit(failures === 0 ? 0 : 1);
