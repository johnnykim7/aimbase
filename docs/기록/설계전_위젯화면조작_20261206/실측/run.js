// Usage: node run.js <steps.json> <tag>
// Opens dev BO2 with every /api/** answered locally (no request reaches the dev server),
// injects agent.js, runs the steps and records what the screen sent.
const fs = require('fs');
const path = require('path');
const { chromium } = require('/Users/sykim/Documents/GitHub/bp-fulfillment-infra/3PLcore/tools/edu/node_modules/playwright');

const BASE = 'http://59.8.160.12:3201';
const SHOT = '/tmp/claude-e2e/2833714c';
const [stepsFile, tag = 'run'] = process.argv.slice(2);
const steps = JSON.parse(fs.readFileSync(stepsFile, 'utf8'));
const AGENT = fs.readFileSync(path.join(__dirname, 'agent.js'), 'utf8');

function seedScript() {
  const seg = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
  const token = [seg({ alg: 'none', typ: 'JWT' }), seg({ userId: 1, username: 'admin', role: 'ADMIN', scope: 'SYSTEM', permissions: ['*'], org: { id: 1, type: 'PLATFORM_OPERATOR', status: 'ACTIVE' }, exp: Math.floor(Date.now() / 1000) + 12 * 3600 }), 'e2e'].join('.');
  const state = { user: null, accessToken: token, refreshToken: token, isAuthenticated: true };
  return `window.localStorage.setItem('bp-backoffice2-auth', ${JSON.stringify(JSON.stringify({ state, version: 0 }))})`;
}
const SSE_OPEN = `(() => {
  const of = window.fetch;
  window.fetch = function (input, init) {
    const u = typeof input === 'string' ? input : input.url;
    if (u.includes('/api/sse/')) {
      return Promise.resolve(new Response(new ReadableStream({ start() {} }), { status: 200, headers: { 'content-type': 'text/event-stream' } }));
    }
    return of.apply(this, arguments);
  };
})();`;

const okBody = (data) => JSON.stringify({ success: true, data, error: null, timestamp: new Date().toISOString() });
const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true, last: true, empty: true };

(async () => {
  const browser = await chromium.launch({ headless: true });
  const REAL = process.env.STATE;
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'ko-KR', ...(REAL ? { storageState: REAL } : {}) });
  const page = await ctx.newPage();
  const reqs = [];
  const errors = [];
  if (!REAL) { await page.addInitScript(seedScript()); await page.addInitScript(SSE_OPEN); }
  await page.addInitScript(AGENT);
  const navs = [];
  page.on('framenavigated', (f) => { if (f === page.mainFrame()) navs.push(f.url().replace(BASE, '')); });
  page.on('load', () => navs.push('LOAD'));
  page.on('request', (q) => { const u = q.url(); if (!u.startsWith(BASE) || u.includes('/api/') || ['image','font','stylesheet','script'].includes(q.resourceType())) return; navs.push(`REQ ${q.resourceType()} ${u.replace(BASE, '').slice(0, 90)} rsc=${q.headers()['rsc'] || ''}`); });
  page.on('requestfailed', (q) => { const u = q.url(); if (u.startsWith(BASE) && !u.includes('/api/')) navs.push(`FAIL ${q.resourceType()} ${u.replace(BASE, '').slice(0, 80)} ${q.failure() && q.failure().errorText}`); });
  page.on('response', (rs) => { const q = rs.request(); const u = q.url(); if (u.includes('/api/') || !u.startsWith(BASE)) return; if (q.resourceType() === 'document' || u.includes('_rsc') || q.headers()['rsc']) navs.push(`${q.resourceType()} ${rs.status()} ${u.replace(BASE, '').slice(0, 70)} loc=${(rs.headers()['location'] || '').slice(0, 40)}`); });
  await page.route('**/api/**', async (r) => {
    const req = r.request();
    const u = req.url();
    const m = req.method();
    reqs.push({ m, u: u.replace(BASE, ''), body: req.postData() ? req.postData().slice(0, 300) : undefined });
    if (REAL) {
      if (m === 'GET' || /\/auth\/api\/v1\/auth\/(refresh|token)/.test(u)) return r.continue();
      reqs[reqs.length - 1].blocked = true;
      return r.abort();
    }
    const reply = (d) => r.fulfill({ status: 200, contentType: 'application/json', body: okBody(d) });
    if (u.includes('/accounts/me/access-scope')) return reply({ accountId: 1, warehouse: { mode: 'ALL', ids: [] }, client: { mode: 'ALL', ids: [] } });
    if (/\/warehouses(\/mine)?(\?|$)/.test(u)) return reply([{ id: 2, warehouseCode: 'WH001', name: '김포센터', isActive: true }]);
    if (/[?&](page|size)=/.test(u)) return reply(emptyPage);
    if (/dashboard|summary|count/i.test(u)) return reply({});
    return reply([]);
  });
  page.on('pageerror', (e) => errors.push(String(e).slice(0, 200)));

  const results = [];
  let mark = 0;
  for (const [i, s] of steps.entries()) {
    const res = { i, do: s.do };
    try {
      if (s.do === 'goto') {
        await page.goto(BASE + s.path, { waitUntil: 'domcontentloaded' });
        await page.waitForLoadState('networkidle', { timeout: 20000 }).catch(() => {});
        await page.waitForTimeout(s.wait || 1500);
        res.url = page.url().replace(BASE, '');
      } else if (s.do === 'shot') {
        await page.screenshot({ path: `${SHOT}/${tag}_${s.name}.png` });
        res.file = `${SHOT}/${tag}_${s.name}.png`;
      } else if (s.do === 'snapshot') {
        const snap = await page.evaluate(() => window.__ai.snapshot());
        const items = s.filter ? snap.items.filter((x) => new RegExp(s.filter).test(`${x.role} ${x.label}`)) : snap.items;
        res.snap = { url: snap.url, dialogs: snap.dialogs, count: snap.items.length, items: items.slice(0, s.limit || 400) };
      } else if (s.do === 'realclick') {
        await page.getByRole(s.role, { name: s.name, exact: true }).first().click();
        await page.waitForTimeout(s.wait || 1500);
      } else if (s.do === 'eval') {
        res.out = await page.evaluate(s.js);
      } else {
        const ref = s.ref || (s.find ? await page.evaluate((q) => window.__ai.find(q), s.find) : null);
        res.ref = ref;
        if (s.find && !ref) throw new Error(`not found ${JSON.stringify(s.find)}`);
        const args = { click: [ref], type: [ref, s.text], press: [ref, s.key], submit: [ref], highlight: [ref, s.text], clearHighlight: [] }[s.do];
        res.out = await page.evaluate(([fn, a]) => window.__ai[fn](...a), [s.do, args]);
        await page.waitForTimeout(s.wait || 700);
        if (s.check) res.check = await page.evaluate(s.check);
      }
    } catch (e) {
      res.error = String(e).slice(0, 300);
    }
    res.url = res.url || page.url().replace(BASE, '');
    res.navs = navs.splice(0);
    res.reqs = reqs.slice(mark).filter((q) => !/\/api\/sse\//.test(q.u)).map((q) => `${q.m} ${q.u}${q.body ? ' ' + q.body : ''}`);
    mark = reqs.length;
    results.push(res);
  }
  const nonGet = reqs.filter((q) => q.m !== 'GET').length;
  fs.writeFileSync(path.join(__dirname, `${tag}.json`), JSON.stringify({ results, errors, nonGetIntercepted: nonGet }, null, 1));
  await browser.close();
  console.log(`done ${tag} steps=${results.length} errors=${errors.length} nonGet=${nonGet}`);
})();
