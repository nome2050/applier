/* Applier page helper. Injected into the in-app WebView; also exercised in headless Chromium by tools/sim.
 * Reads form controls into a neutral description and fills them the way a user would (real events fired).
 * Handles: plain inputs, native selects, radio groups, checkbox groups, ARIA comboboxes (react-select style),
 * same-origin iframes and open shadow roots.
 * It does not fake input timing or evade bot checks: CAPTCHAs / logins are reported to the app, which hands off to the user. */
(function () {
  if (window.__ap) return;
  var seq = 0;
  var norm = function (s) { return (s || '').replace(/[✱*]/g, '').replace(/\s+/g, ' ').trim(); };
  var arr = function (l) { return Array.prototype.slice.call(l); };

  /* ---------- document traversal (iframes + open shadow DOM) ---------- */
  function roots() {
    var out = [document];
    (function walk(doc) {
      arr(doc.querySelectorAll('iframe')).forEach(function (f) { try { if (f.contentDocument) { out.push(f.contentDocument); walk(f.contentDocument); } } catch (e) { /* cross-origin: not reachable */ } });
    })(document);
    return out;
  }
  function deepAll(sel) {
    var res = [];
    function scan(root) {
      arr(root.querySelectorAll(sel)).forEach(function (n) { res.push(n); });
      arr(root.querySelectorAll('*')).forEach(function (n) { if (n.shadowRoot) scan(n.shadowRoot); });
    }
    roots().forEach(scan);
    return res;
  }
  function pageText() {
    var t = [];
    roots().forEach(function (r) {
      if (r.body) t.push(r.body.innerText || '');
      arr(r.querySelectorAll('*')).forEach(function (n) { if (n.shadowRoot) t.push(n.shadowRoot.textContent || ''); });
    });
    return t.join('\n');
  }
  var byId = function (id) { return deepAll('[data-ap-id="' + id + '"]')[0] || null; };
  var idOf = function (el) { if (!el.dataset.apId) el.dataset.apId = 'ap' + (++seq); return el.dataset.apId; };
  var win = function (el) { return el.ownerDocument.defaultView || window; };

  /* ---------- visibility ---------- */
  function visible(el) {
    var w = win(el), s;
    if (el.type === 'file') {                 // often styled away on purpose; only require that no ancestor is hidden
      for (var p = el.parentElement; p; p = p.parentElement) { if (w.getComputedStyle(p).display === 'none') return false; }
      return true;
    }
    s = w.getComputedStyle(el);
    if (s.display === 'none' || s.visibility === 'hidden' || el.type === 'hidden') return false;
    for (var q = el.parentElement; q; q = q.parentElement) { if (w.getComputedStyle(q).display === 'none') return false; }
    var r = el.getBoundingClientRect();
    if (!(r.width > 0 || r.height > 0)) return false;
    // Invisible "shadow" validation inputs (e.g. react-select's required proxy): transparent, unfocusable, unlabeled.
    if (s.opacity === '0' && el.tabIndex < 0 && el.type !== 'checkbox' && el.type !== 'radio') return false;
    return true;
  }

  /* ---------- labels ---------- */
  function textOf(n) { return norm(n ? n.textContent : ''); }
  function wrapperLabel(wrap, el) {
    var lab = wrap.querySelector('.application-label,[class*="label-text"],legend');
    if (lab && !lab.contains(el)) return textOf(lab).slice(0, 160);
    var kids = arr(wrap.children).filter(function (k) { return !k.matches('input,select,textarea') && !k.querySelector('input,select,textarea') && textOf(k); });
    if (kids.length) return textOf(kids[0]).slice(0, 160);
    var c = wrap.cloneNode(true); arr(c.querySelectorAll('input,select,textarea,script,style,svg,[hidden],.hidden')).forEach(function (x) { x.remove(); });
    return norm(c.textContent).slice(0, 160);
  }
  function groupLabel(el) {
    var g = el.closest('fieldset,[role=radiogroup],[role=group]');
    var gl = g && (g.getAttribute('aria-label') || textOf(g.querySelector('legend')));
    if (gl) return norm(gl);
    var q = el.closest('.application-question,.field,.form-group,[class*=question],[class*=field-wrapper]') || el.closest('li');
    var lab = q && q.querySelector('.application-label,label,[class*=label],h3,h4,legend');
    if (lab && !lab.contains(el) && textOf(lab)) return textOf(lab).slice(0, 160);
    return '';
  }
  function labelOf(el) {
    var l = rawLabelOf(el);
    if (el.type === 'file' && /^(attach|upload|choose|browse|select file|drop)/i.test(l)) { var gl = groupLabel(el); if (gl) return gl; }
    return l;
  }
  function rawLabelOf(el) {
    var d = el.getRootNode(), t;
    if (el.type === 'radio' || (el.type === 'checkbox' && el.name && deepAll('input[type=checkbox]').filter(function (c) { return c.name === el.name; }).length > 1)) {
      var gl = groupLabel(el); if (gl) return gl;
    }
    t = el.getAttribute('aria-label'); if (t) return norm(t);
    var lb = el.getAttribute('aria-labelledby');
    if (lb) { var n = d.getElementById(lb.split(' ')[0]); if (n) return textOf(n); }
    if (el.id) { var l = d.querySelector('label[for="' + (win(el).CSS ? win(el).CSS.escape(el.id) : el.id) + '"]'); if (l) return textOf(l); }
    var wrap = el.closest('label');
    if (wrap) { var wl = wrapperLabel(wrap, el); if (wl) return wl; }
    var gl2 = groupLabel(el); if (gl2) return gl2;
    var prev = el.previousElementSibling; if (prev && /label|span|div|p/i.test(prev.tagName) && textOf(prev).length < 120 && textOf(prev)) return textOf(prev);
    return norm(el.placeholder || el.name || '');
  }
  function optionLabel(r) {
    var wrap = r.closest('label'); if (wrap) return textOf(wrap);
    if (r.id) { var l = r.getRootNode().querySelector('label[for="' + r.id + '"]'); if (l) return textOf(l); }
    return r.value;
  }
  function isRequired(el) {
    if (el.required || el.getAttribute('aria-required') === 'true') return true;
    var raw = (el.closest('label') || { textContent: '' }).textContent + ((el.id && el.getRootNode().querySelector('label[for="' + el.id + '"]')) || { textContent: '' }).textContent;
    return /[✱*]\s*$/.test(raw.trim()) || /\brequired\b/i.test(el.closest('.application-question,.field,.form-group') ? (el.closest('.application-question,.field,.form-group').className || '') : '');
  }
  function isCombo(el) { return el.getAttribute('role') === 'combobox' || (el.getAttribute('aria-haspopup') && el.getAttribute('aria-autocomplete')); }
  function typeOf(el) {
    var tag = el.tagName.toLowerCase();
    if (tag === 'select') return 'SELECT';
    if (tag === 'textarea') return 'TEXTAREA';
    if (isCombo(el)) return 'COMBOBOX';
    var t = (el.type || 'text').toLowerCase();
    return ({ email: 'EMAIL', tel: 'TEL', url: 'URL', number: 'NUMBER', radio: 'RADIO', checkbox: 'CHECKBOX', file: 'FILE', date: 'DATE', text: 'TEXT' })[t] || 'UNKNOWN';
  }

  /* ---------- writing values like a user would ---------- */
  function setValue(el, v) {
    var w = win(el);
    var proto = el.tagName === 'TEXTAREA' ? w.HTMLTextAreaElement.prototype : el.tagName === 'SELECT' ? w.HTMLSelectElement.prototype : w.HTMLInputElement.prototype;
    var setter = Object.getOwnPropertyDescriptor(proto, 'value').set;   // bypasses framework value trackers (React etc.)
    el.focus(); setter.call(el, v);
    el.dispatchEvent(new w.Event('input', { bubbles: true }));
    el.dispatchEvent(new w.Event('change', { bubbles: true }));
    el.dispatchEvent(new w.Event('blur', { bubbles: true }));
  }
  function mouse(el, type) { el.dispatchEvent(new (win(el).MouseEvent)(type, { bubbles: true, cancelable: true, button: 0, view: win(el) })); }
  function key(el, k) { el.dispatchEvent(new (win(el).KeyboardEvent)('keydown', { key: k, code: k, bubbles: true, cancelable: true })); }

  /* ---------- ARIA comboboxes (react-select, MUI, Headless UI ...) ---------- */
  function listboxFor(el) {
    var d = el.getRootNode(), ids = el.getAttribute('aria-controls') || el.getAttribute('aria-owns');
    var lb = ids && d.getElementById(ids.split(' ')[0]);
    if (lb) return lb;
    var all = arr(d.querySelectorAll('[role=listbox],[class*="-menu"],[class*="__menu"]')).filter(function (x) { return x.querySelector('[role=option],[class*="option"]'); });
    return all[all.length - 1] || null;
  }
  function optionNodes(el) {
    var lb = listboxFor(el); if (!lb) return [];
    return arr(lb.querySelectorAll('[role=option],[class*="__option"]')).filter(function (o) { return textOf(o); });
  }
  function controlOf(el) { return el.closest('[class*="control"]') || el.parentElement || el; }

  var api = {
    blocker: function () {
      var cap = deepAll('.g-recaptcha,[data-sitekey],.h-captcha,.cf-turnstile,iframe[src*="recaptcha"],iframe[src*="hcaptcha"],iframe[src*="turnstile"]')
        .filter(function (n) { return n.getAttribute('data-size') !== 'invisible'; });
      var pw = deepAll('input[type=password]').filter(visible);
      if (pw.length) return 'LOGIN';
      var txt = pageText();
      if (/verification code|verify your email|enter the code we sent/i.test(txt)) return 'VERIFICATION';
      if (cap.length) return 'CAPTCHA';
      return null;
    },
    readFields: function () {
      var out = [], seen = {};
      deepAll('input,select,textarea').forEach(function (el) {
        if (el.disabled || /^(submit|button|reset|image|hidden)$/.test(el.type) || !visible(el)) return;
        if (el.type === 'radio' || el.type === 'checkbox') {
          var group = deepAll('input[type=' + el.type + ']').filter(function (r) { return r.name && r.name === el.name; });
          if (group.length > 1) {
            var k = el.type + ':' + el.name; if (seen[k]) return; seen[k] = 1;
            out.push({ id: idOf(el), label: labelOf(el), type: el.type === 'radio' ? 'RADIO' : 'CHECKBOX_GROUP', required: group.some(isRequired), options: group.map(optionLabel), name: el.name, placeholder: '' });
            return;
          }
        }
        var opts = el.tagName === 'SELECT' ? arr(el.options).filter(function (o) { return o.value !== ''; }).map(function (o) { return norm(o.text); }) : [];
        out.push({ id: idOf(el), label: labelOf(el), type: typeOf(el), required: isRequired(el), options: opts, name: el.name || '', placeholder: el.placeholder || '' });
      });
      return out;
    },
    openCombo: function (id) {
      var el = byId(id); if (!el) return false;
      el.focus(); var c = controlOf(el);
      mouse(c, 'mousedown'); mouse(c, 'mouseup'); mouse(c, 'click'); key(el, 'ArrowDown');
      return true;
    },
    comboOptions: function (id) { var el = byId(id); return el ? optionNodes(el).map(textOf) : []; },
    pickCombo: function (id, value) {
      var el = byId(id); if (!el) return false;
      var hit = optionNodes(el).filter(function (o) { return textOf(o).toLowerCase() === String(value).toLowerCase(); })[0];
      if (!hit) return false;
      mouse(hit, 'mouseover'); mouse(hit, 'mousedown'); mouse(hit, 'mouseup'); mouse(hit, 'click');
      return true;
    },
    typeCombo: function (id, text) {           // search-as-you-type: put text in the box so the page filters / fetches suggestions
      var el = byId(id); if (!el) return false;
      el.focus(); setValue(el, text); return true;
    },
    closeCombo: function (id) { var el = byId(id); if (el) { key(el, 'Escape'); } return true; },
    fill: function (id, value) {
      var el = byId(id); if (!el) return false;
      if (el.type === 'radio' || el.type === 'checkbox') {
        var group = deepAll('input[type=' + el.type + ']').filter(function (r) { return r.name && r.name === el.name; });
        if (group.length > 1) {
          var wanted = String(value).split('|').map(function (x) { return x.trim().toLowerCase(); });
          var hit = false;
          group.forEach(function (r) { if (wanted.indexOf(optionLabel(r).toLowerCase()) >= 0) { if (!r.checked) r.click(); hit = true; } });
          return hit;
        }
        if (el.type === 'checkbox') { var want = /^(true|yes|1)$/i.test(value); if (el.checked !== want) el.click(); return true; }
      }
      if (el.tagName === 'SELECT') {
        var o = arr(el.options).filter(function (x) { return norm(x.text).toLowerCase() === String(value).toLowerCase(); })[0];
        if (!o) return false; setValue(el, o.value); return true;
      }
      setValue(el, value); return true;
    },
    attachFile: function (id, name, b64) {
      var el = byId(id); if (!el) return false;
      var w = win(el), bin = atob(b64), bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      var type = /\.pdf$/i.test(name) ? 'application/pdf' : /\.docx$/i.test(name) ? 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' : 'text/plain';
      var dt = new w.DataTransfer(); dt.items.add(new w.File([bytes], name, { type: type }));
      el.files = dt.files; el.dispatchEvent(new w.Event('input', { bubbles: true })); el.dispatchEvent(new w.Event('change', { bubbles: true }));
      return el.files.length === 1;
    },
    _buttons: function () {
      return deepAll('button,input[type=submit],input[type=button],a[role=button]').filter(function (b) { return visible(b) && !b.disabled; });
    },
    invalidFields: function () {
      var bad = deepAll('input,select,textarea').filter(function (e) { return visible(e) && !e.disabled && !e.checkValidity(); }).map(labelOf);
      deepAll('[aria-invalid="true"],.error,[class*="error-message"]').forEach(function (e) { var t = textOf(e); if (t && t.length < 120 && bad.indexOf(t) < 0) bad.push(t); });
      return bad.slice(0, 8);
    },
    advance: function () {
      var invalid = deepAll('input,select,textarea').filter(function (e) { return visible(e) && !e.disabled && !e.checkValidity(); });
      if (invalid.length) return 'INVALID';
      var btns = this._buttons().map(function (b) { return { b: b, t: norm(b.value || b.textContent).toLowerCase() }; });
      if (/thank you|application (has been )?(received|submitted)/i.test(pageText()) && !btns.length) return 'SUBMITTED';
      var next = btns.filter(function (x) { return /^(next|continue|save (and|&) continue|proceed)\b/.test(x.t); })[0];
      if (next) { next.b.click(); return 'NEXT'; }
      var fin = btns.filter(function (x) { return /submit|send application|apply|finish/.test(x.t) && !/back|previous/.test(x.t); })[0];
      if (fin) return 'REVIEW';             // never clicked here: the app decides (review-first vs auto-submit)
      return 'STUCK';
    },
    submit: function () {
      var fin = this._buttons().filter(function (b) { return /submit|send application|apply|finish/.test(norm(b.value || b.textContent).toLowerCase()); })[0];
      if (!fin) return false; fin.click();
      return true;
    },
    confirmed: function () { return /thank you|application (has been )?(received|submitted)/i.test(pageText()); }
  };
  window.__ap = api;
})();
