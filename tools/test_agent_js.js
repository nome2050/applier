// Headless-Chromium test of assets/ap_agent.js against the sample forms.  Run: node tools/test_agent_js.js
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path'), assert = require('assert');
const assets = path.join(__dirname, '../app/src/main/assets');
const helper = fs.readFileSync(path.join(assets, 'ap_agent.js'), 'utf8');

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  await page.goto('file://' + path.join(assets, 'sample_form.html'));
  await page.evaluate(helper);
  const call = (expr) => page.evaluate(`JSON.stringify(${expr})`).then(JSON.parse);

  // step 1
  let f = await call('__ap.readFields()');
  assert.deepStrictEqual(f.map(x => x.label), ['First name', 'Last name', 'Email', 'Phone', 'Current location (city)', 'LinkedIn profile']);
  assert.strictEqual(f[0].required, true); assert.strictEqual(f[3].required, false);
  assert.strictEqual(await call('__ap.advance()'), 'INVALID', 'must not advance with empty required fields');
  const vals = ['Alex', 'Morgan', 'alex@example.com', '555 010 7788', 'Austin', 'https://linkedin.com/in/alex'];
  for (let i = 0; i < f.length; i++) assert.ok(await call(`__ap.fill(${JSON.stringify(f[i].id)}, ${JSON.stringify(vals[i])})`));
  assert.strictEqual(await call('__ap.advance()'), 'NEXT');

  // step 2
  f = await call('__ap.readFields()');
  const by = (l) => f.find(x => x.label.startsWith(l));
  assert.strictEqual(by('Resume').type, 'FILE');
  assert.deepStrictEqual(by('Notice').options, ['Immediately', '2 weeks', '1 month', '3 months']);
  const auth = by('Are you legally'); assert.strictEqual(auth.type, 'RADIO'); assert.deepStrictEqual(auth.options, ['Yes', 'No']);
  await call(`__ap.fill(${JSON.stringify(by('Current company').id)}, "Globex")`);
  await call(`__ap.fill(${JSON.stringify(by('Years').id)}, "6")`);
  assert.ok(await call(`__ap.attachFile(${JSON.stringify(by('Resume').id)}, "resume.pdf", "${Buffer.from('%PDF-1.4 test').toString('base64')}")`));
  assert.ok(await call(`__ap.fill(${JSON.stringify(auth.id)}, "Yes")`));
  assert.ok(await call(`__ap.fill(${JSON.stringify(by('Will you now').id)}, "No")`));
  assert.ok(await call(`__ap.fill(${JSON.stringify(by('Notice').id)}, "1 month")`));
  assert.strictEqual(await call('__ap.advance()'), 'NEXT');

  // step 3: unknown essay question stays required & unanswered, advance refuses
  f = await call('__ap.readFields()');
  assert.deepStrictEqual(f.map(x => [x.label, x.required]), [['Cover letter', false], ["What is a project you're proudest of, and why?", true]]);
  assert.strictEqual(await call('__ap.advance()'), 'INVALID');
  await call(`__ap.fill(${JSON.stringify(f[1].id)}, "Rebuilt our offline sync engine.")`);
  assert.strictEqual(await call('__ap.advance()'), 'REVIEW', 'final page is never auto-clicked by advance()');
  assert.ok(await call('__ap.submit()'));
  assert.ok(await call('__ap.confirmed()'));
  const sub = await page.evaluate('window.__submitted');
  assert.strictEqual(sub.first_name, 'Alex'); assert.strictEqual(sub.auth, 'y'); assert.strictEqual(sub.resume, 'file:resume.pdf'); assert.strictEqual(sub.notice, '1 month');

  // captcha pages are reported, not bypassed
  await page.goto('file://' + path.join(assets, 'sample_captcha.html'));
  await page.evaluate(helper);
  assert.strictEqual(await call('__ap.blocker()'), 'CAPTCHA');

  await browser.close();
  console.log('ap_agent.js: all checks passed');
})().catch(e => { console.error(e); process.exit(1); });
