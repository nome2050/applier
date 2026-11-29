/* Applier page helper. Injected into the in-app WebView; also exercised in headless Chromium by tools/test_agent_js.js.
 * It reads form controls into a neutral description and fills them the way a user would (real events fired).
 * It does not fake input timing or evade bot checks: CAPTCHAs / logins are reported to the app, which hands off to the user. */
(function () {
  if (window.__ap) return;
  var seq = 0;
  var norm = function (s) { return (s || '').replace(/\s+/g, ' ').replace(/\*/g, '').trim(); };
  var visible = function (el) {
    if (el.type === 'file') {            // often styled away on purpose; only require that no ancestor is hidden
      for (var p = el.parentElement; p; p = p.parentElement) { if (getComputedStyle(p).display === 'none') return false; }
      return true;
    }
    var s = getComputedStyle(el), r = el.getBoundingClientRect();
    return s.display !== 'none' && s.visibility !== 'hidden' && (r.width > 0 || r.height > 0) && el.type !== 'hidden';
  };
  var idOf = function (el) { if (!el.dataset.apId) el.dataset.apId = 'ap' + (++seq); return el.dataset.apId; };
  var byId = function (id) { return document.querySelector('[data-ap-id="' + id + '"]'); };

  function labelOf(el) {
    if (el.type === 'radio') {           // a radio group is named by its legend / aria-label, not by one option
      var g = el.closest('fieldset,[role=radiogroup]');
      var gl = g && (g.getAttribute('aria-label') || (g.querySelector('legend') || {}).textContent);
      if (gl) return norm(gl);
    }
    var t = el.getAttribute('aria-label'); if (t) return norm(t);
    var lb = el.getAttribute('aria-labelledby');
    if (lb) { var n = document.getElementById(lb.split(' ')[0]); if (n) return norm(n.textContent); }
    if (el.id) { var l = document.querySelector('label[for="' + CSS.escape(el.id) + '"]'); if (l) return norm(l.textContent); }
    var wrap = el.closest('label');
    if (wrap) { var c = wrap.cloneNode(true); c.querySelectorAll('input,select,textarea').forEach(function (x) { x.remove(); }); if (norm(c.textContent)) return norm(c.textContent); }
    var fs = el.closest('fieldset'); if (fs && fs.querySelector('legend')) return norm(fs.querySelector('legend').textContent);
    var prev = el.previousElementSibling; if (prev && /label|span|div|p/i.test(prev.tagName) && norm(prev.textContent).length < 120) return norm(prev.textContent);
    return norm(el.placeholder || el.name || '');
  }
  function optionLabel(r) {
    var wrap = r.closest('label'); if (wrap) return norm(wrap.textContent);
    if (r.id) { var l = document.querySelector('label[for="' + CSS.escape(r.id) + '"]'); if (l) return norm(l.textContent); }
    return r.value;
  }
  function typeOf(el) {
    var tag = el.tagName.toLowerCase();
    if (tag === 'select') return 'SELECT';
    if (tag === 'textarea') return 'TEXTAREA';
    var t = (el.type || 'text').toLowerCase();
    return ({ email: 'EMAIL', tel: 'TEL', url: 'URL', number: 'NUMBER', radio: 'RADIO', checkbox: 'CHECKBOX', file: 'FILE', date: 'DATE', text: 'TEXT' })[t] || 'UNKNOWN';
  }
  function setValue(el, v) {
    var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : el.tagName === 'SELECT' ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
    var setter = Object.getOwnPropertyDescriptor(proto, 'value').set;   // works with React-controlled inputs
    el.focus(); setter.call(el, v);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    el.dispatchEvent(new Event('blur', { bubbles: true }));
  }

  window.__ap = {
    blocker: function () {
      if (document.querySelector('.g-recaptcha,[data-sitekey],.h-captcha,.cf-turnstile,iframe[src*="recaptcha"],iframe[src*="hcaptcha"],iframe[src*="turnstile"]')) return 'CAPTCHA';
      var pw = document.querySelector('input[type=password]');
      if (pw && visible(pw)) return 'LOGIN';
      if (/verification code|verify your email|enter the code we sent/i.test(document.body.innerText || '')) return 'VERIFICATION';
      return null;
    },
    readFields: function () {
      var out = [], seenGroups = {};
      document.querySelectorAll('input,select,textarea').forEach(function (el) {
        if (!visible(el) || el.disabled || /^(submit|button|reset|image|hidden)$/.test(el.type)) return;
        if (el.type === 'radio') {
          if (seenGroups[el.name]) return; seenGroups[el.name] = 1;
          var group = Array.prototype.slice.call(document.querySelectorAll('input[type=radio]')).filter(function (r) { return r.name === el.name; });
          out.push({ id: idOf(el), label: labelOf(el), type: 'RADIO', required: group.some(function (r) { return r.required; }), options: group.map(optionLabel), name: el.name, placeholder: '' });
          return;
        }
        var opts = el.tagName === 'SELECT' ? Array.prototype.slice.call(el.options).filter(function (o) { return o.value !== ''; }).map(function (o) { return norm(o.text); }) : [];
        out.push({ id: idOf(el), label: labelOf(el), type: typeOf(el), required: el.required || el.getAttribute('aria-required') === 'true', options: opts, name: el.name || '', placeholder: el.placeholder || '' });
      });
      return out;
    },
    fill: function (id, value) {
      var el = byId(id); if (!el) return false;
      if (el.type === 'radio') {
        var group = Array.prototype.slice.call(document.querySelectorAll('input[type=radio]')).filter(function (r) { return r.name === el.name; });
        var hit = group.filter(function (r) { return optionLabel(r).toLowerCase() === String(value).toLowerCase(); })[0];
        if (!hit) return false; hit.click(); return true;
      }
      if (el.type === 'checkbox') { var want = /^(true|yes|1)$/i.test(value); if (el.checked !== want) el.click(); return true; }
      if (el.tagName === 'SELECT') {
        var o = Array.prototype.slice.call(el.options).filter(function (x) { return norm(x.text).toLowerCase() === String(value).toLowerCase(); })[0];
        if (!o) return false; setValue(el, o.value); return true;
      }
      setValue(el, value); return true;
    },
    attachFile: function (id, name, b64) {
      var el = byId(id); if (!el) return false;
      var bin = atob(b64), bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      var type = /\.pdf$/i.test(name) ? 'application/pdf' : /\.docx$/i.test(name) ? 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' : 'text/plain';
      var dt = new DataTransfer(); dt.items.add(new File([bytes], name, { type: type }));
      el.files = dt.files; el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true }));
      return el.files.length === 1;
    },
    _buttons: function () {
      return Array.prototype.slice.call(document.querySelectorAll('button,input[type=submit],input[type=button],a[role=button]')).filter(visible);
    },
    advance: function () {
      var invalid = Array.prototype.slice.call(document.querySelectorAll('input,select,textarea')).filter(function (e) { return visible(e) && !e.disabled && !e.checkValidity(); });
      if (invalid.length) return 'INVALID';
      var btns = this._buttons().map(function (b) { return { b: b, t: norm(b.value || b.textContent).toLowerCase() }; });
      if (document.body.innerText.match(/thank you|application (has been )?(received|submitted)/i) && !btns.length) return 'SUBMITTED';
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
    confirmed: function () { return /thank you|application (has been )?(received|submitted)/i.test(document.body.innerText || ''); }
  };
})();
