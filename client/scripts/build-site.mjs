// Builds BOTH apps for ONE domain:  <domain>/user  (customer site)  and  <domain>/merchant  (merchant portal).
// Output: dist/site/{user,merchant,images}. Each app is built with its own <base href>, so every route and asset is prefixed.
// Needs API_URL (and optionally CUSTOMER_URL / MERCHANT_URL = https://<domain>/user and https://<domain>/merchant).
import { execSync } from 'node:child_process';
import fs from 'node:fs';

const run = (cmd) => execSync(cmd, { stdio: 'inherit' });
const root = (name) => (fs.existsSync(`dist/${name}/browser`) ? `dist/${name}/browser` : `dist/${name}`);

run('node scripts/set-api-url.mjs');
for (const d of ['dist/_user', 'dist/_merchant', 'dist/site']) fs.rmSync(d, { recursive: true, force: true });

run('npx ng build --base-href /user/ --output-path dist/_user');
run('npx ng build --configuration merchant --base-href /merchant/ --output-path dist/_merchant');

fs.mkdirSync('dist/site', { recursive: true });
fs.cpSync(root('_user'), 'dist/site/user', { recursive: true });
fs.cpSync(root('_merchant'), 'dist/site/merchant', { recursive: true });
// Shared images are referenced with absolute paths (/images/...), including from the database, so they also live at the domain root.
fs.cpSync(`${root('_user')}/images`, 'dist/site/images', { recursive: true });
console.log('Built dist/site: /user, /merchant, /images');
