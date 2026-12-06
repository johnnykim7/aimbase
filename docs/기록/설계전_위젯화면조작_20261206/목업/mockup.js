// 목업 CR-230 위젯 AI 화면 조작과 안내. 탭 「현재」「개선안」.
// 개발기 BO2 주문 관리 화면을 열고 BO2 와 Aimbase 의 API 응답을 모두 여기서 가짜로 준다.
// 위젯 파일만 개발기 Aimbase 에서 GET 으로 받는다. 소스 수정, 배포, 개발기 쓰기 요청은 없다.
// CHECK=1 이면 화면 없이 두 탭의 대본을 끝까지 돌리고 캡처만 남긴다.
const fs = require('fs');
const path = require('path');
const { chromium } = require('/Users/sykim/Documents/GitHub/bp-fulfillment-infra/3PLcore/tools/edu/node_modules/playwright');

const BASE = 'http://59.8.160.12:3201';
const AIMBASE_DEV = 'http://59.8.160.12:8280';
const MOCK = 'http://aimbase.mock';
const PATH = '/oms/orders';
const SHOT = '/tmp/claude-e2e/2833714c';
const CHECK = !!process.env.CHECK;
const AGENT = fs.readFileSync(path.join(__dirname, 'agent.js'), 'utf8');

const Q1 = 'ORD-TEST-001 주문을 찾아서 취소하는 방법을 알려 주세요';
const Q2 = '판매채널 네이버, 1주일로 조회해서 엑셀로 내려받아 주세요';
const TABS = { now: '현재', next: '개선안' };

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const unhandledWrites = [];
const pageErrors = [];

function seedScript() {
  const seg = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
  const token = [seg({ alg: 'none', typ: 'JWT' }), seg({ userId: 1, username: 'admin', role: 'ADMIN', scope: 'SYSTEM', permissions: ['*'], org: { id: 1, type: 'PLATFORM_OPERATOR', status: 'ACTIVE' }, exp: Math.floor(Date.now() / 1000) + 12 * 3600 }), 'e2e'].join('.');
  const state = { user: null, accessToken: token, refreshToken: token, isAuthenticated: true };
  return `window.localStorage.setItem('bp-backoffice2-auth', ${JSON.stringify(JSON.stringify({ state, version: 0 }))})`;
}

// 위치 안내 층(T3-3 「위치 안내 층」). 누름은 아래 화면으로 지나가고 닫기 단추만 받는다.
const GUIDE = `
  (() => {
    let host = null; let raf = 0; let target = null; let onDocClick = null;
    const clear = () => {
      if (raf) cancelAnimationFrame(raf);
      raf = 0;
      if (host) host.remove();
      host = null; target = null;
      if (onDocClick) document.removeEventListener('click', onDocClick, true);
      onDocClick = null;
    };
    const show = (el, message) => {
      clear();
      target = el;
      el.scrollIntoView({ block: 'center', inline: 'nearest' });
      host = document.createElement('div');
      host.setAttribute('data-aimbase-guide', '');
      host.style.cssText = 'position:fixed;inset:0;pointer-events:none;z-index:9990';
      const root = host.attachShadow({ mode: 'open' });
      root.innerHTML = '<style>'
        + '.dim{position:fixed;background:rgba(24,24,27,.28)}'
        + '.ring{position:fixed;border:2px solid #2563eb;border-radius:8px}'
        + '.tip{position:fixed;max-width:300px;background:#18181b;color:#fff;padding:10px 10px 10px 14px;border-radius:10px;font:13px/1.5 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,"Noto Sans KR",sans-serif;box-shadow:0 8px 24px rgba(0,0,0,.22);display:flex;gap:10px;align-items:flex-start}'
        + '.x{pointer-events:auto;flex:none;border:0;background:transparent;color:#d4d4d8;cursor:pointer;font:12px/1.4 inherit;padding:2px 6px;border-radius:6px}'
        + '.x:hover{background:#3f3f46;color:#fff}'
        + '</style><div class="dim"></div><div class="dim"></div><div class="dim"></div><div class="dim"></div><div class="ring"></div><div class="tip"><span class="msg"></span><button class="x" type="button">닫기</button></div>';
      root.querySelector('.msg').textContent = message;
      root.querySelector('.x').addEventListener('click', clear);
      document.body.appendChild(host);
      const ring = root.querySelector('.ring');
      const tip = root.querySelector('.tip');
      const draw = () => {
        if (!host) return;
        const r = el.getBoundingClientRect();
        const p = 4;
        const L = r.left - p; const T = r.top - p; const W = r.width + p * 2; const H = r.height + p * 2;
        Object.assign(ring.style, { left: L + 'px', top: T + 'px', width: W + 'px', height: H + 'px' });
        const d = root.querySelectorAll('.dim');
        Object.assign(d[0].style, { left: '0px', top: '0px', width: '100vw', height: Math.max(0, T) + 'px' });
        Object.assign(d[1].style, { left: '0px', top: (T + H) + 'px', width: '100vw', height: Math.max(0, innerHeight - T - H) + 'px' });
        Object.assign(d[2].style, { left: '0px', top: T + 'px', width: Math.max(0, L) + 'px', height: H + 'px' });
        Object.assign(d[3].style, { left: (L + W) + 'px', top: T + 'px', width: Math.max(0, innerWidth - L - W) + 'px', height: H + 'px' });
        const tw = tip.offsetWidth; const th = tip.offsetHeight;
        let top = r.bottom + 10;
        if (top + th > innerHeight - 8) top = r.top - 10 - th;
        let right = innerWidth - 8;
        const panel = window.__widgetPanelRect && window.__widgetPanelRect();
        if (panel && panel.left > r.left && top < panel.bottom && top + th > panel.top) right = panel.left - 8;
        const left = Math.min(Math.max(8, r.left), right - tw);
        Object.assign(tip.style, { left: left + 'px', top: top + 'px' });
        raf = requestAnimationFrame(draw);
      };
      draw();
      onDocClick = (e) => { if (target && target.contains(e.target)) clear(); };
      document.addEventListener('click', onDocClick, true);
    };
    window.__guide = { show, clear };
  })();
`;

const pageInit = (tab) => `(() => {
  const TITLE = '목업 CR-230 화면 조작 · ${TABS[tab]}';
  const keepTitle = () => { if (document.title !== TITLE) document.title = TITLE; };
  setInterval(keepTitle, 400);
  document.addEventListener('DOMContentLoaded', keepTitle);

  window.__mockStreams = {};
  let seq = 0;
  const of = window.fetch;
  window.fetch = function (input, init) {
    const u = typeof input === 'string' ? input : (input && input.url) || String(input);
    if (u.includes('/api/sse/')) {
      return Promise.resolve(new Response(new ReadableStream({ start() {} }), { status: 200, headers: { 'content-type': 'text/event-stream' } }));
    }
    if (u.includes('/api/v1/chat/completions')) {
      const id = ++seq;
      const stream = new ReadableStream({ start(c) { window.__mockStreams[id] = c; } });
      const body = init && typeof init.body === 'string' ? init.body : '';
      if (window.__guide) window.__guide.clear();
      setTimeout(() => window.__mockTurn(id, body), 0);
      return Promise.resolve(new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream' } }));
    }
    return of.apply(this, arguments);
  };
  window.__mockPush = (id, s) => { const c = window.__mockStreams[id]; if (c) c.enqueue(new TextEncoder().encode(s)); };
  window.__mockEnd = (id) => { const c = window.__mockStreams[id]; if (c) { try { c.close(); } catch (e) {} delete window.__mockStreams[id]; } };

  const widgetRoot = () => { const w = [...document.body.children].find((e) => e.shadowRoot && e.shadowRoot.querySelector('.bubble-btn, .send')); return w && w.shadowRoot; };
  window.__ttag = (text) => {
    const r = widgetRoot();
    const t = r && r.querySelector('.ttag');
    if (!t) return false;
    t.innerHTML = '';
    t.hidden = !text;
    if (text) { const s = document.createElement('span'); s.textContent = text; t.appendChild(s); t.title = text; t.disabled = true; t.style.flexShrink = '0'; t.style.maxWidth = 'none'; }
    return true;
  };
  window.__widgetPanelRect = () => {
    const r = widgetRoot();
    if (!r) return null;
    const el = [...r.querySelectorAll('*')].find((e) => { const cs = getComputedStyle(e); return cs.position === 'fixed' && e.getBoundingClientRect().width > 300 && e.getBoundingClientRect().height > 300; });
    return el ? el.getBoundingClientRect() : null;
  };
  window.__ask = (text) => {
    const r = widgetRoot();
    if (!r) return 'no-widget';
    let ta = r.querySelector('.comp textarea') || r.querySelector('textarea');
    if (!ta || !ta.getClientRects().length) { const b = r.querySelector('.bubble-btn'); if (b) b.click(); }
    return new Promise((res) => setTimeout(() => {
      ta = r.querySelector('.comp textarea') || r.querySelector('textarea');
      if (!ta) return res('no-textarea');
      const set = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set;
      set.call(ta, text);
      ta.dispatchEvent(new Event('input', { bubbles: true }));
      setTimeout(() => { const s = r.querySelector('.send'); if (s) s.click(); res(s ? 'sent' : 'no-send'); }, 150);
    }, 500));
  };

  ${tab === 'next' ? GUIDE : ''}

  const PANEL_CSS = 'position:fixed;left:16px;bottom:16px;z-index:9995;width:300px;background:#fff;border:1px solid #e4e4e7;border-radius:12px;box-shadow:0 8px 24px rgba(0,0,0,.14);padding:12px 14px;font:13px/1.5 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,"Noto Sans KR",sans-serif;color:#18181b';
  const addPanel = () => {
    if (document.getElementById('cr230-panel')) return;
    const p = document.createElement('div');
    p.id = 'cr230-panel';
    p.style.cssText = PANEL_CSS;
    p.innerHTML = '<div style="font-weight:700;margin-bottom:4px">목업 CR-230 · ${TABS[tab]}</div>'
      + '<div style="color:#71717a;margin-bottom:10px">실제 화면에 서버 응답만 가짜로 넣었습니다. 소스 수정과 배포는 없습니다.</div>'
      + '<div style="display:flex;flex-direction:column;gap:6px"></div>';
    const box = p.lastChild;
    const btn = (label, fn) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.textContent = label;
      b.style.cssText = 'text-align:left;border:1px solid #d4d4d8;background:#fafafa;border-radius:8px;padding:6px 10px;cursor:pointer;font:inherit;color:inherit';
      b.addEventListener('click', fn);
      box.appendChild(b);
    };
    btn('질문 1. ${Q1}', () => window.__ask(${JSON.stringify(Q1)}));
    btn('질문 2. ${Q2}', () => window.__ask(${JSON.stringify(Q2)}));
    btn('처음부터', () => window.__mockReset());
    document.body.appendChild(p);
  };
  const waitBody = () => (document.body ? setTimeout(addPanel, 2500) : setTimeout(waitBody, 100));
  waitBody();
})();`;

const okBody = (data) => JSON.stringify({ success: true, data, error: null, timestamp: new Date().toISOString() });
const emptyPage = { items: [], totalCount: 0, page: 0, pageSize: 20, content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true, last: true, empty: true };
const CORS = { 'access-control-allow-origin': BASE, 'access-control-allow-credentials': 'true', 'access-control-allow-headers': 'authorization,content-type,accept,x-tenant-id', 'access-control-allow-methods': 'GET,POST,PUT,PATCH,DELETE,OPTIONS' };

async function setup(ctx, tab) {
  const page = await ctx.newPage();
  const st = { turn: 0, tool: 0, approvals: new Map() };
  await page.addInitScript(seedScript());
  if (CHECK) await page.addInitScript('speechSynthesis.speak = () => {}; window.AudioContext = undefined; window.webkitAudioContext = undefined;');
  await page.addInitScript(pageInit(tab));
  if (tab === 'next') {
    await page.addInitScript(AGENT);
    // 이 화면이 확인을 받도록 표시한 단추(data-aimbase-confirm). 목업에서는 엑셀 다운로드에 단다.
    await page.addInitScript(`setInterval(() => { for (const b of document.querySelectorAll('button')) { if ((b.innerText || '').trim() === '엑셀 다운로드' && !b.hasAttribute('data-aimbase-confirm')) b.setAttribute('data-aimbase-confirm', ''); } }, 500);`);
  }
  page.on('pageerror', (e) => pageErrors.push(`${tab} ${String(e).slice(0, 200)}`));

  // BO2 API
  await page.route('**/api/**', async (r) => {
    const req = r.request();
    const u = req.url();
    const m = req.method();
    if (u.startsWith(MOCK)) return aimbaseApi(r, tab, st);
    const reply = (d) => r.fulfill({ status: 200, contentType: 'application/json', body: okBody(d) });
    if (u.includes('/wes/aimbase/assistant')) return reply({ visible: true, baseUrl: MOCK, connectionId: 'mock-connection', connectionGroupId: null, instructions: null });
    if (u.includes('/wes/aimbase/widget-token')) return reply({ token: 'mock-widget-token', expiresAt: new Date(Date.now() + 3600e3).toISOString(), refreshAfter: 3000, scopes: ['chat:stream'], screenKey: 'oms-orders', shareKey: null });
    if (m !== 'GET' && !/\/auth\/api\/v1\/auth\/(refresh|token)/.test(u)) unhandledWrites.push(`${tab} ${m} ${u.replace(BASE, '')}`);
    if (/export|excel/i.test(u)) unhandledWrites.push(`${tab} 내보내기 요청 ${m} ${u.replace(BASE, '')}`);
    if (u.includes('/accounts/me/access-scope')) return reply({ accountId: 1, warehouse: { mode: 'ALL', ids: [] }, client: { mode: 'ALL', ids: [] } });
    if (/\/warehouses(\/mine)?(\?|$)/.test(u)) return reply([{ id: 2, warehouseCode: 'WH001', name: '김포센터', isActive: true }]);
    if (/[?&](page|size)=/.test(u)) return reply(emptyPage);
    if (/dashboard|summary|count/i.test(u)) return reply({});
    return reply([]);
  });
  // 위젯 파일은 개발기 Aimbase 에서 받는다(GET)
  await page.route(`${MOCK}/widget/**`, async (r) => {
    const u = new URL(r.request().url());
    const res = await r.fetch({ url: AIMBASE_DEV + u.pathname + u.search });
    return r.fulfill({ response: res, headers: { ...res.headers(), ...CORS } });
  });

  await page.exposeFunction('__mockTurn', (id, body) => runTurn(page, tab, st, id, body).catch((e) => pageErrors.push(`${tab} turn ${e.message}`)));
  await page.exposeFunction('__mockReset', async () => {
    st.turn = 0;
    await page.goto(BASE + PATH, { waitUntil: 'domcontentloaded' });
  });
  return { page, st };
}

async function aimbaseApi(r, tab, st) {
  const req = r.request();
  const m = req.method();
  const u = new URL(req.url());
  if (m === 'OPTIONS') return r.fulfill({ status: 204, headers: CORS });
  const json = (status, d) => r.fulfill({ status, headers: { ...CORS, 'content-type': 'application/json' }, body: JSON.stringify(d) });
  const ap = u.pathname.match(/\/api\/v1\/chat\/approvals\/([^/]+)$/);
  if (ap && m === 'POST') {
    const decision = (JSON.parse(req.postData() || '{}').decision) === 'approve' ? 'approved' : 'rejected';
    const w = st.approvals.get(ap[1]);
    if (w) w(decision);
    return json(200, { approval_id: ap[1], status: decision, decided_by: 'admin', decided_at: new Date().toISOString() });
  }
  if (m !== 'GET') return json(200, {});
  return json(404, { code: 'not_found', message: 'mock' });
}

async function runTurn(page, tab, st, id, body) {
  st.turn += 1;
  const turn = st.turn;
  const send = (name, data) => page.evaluate(([i, s]) => window.__mockPush(i, s), [id, `event: ${name}\ndata: ${JSON.stringify(data)}\n\n`]);
  const say = async (text) => {
    for (let i = 0; i < text.length; i += 4) { await send('delta', { delta: text.slice(i, i + 4) }); await sleep(30); }
  };
  const end = async () => {
    await send('done', { rag_used: false, citations: [], turn_id: `mock-turn-${tab}-${turn}`, turn_seq: turn * 2, model: 'mock' });
    await page.evaluate((i) => window.__mockEnd(i), id);
  };
  const tool = async (name, fn) => {
    const tid = `mock-tool-${++st.tool}`;
    await send('tool_use_start', { id: tid, name, input: {} });
    await sleep(500);
    let out = ''; let err = false;
    try { out = await fn(tid); } catch (e) { out = String(e.message || e); err = true; }
    await sleep(350);
    await send('tool_result', { tool_use_id: tid, output: out, is_error: err });
    await sleep(300);
  };
  const ai = (fn, ...a) => page.evaluate(([f, args]) => window.__ai[f](...args), [fn, a]);
  const refOf = async (role, label, exact = true) => {
    const snap = await ai('snapshot');
    const hit = snap.items.find((i) => i.role === role && (exact ? i.label === label : i.label.includes(label)));
    if (!hit) throw new Error(`화면에서 찾지 못함: ${label}`);
    return hit.ref;
  };
  const click = async (role, label, exact) => { const ref = await refOf(role, label, exact); await ai('click', ref); await sleep(900); return '눌렀습니다'; };

  if (tab === 'now') {
    await sleep(600);
    if (turn === 1) {
      await say('주문 관리 화면에서 이렇게 찾으시면 됩니다.\n\n1. 위쪽 검색칸 왼쪽의 검색 기준에서 주문번호를 선택합니다.\n2. 검색칸에 ORD-TEST-001 을 입력하고 [조회] 를 누릅니다.\n3. 취소하려면 표에서 그 주문을 체크한 뒤 표 위쪽의 [취소 요청] 을 누릅니다.');
    } else if (turn === 2) {
      await say('저는 화면을 직접 조작할 수 없어 순서를 안내해 드립니다.\n\n1. 판매채널 선택 칸에서 네이버를 선택합니다.\n2. 기간 오른쪽의 [1주일] 을 누르고 [조회] 를 누릅니다.\n3. 표 위쪽 오른편의 [엑셀 다운로드] 를 누르면 파일을 내려받습니다.');
    } else {
      await say('목업 대본은 질문 두 개까지입니다. 왼쪽 아래 [처음부터] 를 누르면 다시 볼 수 있습니다.');
    }
    return end();
  }

  await page.evaluate(() => window.__ttag('화면 조작 중'));
  try {
    if (turn === 1) {
      await say('주문 관리 화면에서 찾아보겠습니다.\n');
      await tool('화면 읽기', async () => { const s = await ai('snapshot'); return `${s.url} 요소 ${s.items.length}개`; });
      await tool('입력: 주문번호 필드', async () => { const ref = await refOf('textbox', '주문번호', false); await ai('type', ref, 'ORD-TEST-001'); await sleep(400); return 'ORD-TEST-001 입력'; });
      await tool('누르기: 조회', () => click('button', '조회'));
      await tool('위치 안내: 취소 요청', async () => {
        const ref = await refOf('button', '취소 요청');
        await page.evaluate((r) => window.__guide.show(document.querySelector(`[data-ai-ref="${r}"]`), '취소할 주문을 표에서 먼저 체크한 뒤 이 단추를 누르세요.'), ref);
        return '안내를 표시했습니다';
      });
      await say('\nORD-TEST-001 로 조회했습니다. 취소하려면 표에서 그 주문을 체크한 뒤 화면에 표시한 [취소 요청] 을 누르세요. 주문을 체크한 뒤 말씀하시면 제가 눌러 드릴 수도 있습니다.');
    } else if (turn === 2) {
      await say('조건을 바꿔 조회하겠습니다.\n');
      await tool('누르기: 판매채널', () => click('combobox', '판매채널'));
      await tool('누르기: 네이버', () => click('option', '네이버'));
      await tool('누르기: 1주일', () => click('button', '1주일'));
      await tool('누르기: 조회', () => click('button', '조회'));
      await tool('누르기: 엑셀 다운로드', async (tid) => {
        const approvalId = `mock-approval-${turn}`;
        const decided = new Promise((res) => st.approvals.set(approvalId, res));
        await send('approval_required', {
          approval_id: approvalId,
          tool_use_id: tid,
          tool_name: '화면 누르기',
          description: '이 화면이 확인을 받도록 표시한 단추입니다',
          input: { '누를 곳': '엑셀 다운로드', '이유': '조회한 주문 목록을 엑셀 파일로 내려받습니다' },
          timeout_seconds: 300,
          expires_at: new Date(Date.now() + 300e3).toISOString(),
        });
        const status = await decided;
        await send('approval_resolved', { approval_id: approvalId, status, decided_at: new Date().toISOString() });
        if (status !== 'approved') throw new Error('사용자가 거절해 누르지 않았습니다');
        return click('button', '엑셀 다운로드');
      });
      await say('\n판매채널 네이버, 최근 1주일로 조회한 뒤 승인을 받고 [엑셀 다운로드] 를 눌렀습니다.');
    } else {
      await say('목업 대본은 질문 두 개까지입니다. 왼쪽 아래 [처음부터] 를 누르면 다시 볼 수 있습니다.');
    }
  } finally {
    await page.evaluate(() => window.__ttag(''));
    await end();
  }
}

(async () => {
  const browser = await chromium.launch({ headless: CHECK, args: ['--window-size=1460,960', '--window-position=0,0', ...(CHECK ? ['--mute-audio'] : [])] });
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 860 }, locale: 'ko-KR' });
  const now = await setup(ctx, 'now');
  const next = await setup(ctx, 'next');
  for (const t of [now, next]) await t.page.goto(BASE + PATH, { waitUntil: 'domcontentloaded' });
  await next.page.bringToFront();

  if (!CHECK) {
    console.log('목업을 표시했습니다. 창을 닫으면 종료합니다.');
    browser.on('disconnected', () => process.exit(0));
    return;
  }
  const shot = (p, name) => p.screenshot({ path: `${SHOT}/cr230_${name}.png` });
  for (const [tab, t] of [['now', now], ['next', next]]) {
    const p = t.page;
    await p.bringToFront();
    await p.waitForLoadState('networkidle', { timeout: 20000 }).catch(() => {});
    await sleep(4000);
    await shot(p, `${tab}_0_start`);
    console.log(tab, 'ask1', await p.evaluate((q) => window.__ask(q), Q1));
    await sleep(tab === 'next' ? 9000 : 5000);
    await shot(p, `${tab}_1_after_q1`);
    console.log(tab, 'ask2', await p.evaluate((q) => window.__ask(q), Q2));
    await sleep(tab === 'next' ? 9000 : 5000);
    await shot(p, `${tab}_2_q2_wait`);
    if (tab === 'next') {
      const clicked = await p.evaluate(() => {
        const r = [...document.body.children].find((e) => e.shadowRoot && e.shadowRoot.querySelector('.send')).shadowRoot;
        const b = [...r.querySelectorAll('button')].find((x) => (x.innerText || '').trim() === '승인');
        if (b) b.click();
        return !!b;
      });
      console.log('approve clicked', clicked);
      await sleep(4000);
      await shot(p, `${tab}_3_after_approve`);
    }
  }
  console.log(JSON.stringify({ unhandledWrites, pageErrors }, null, 1));
  await browser.close();
})();
