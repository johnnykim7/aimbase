// In-page screen agent: the code a chat widget would run inside the host page.
// Uses only DOM APIs (no Playwright input), so every event is synthetic (isTrusted=false).
(() => {
  const SEL = [
    'a[href]', 'button', 'input', 'textarea', 'select', '[contenteditable="true"]',
    '[role=button]', '[role=combobox]', '[role=tab]', '[role=checkbox]', '[role=option]',
    '[role=menuitem]', '[role=menuitemcheckbox]', '[role=switch]', '[role=radio]', '[role=link]',
    '[role=gridcell]', '[role=row]',
  ].join(',');
  let seq = 0;

  const visible = (el) => {
    const r = el.getBoundingClientRect();
    if (r.width === 0 || r.height === 0) return false;
    const s = getComputedStyle(el);
    return s.visibility !== 'hidden' && s.display !== 'none' && Number(s.opacity) !== 0;
  };
  const text = (el) => (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
  const labelOf = (el) => {
    const a = el.getAttribute('aria-label');
    if (a) return a;
    const lb = el.getAttribute('aria-labelledby');
    if (lb) {
      const t = lb.split(/\s+/).map((id) => document.getElementById(id)).filter(Boolean).map(text).join(' ');
      if (t) return t;
    }
    if (el.labels && el.labels[0]) return text(el.labels[0]);
    if (el.placeholder) return `[${el.placeholder}]`;
    const t = text(el);
    if (t) return t.slice(0, 60);
    return el.title || el.name || el.value || '';
  };
  const roleOf = (el) => el.getAttribute('role') || ({ A: 'link', BUTTON: 'button', TEXTAREA: 'textbox', SELECT: 'select' }[el.tagName])
    || (el.tagName === 'INPUT' ? (['checkbox', 'radio'].includes(el.type) ? el.type : 'textbox') : el.tagName.toLowerCase());

  function snapshot() {
    const out = [];
    for (const el of document.querySelectorAll(SEL)) {
      if (!visible(el)) continue;
      if (!el.dataset.aiRef) el.dataset.aiRef = `e${++seq}`;
      const item = { ref: el.dataset.aiRef, role: roleOf(el), label: labelOf(el) };
      if ('value' in el && el.tagName !== 'BUTTON' && el.value) item.value = String(el.value).slice(0, 40);
      const st = el.getAttribute('aria-expanded') ?? el.getAttribute('aria-selected') ?? el.getAttribute('aria-checked') ?? el.getAttribute('data-state');
      if (st) item.state = st;
      if (el.disabled || el.getAttribute('aria-disabled') === 'true') item.disabled = true;
      out.push(item);
    }
    const dialog = [...document.querySelectorAll('[role=dialog],[role=alertdialog]')].filter(visible).map(text).map((t) => t.slice(0, 80));
    return { url: location.pathname + location.search, title: document.title, dialogs: dialog, items: out };
  }

  const byRef = (ref) => {
    const el = document.querySelector(`[data-ai-ref="${ref}"]`);
    if (!el) throw new Error(`ref ${ref} not found`);
    return el;
  };

  function find(q) {
    const snap = snapshot().items;
    const hit = snap.filter((i) => (!q.role || i.role === q.role) && (!q.label || i.label.includes(q.label)));
    if (q.nth != null) return hit[q.nth] ? hit[q.nth].ref : null;
    return hit.length ? hit[0].ref : null;
  }

  function pointerOpts(el) {
    const r = el.getBoundingClientRect();
    return { bubbles: true, cancelable: true, composed: true, view: window, clientX: r.left + r.width / 2, clientY: r.top + r.height / 2, button: 0, buttons: 1, pointerId: 1, pointerType: 'mouse', isPrimary: true };
  }

  function click(ref) {
    const el = byRef(ref);
    el.scrollIntoView({ block: 'center', inline: 'nearest' });
    const o = pointerOpts(el);
    el.dispatchEvent(new PointerEvent('pointerover', o));
    el.dispatchEvent(new MouseEvent('mouseover', o));
    el.dispatchEvent(new PointerEvent('pointermove', o));
    el.dispatchEvent(new PointerEvent('pointerdown', o));
    el.dispatchEvent(new MouseEvent('mousedown', o));
    if (typeof el.focus === 'function') el.focus();
    const up = { ...o, buttons: 0 };
    el.dispatchEvent(new PointerEvent('pointerup', up));
    el.dispatchEvent(new MouseEvent('mouseup', up));
    el.dispatchEvent(new MouseEvent('click', up));
    return true;
  }

  function type(ref, value) {
    const el = byRef(ref);
    el.focus();
    const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, value);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return el.value;
  }

  function press(ref, key) {
    const el = ref ? byRef(ref) : document.activeElement;
    const codes = { Enter: 13, Escape: 27, ArrowDown: 40, ArrowUp: 38, Tab: 9 };
    const o = { key, code: key, keyCode: codes[key] || 0, which: codes[key] || 0, bubbles: true, cancelable: true, composed: true };
    el.dispatchEvent(new KeyboardEvent('keydown', o));
    el.dispatchEvent(new KeyboardEvent('keypress', o));
    el.dispatchEvent(new KeyboardEvent('keyup', o));
    return true;
  }

  function submit(ref) {
    const el = byRef(ref);
    const form = el.closest('form');
    if (!form) return 'no form';
    form.requestSubmit();
    return 'submitted';
  }

  let layer = null;
  function highlight(ref, message) {
    clearHighlight();
    const el = byRef(ref);
    el.scrollIntoView({ block: 'center', inline: 'nearest' });
    layer = document.createElement('div');
    layer.style.cssText = 'position:fixed;inset:0;pointer-events:none;z-index:2147483647';
    const box = document.createElement('div');
    box.style.cssText = 'position:fixed;border:3px solid #2563eb;border-radius:8px;box-shadow:0 0 0 4000px rgba(15,23,42,.35);transition:all .15s';
    const tip = document.createElement('div');
    tip.style.cssText = 'position:fixed;max-width:280px;background:#1e3a8a;color:#fff;padding:8px 12px;border-radius:8px;font:13px/1.4 system-ui;box-shadow:0 4px 12px rgba(0,0,0,.25)';
    tip.textContent = message;
    layer.append(box, tip);
    document.body.appendChild(layer);
    const draw = () => {
      if (!layer) return;
      const r = el.getBoundingClientRect();
      Object.assign(box.style, { left: `${r.left - 6}px`, top: `${r.top - 6}px`, width: `${r.width + 12}px`, height: `${r.height + 12}px` });
      Object.assign(tip.style, { left: `${Math.max(8, r.left)}px`, top: `${r.bottom + 14}px` });
      requestAnimationFrame(draw);
    };
    draw();
    return true;
  }
  function clearHighlight() {
    if (layer) layer.remove();
    layer = null;
    return true;
  }

  window.__ai = { snapshot, find, click, type, press, submit, highlight, clearHighlight };
})();
