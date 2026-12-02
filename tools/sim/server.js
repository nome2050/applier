// Simulation sidecar: serves tools/sim/{forms,pages} and the app's sample form, and exposes a tiny control API so the
// Kotlin test can drive a real headless Chromium exactly like Android's WebView.evaluateJavascript would.
//   node tools/sim/server.js   (PORT env, default 8765)
const http = require('http'), fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const PORT = +process.env.PORT || 8765;
const roots = { forms: path.join(__dirname, 'forms'), pages: path.join(__dirname, 'pages'), assets: path.join(__dirname, '../../app/src/main/assets') };
let browser, page;
const send = (res, code, body, type = 'application/json') => { res.writeHead(code, { 'content-type': type }); res.end(body); };
const body = (req) => new Promise(r => { let b = ''; req.on('data', c => b += c); req.on('end', () => r(b)); });

http.createServer(async (req, res) => {
  const u = new URL(req.url, 'http://x');
  try {
    if (u.pathname === '/openhtml') {                                // load fetched HTML (real forms) with ALL external network blocked
      if (page) await page.close();
      page = await browser.newPage({ viewport: { width: 412, height: 900 } });
      await page.route('**/*', r => r.request().url().startsWith('http://127.0.0.1') || r.request().url().startsWith('about:') ? r.continue() : r.abort());
      await page.setContent(await body(req), { waitUntil: 'domcontentloaded' });
      return send(res, 200, '{"ok":true}');
    }
    if (u.pathname === '/open') {                                    // fresh page per scenario
      if (page) await page.close();
      page = await browser.newPage({ viewport: { width: 412, height: 900 } });
      await page.route('**/*', r => r.request().url().startsWith('http://127.0.0.1') ? r.continue() : r.abort());   // nothing leaves the machine
      await page.goto(`http://127.0.0.1:${PORT}/${u.searchParams.get('page')}`, { waitUntil: 'domcontentloaded' });
      return send(res, 200, '{"ok":true}');
    }
    if (u.pathname === '/eval') {                                    // like WebView.evaluateJavascript: JSON-encoded result
      const script = await body(req);
      let v; try { v = await page.evaluate(script); } catch (e) { v = null; }
      return send(res, 200, JSON.stringify(v === undefined ? null : v));
    }
    if (u.pathname === '/state') {
      const s = await page.evaluate(() => ({ submitted: window.__submitted || null, text: document.body.innerText.slice(0, 400) }));
      return send(res, 200, JSON.stringify(s));
    }
    const m = u.pathname.match(/^\/(forms|pages|assets)\/(.+)$/);    // static files
    if (m) {
      const f = path.join(roots[m[1]], path.normalize(m[2]).replace(/^(\.\.[/\\])+/, ''));
      if (fs.existsSync(f)) return send(res, 200, fs.readFileSync(f), f.endsWith('.js') ? 'text/javascript' : 'text/html');
    }
    send(res, 404, 'not found', 'text/plain');
  } catch (e) { send(res, 500, String(e), 'text/plain'); }
}).listen(PORT, '127.0.0.1', async () => {
  browser = await chromium.launch();
  console.log('sim ready on ' + PORT);
});
process.on('SIGTERM', async () => { if (browser) await browser.close(); process.exit(0); });
