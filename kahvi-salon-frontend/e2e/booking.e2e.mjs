// End-to-end test: real browser -> Angular -> Spring Boot -> PostgreSQL.
// Prereqs: backend on :8080 (with at least one specialist and an admin user), frontend on :4200.
// Run:  E2E_ADMIN_EMAIL=... E2E_ADMIN_PASSWORD=... npm run e2e
import { chromium } from 'playwright-core';
import fs from 'node:fs';

const BASE = process.env.E2E_BASE_URL ?? 'http://localhost:4200';
// The merchant portal is a SEPARATE site (own address); it shares the backend/database with the customer site.
const MERCHANT = process.env.E2E_MERCHANT_URL ?? 'http://localhost:4300';
const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL;
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD;
const CHROME =
  process.env.CHROME_BIN ??
  ['C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium'].find((p) => fs.existsSync(p));
const SHOTS = process.env.E2E_SHOTS; // optional directory for screenshots

if (!ADMIN_EMAIL || !ADMIN_PASSWORD) {
  console.error('Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
  process.exit(2);
}

let failures = 0;
const norm = (s) => s.replace(/\s+/g, ' ');
const check = (name, ok, extra = '') => {
  console.log((ok ? 'PASS ' : 'FAIL ') + name + (extra ? ' - ' + extra : ''));
  if (!ok) failures++;
};
const shot = async (page, name) => {
  if (!SHOTS) return;
  fs.mkdirSync(SHOTS, { recursive: true });
  await page.screenshot({ path: SHOTS + '/' + name + '.png', fullPage: true });
};

const browser = await chromium.launch({ executablePath: CHROME, headless: true });
const page = await (await browser.newContext({ viewport: { width: 1360, height: 900 } })).newPage();
const consoleErrors = [];
page.on('console', (m) => {
  if (m.type() === 'error') consoleErrors.push(m.text());
});

try {
  // ---------------------------------------------------------------- public site
  await page.goto(BASE + '/');
  await page.waitForSelector('.hero h1');
  check('home hero headline', (await page.textContent('.hero h1')).includes('Your Beauty, Your Style, Your Confidence.'));
  await page.waitForSelector('.service-card');
  check('home shows services loaded from the API', (await page.locator('.service-card').count()) >= 3);
  await shot(page, '01-home');

  await page.goto(BASE + '/services');
  await page.waitForSelector('.service-card');
  check('services page has category filter pills (All + 7 beauty categories)', (await page.locator('.tab').count()) === 8);
  check('services page shows all 21 services in one grid', (await page.locator('.service-card').count()) === 21);
  await page.click('.tab:text-is("Nails")');
  check('choosing a category pill filters the grid (Nails = 3 services)', (await page.locator('.service-card').count()) === 3);
  check('every card has a duration badge and a Book button', (await page.locator('.service-card__badge').count()) === 3 && (await page.locator('.service-card a:has-text("Book Appointment")').count()) === 3);
  await page.click('.tab:has-text("All")');
  check('unpriced services say "Contact salon for pricing"', (await page.locator('.price--none').first().textContent()).includes('Contact salon for pricing'));
  await shot(page, '02-services');

  await page.goto(BASE + '/contact');
  await page.waitForSelector('iframe.map-frame');
  check('contact page has Call Now and a map', (await page.locator('a:has-text("Call Now")').count()) === 1);
  await page.fill('#c-email', 'not-an-email');
  await page.click('button:has-text("Send message")');
  check('contact form validation shows errors', (await page.locator('.field__error').count()) >= 2);
  await shot(page, '03-contact');

  await page.goto(BASE + '/admin/login');
  await page.waitForSelector('text=Page not found');
  check('the customer site has no admin login (it lives on the merchant portal)', true);
  await page.goto(MERCHANT + '/');
  await page.waitForURL('**/admin/login**');
  check('the merchant portal root sends signed-out visitors to its login', true);

  // ---------------------------------------------------------------- booking wizard
  await page.goto(BASE + '/book');
  await page.waitForSelector('.option-card');
  await page.click(".option-card:has(strong:text-is(\"Hair Cut\"))");
  await page.click('button:has-text("Continue")');
  await page.waitForSelector('.option-card:has-text("Any available specialist")');
  check('step 2 offers Any available specialist', (await page.locator('.option-card:has-text("Any available specialist")').count()) === 1);
  await page.click('.option-card:has-text("Any available specialist")');
  await page.click('button:has-text("Continue")');

  await page.waitForSelector('.calendar__day');
  check('past dates are disabled in the calendar', (await page.locator('.calendar__day[disabled]').count()) > 0);
  let picked = false;
  for (let i = 0; i < 20 && !picked; i++) {
    const days = page.locator('.calendar__day:not([disabled])');
    if (i >= (await days.count())) break;
    await days.nth(i).click();
    await page.waitForTimeout(600);
    if ((await page.locator('.slot').count()) > 0) picked = true;
  }
  check('time slots are loaded from the backend', picked);
  await shot(page, '04-booking-datetime');
  const slotLabel = (await page.locator('.slot').first().textContent()).trim();
  await page.locator('.slot').first().click();
  await page.click('button:has-text("Continue")');

  await page.click('button:has-text("Confirm booking")');
  await page.waitForSelector('.field__error');
  check('details form blocks an empty submit', (await page.locator('.field__error').count()) >= 3);

  const stamp = String(Date.now()).slice(-6);
  const phone = '(630) 55' + stamp.slice(0, 1) + '-' + stamp.slice(1, 5) + '';
  await page.fill('#b-name', 'E2E Customer');
  await page.fill('#b-email', 'e2e@example.com');
  await page.fill('#b-phone', phone);
  await page.check('#b-sms');
  await shot(page, '05-booking-details');
  await page.click('button:has-text("Confirm booking")');

  await page.waitForURL('**/booking/confirmation');
  await page.waitForSelector('.confirm-card__ref');
  const ref = (await page.textContent('.confirm-card__ref')).trim();
  check('confirmation shows a reference number', /^KH-[A-Z0-9]{8}$/.test(ref), ref);
  const detailText = await page.textContent('.detail-list');
  check('confirmation shows service, PENDING status and the chosen time', norm(detailText).includes("Hair Cut") && detailText.includes('PENDING') && norm(detailText).includes(norm(slotLabel)));
  await shot(page, '06-confirmation');

  // ---------------------------------------------------------------- secure lookup
  await page.goto(BASE + '/appointment/lookup');
  await page.fill('#l-ref', ref);
  await page.fill('#l-phone', '(630) 555-0000');
  await page.click('button:has-text("Find appointment")');
  await page.waitForSelector('.alert--error');
  check('lookup with the wrong phone is refused', (await page.locator('.confirm-card').count()) === 0);
  await page.fill('#l-phone', phone);
  await page.click('button:has-text("Find appointment")');
  await page.waitForSelector('.confirm-card .detail-list');
  check('lookup with the correct phone shows the appointment', (await page.textContent('.confirm-card')).includes(ref));

  // ---------------------------------------------------------------- admin protection + login
  await page.goto(MERCHANT + '/admin/appointments');
  await page.waitForURL('**/admin/login**');
  check('admin route redirects to login when signed out', page.url().includes('/admin/login'));
  await page.fill('#a-email', ADMIN_EMAIL);
  await page.fill('#a-pass', 'wrong-password');
  await page.click('button:has-text("Sign in")');
  await page.waitForSelector('.alert--error');
  check('bad credentials show an error', true);
  await page.fill('#a-pass', ADMIN_PASSWORD);
  await page.click('button:has-text("Sign in")');
  await page.waitForURL('**/admin/appointments');
  await page.waitForSelector('table.data');
  check('login returns to the originally requested admin page', page.url().endsWith('/admin/appointments'));

  // ---------------------------------------------------------------- admin sees + confirms the booking
  await page.fill('#f-q', ref);
  await page.click('button:has-text("Search")');
  await page.waitForSelector('tr:has-text("' + ref + '")');
  check('admin sees the new booking', true);
  await shot(page, '07-admin-appointments');
  await page.click('tr:has-text("' + ref + '") button:has-text("Confirm")');
  await page.waitForSelector('tr:has-text("' + ref + '") .badge--CONFIRMED');
  check('admin confirm updates status to CONFIRMED', true);

  // ---------------------------------------------------------------- new-booking alert (bell) + customers
  await page.waitForSelector('.bell__badge');
  await page.click('.bell__btn');
  await page.waitForSelector('.bell__item');
  check('bell shows an alert for the new booking', (await page.locator('.bell__item:has-text("' + ref + '")').count()) >= 1);
  await shot(page, '07b-admin-bell');
  await page.click('.bell__item:has-text("' + ref + '")');
  await page.waitForURL('**/admin/appointments?q=' + ref);
  await page.waitForSelector('tr:has-text("' + ref + '")');
  check('clicking the alert opens that booking', true);

  await page.goto(MERCHANT + '/admin/customers');
  await page.waitForSelector('table.data');
  await page.fill('#cu-q', 'E2E Customer');
  await page.click('button:has-text("Search")');
  await page.waitForSelector('tr:has-text("E2E Customer")');
  check('customer was saved and is listed in Customers', true);
  await page.click('tr:has-text("E2E Customer") button:has-text("View")');
  await page.waitForSelector('#cu-notes');
  await page.fill('#cu-notes', 'E2E note: prefers mornings');
  await page.click('button:has-text("Save notes")');
  await page.waitForSelector('.alert--success');
  check('customer notes can be saved', true);
  check('customer history shows the booking', (await page.textContent('.modal')).includes(ref));
  await shot(page, '07c-admin-customer');

  // ---------------------------------------------------------------- SMS log (mock provider)
  await page.goto(MERCHANT + '/admin/inbox');
  await page.click('button:has-text("SMS log")');
  await page.waitForSelector('table.data tr:has-text("' + ref + '")');
  const rows = await page.locator('tr:has-text("' + ref + '")').allTextContents();
  check('SMS log has BOOKED and CONFIRMED entries', rows.some((r) => r.includes('BOOKED')) && rows.some((r) => r.includes('CONFIRMED')));
  await shot(page, '08-admin-sms');

  await page.goto(MERCHANT + '/admin/dashboard');
  await page.waitForSelector('.stat');
  check('dashboard shows 8 stat tiles', (await page.locator('.stat').count()) === 8);
  await shot(page, '09-admin-dashboard');

  await page.click('button:has-text("Sign out")');
  await page.waitForURL('**/admin/login**');
  await page.goto(MERCHANT + '/admin/dashboard');
  await page.waitForURL('**/admin/login**');
  check('signing out re-protects admin routes', true);

  // ---------------------------------------------------------------- responsive
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto(BASE + '/');
  await page.waitForSelector('.nav-toggle');
  await page.click('.nav-toggle');
  await page.waitForSelector('.nav.is-open', { state: 'visible' });
  check('mobile menu opens', true);
  await shot(page, '10-mobile-home');

  const unexpected = consoleErrors.filter((e) => !/favicon|fonts\.g|ERR_BLOCKED|Failed to load resource/i.test(e));
  check('no unexpected browser console errors', unexpected.length === 0, unexpected.join(' | '));
} catch (e) {
  failures++;
  console.error('E2E aborted:', e.message);
  await shot(page, 'failure');
}
await browser.close();
console.log(failures === 0 ? '\nE2E PASSED' : '\nE2E FAILED (' + failures + ' failing)');
process.exit(failures === 0 ? 0 : 1);
