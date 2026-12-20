/* What the Android 4.4 WebView (Chrome 30–33) lacks and the reader uses.
 * core-js (loaded before this) covers the JavaScript built-ins; these are DOM/CSS. */
(function (global) {
  'use strict';
  var doc = global.document, EP = global.Element && global.Element.prototype;

  if (EP && !EP.matches) EP.matches = EP.webkitMatchesSelector || EP.msMatchesSelector;
  if (EP && !EP.closest) {
    EP.closest = function (sel) {
      var el = this;
      while (el && el.nodeType === 1) { if (el.matches(sel)) return el; el = el.parentNode; }
      return null;
    };
  }
  // Before Chrome 44 the page scrolls on <body>, not on <html>.
  if (!('scrollingElement' in doc)) {
    Object.defineProperty(doc, 'scrollingElement', {
      configurable: true,
      get: function () { return doc.body || doc.documentElement; },
    });
  }
  if (!global.requestAnimationFrame) {
    global.requestAnimationFrame = global.webkitRequestAnimationFrame || function (cb) {
      return setTimeout(function () { cb(Date.now()); }, 16);
    };
  }
  if (!global.performance) global.performance = {};
  if (!global.performance.now) { var t0 = Date.now(); global.performance.now = function () { return Date.now() - t0; }; }

  // Some old WebViews have no Intl. hebcal touches Intl.DateTimeFormat when it loads; the
  // engine never formats times with it, so a plain en-US, local-time stand-in is enough.
  if (typeof global.Intl === 'undefined') {
    var pad = function (n) { return (n < 10 ? '0' : '') + n; };
    var DTF = function (locale, opts) {
      if (!(this instanceof DTF)) return new DTF(locale, opts);
      this._o = opts || {};
    };
    DTF.prototype.format = function (d) {
      d = d == null ? new Date() : new Date(+d);
      return pad(d.getMonth() + 1) + '/' + pad(d.getDate()) + '/' + d.getFullYear() + ', ' +
        pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
    };
    DTF.prototype.formatToParts = function (d) {
      d = d == null ? new Date() : new Date(+d);
      return [['month', pad(d.getMonth() + 1)], ['literal', '/'], ['day', pad(d.getDate())], ['literal', '/'],
        ['year', String(d.getFullYear())], ['literal', ', '], ['hour', pad(d.getHours())], ['literal', ':'],
        ['minute', pad(d.getMinutes())], ['literal', ':'], ['second', pad(d.getSeconds())]]
        .map(function (p) { return { type: p[0], value: p[1] }; });
    };
    DTF.prototype.resolvedOptions = function () { return { locale: 'en-US', calendar: 'gregory', numberingSystem: 'latn', timeZone: this._o.timeZone || 'UTC' }; };
    DTF.supportedLocalesOf = function () { return ['en-US']; };
    global.Intl = { DateTimeFormat: DTF };
  }

  // CSS variables: reader.js sets "--fs", "--bg"… on <html>. Keep them here and write the
  // stylesheet (window.SIDURI_CSS, built from reader.css + lite.css) with the values filled in.
  var vars = {}, style = null, pending = false;
  (function defaults() {
    var m = /:root\s*\{([^}]*)\}/.exec(global.SIDURI_CSS || '');
    if (!m) return;
    m[1].split(';').forEach(function (d) {
      var i = d.indexOf(':');
      if (i > 0) vars[d.slice(0, i).trim()] = d.slice(i + 1).trim();
    });
  })();
  function render() {
    pending = false;
    if (!style) { style = doc.createElement('style'); style.id = 'siduri-css'; (doc.head || doc.documentElement).appendChild(style); }
    style.textContent = String(global.SIDURI_CSS || '').replace(/var\((--[\w-]+)\)/g, function (all, name) {
      return vars[name] != null ? vars[name] : '';
    });
  }
  global.SiduriCss = {
    set: function (name, value) { vars[name] = String(value); if (!pending) { pending = true; setTimeout(render, 0); } },
    get: function (name) { return vars[name]; },
    now: render,
  };
  // On the prototype: an expando on one style object may not survive garbage collection.
  var SP = global.CSSStyleDeclaration.prototype, setProp = SP.setProperty;
  SP.setProperty = function (name, value, prio) {
    if (String(name).indexOf('--') === 0) { global.SiduriCss.set(name, value); return; }
    return setProp.call(this, name, value, prio || '');
  };
  render();
})(window);
