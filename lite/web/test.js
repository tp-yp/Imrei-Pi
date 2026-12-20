// Smoke test for the Android 4.4 edition: loads build/web/lite/index.html in jsdom with
// the modern built-ins removed (as in Chrome 30), so only core-js and shim.js supply them,
// then renders every prayer and walks the screens.
// Usage: node build.js && NODE_PATH=<dir with jsdom> node test.js
const fs = require('fs'), path = require('path');
const { JSDOM, VirtualConsole } = require('jsdom');
const OUT = path.join(__dirname, '../build/web/lite');
const REMOVE = ['Promise', 'Map', 'Set', 'WeakMap', 'WeakSet', 'Symbol', 'Intl', 'Reflect', 'Proxy', 'fetch', 'queueMicrotask'];

function load(noIntl) {
  return new Promise((resolve, reject) => {
    const vc = new VirtualConsole();
    const errors = [];
    vc.on('jsdomError', e => { errors.push(e.message); console.error('jsdom:', e.message); });
    vc.on('error', e => console.error('console.error:', e));
    const dom = new JSDOM(fs.readFileSync(path.join(OUT, 'index.html'), 'utf8'), {
      url: 'file://' + OUT + '/index.html', runScripts: 'dangerously', resources: 'usable',
      pretendToBeVisual: true, virtualConsole: vc,
      beforeParse(w) {
        for (const k of REMOVE) if (k !== 'Intl' || noIntl) { try { delete w[k]; } catch (e) {} w[k] = undefined; }
        delete w.Array.prototype.includes; delete w.Array.prototype.find; delete w.Array.prototype.findIndex;
        delete w.Array.from; delete w.Object.assign; delete w.Object.entries; delete w.Object.values;
        delete w.String.prototype.includes; delete w.String.prototype.startsWith; delete w.String.prototype.padStart;
        delete w.String.prototype.repeat; delete w.Number.isInteger; delete w.Math.trunc; delete w.Math.sign;
        delete w.Element.prototype.closest;
        w.Element.prototype.scrollIntoView = function () {};  // jsdom has none
      },
    });
    dom.window.addEventListener('load', () => resolve({ w: dom.window, errors }));
    setTimeout(() => reject(new Error('load timeout')), 60000);
  });
}

(async () => {
  let fails = 0, n = 0;
  for (const noIntl of [false, true]) {
    const { w, errors } = await load(noIntl);
    console.log('--- Intl ' + (noIntl ? 'removed' : 'present') + '; load errors: ' + errors.length);
    fails += errors.length;
    const R = w.SiduriReader;
    const dates = ['2026-12-16', '2027-01-08', '2027-03-23', '2027-04-22', '2027-09-02', '2027-10-16', '2027-12-29'];
    const nus = ['edot_mizrach', 'sfard', 'ashkenaz'];
    for (const d of dates) for (const nu of nus) for (const s of ['shacharit', 'mincha', 'maariv', 'omer']) {
      n++;
      try {
        const r = await R._build({ service: s, nusach: nu, date: d, withMinyan: true, isInIsrael: true });
        if (!r.html || r.html.length < (s === 'omer' ? 200 : 2000)) throw new Error('short html ' + (r.html || '').length);
      } catch (e) { fails++; console.log('FAIL', d, nu, s, e.message); }
    }
    for (const it of w.SiduronExtras.list()) {
      n++;
      try {
        const r = await R._build({ extra: it.id, nusach: 'ashkenaz', date: '2026-12-16' });
        if (!r.html || r.html.length < 200) throw new Error('short html');
      } catch (e) { fails++; console.log('FAIL extra', it.id, e.message); }
    }
    // screens: home → prayer → bar → sections → jump → settings → back
    const doc = w.document, click = el => el.dispatchEvent(new w.MouseEvent('click', { bubbles: true, clientY: 100 }));
    const items = doc.querySelectorAll('#app [data-open]');
    n++; if (items.length < 20) { fails++; console.log('FAIL home items', items.length); }
    click(doc.querySelector('[data-open="svc:shacharit"]'));
    await new Promise(r => setTimeout(r, 1500));
    const st = w.LiteApp._state();
    n++; if (st.screen !== 'reader' || doc.getElementById('content').innerHTML.length < 5000 || !st.reader.nav.length) {
      fails++; console.log('FAIL open shacharit', st.screen, doc.getElementById('content').innerHTML.slice(0, 300));
    }
    w.SiduriHost.onTapCenter();
    n++; if (/hidden/.test(doc.getElementById('bar').className)) { fails++; console.log('FAIL bar'); }
    click(doc.querySelector('[data-act="nav"]'));
    const jumps = doc.querySelectorAll('[data-jump]');
    n++; if (jumps.length !== st.reader.nav.length) { fails++; console.log('FAIL nav list'); }
    click(jumps[2]);
    n++; if (w.LiteApp._state().screen !== 'reader') { fails++; console.log('FAIL jump'); }
    w.LiteApp.back();
    n++; if (w.LiteApp._state().screen !== 'home') { fails++; console.log('FAIL back to home'); }
    click(doc.querySelector('[data-go="settings"]'));
    click(doc.querySelector('[data-set="theme"][data-val="\\"dark\\""]'));
    await new Promise(r => setTimeout(r, 50));
    const css = doc.getElementById('siduri-css').textContent;
    n++; if (css.indexOf('#000000') < 0 || /var\(--/.test(css)) { fails++; console.log('FAIL css vars', (css.match(/.{40}(#000000|var\(--).{40}/) || [])[0]); }
    click(doc.querySelector('[data-step="fontSize"][data-d="2"]'));
    n++; if (w.LiteApp._state().settings.fontSize !== 24) { fails++; console.log('FAIL font step'); }
    w.LiteApp.back();
    click(doc.querySelector('[data-open="teh:daily"]'));
    await new Promise(r => setTimeout(r, 500));
    n++; if (doc.getElementById('content').innerHTML.indexOf('פרק') < 0) { fails++; console.log('FAIL tehillim'); }
    w.LiteApp.back();
    click(doc.querySelector('[data-open="extra:birkat_hamazon"]'));
    await new Promise(r => setTimeout(r, 800));
    n++; if (doc.getElementById('content').innerHTML.length < 3000) { fails++; console.log('FAIL birkat hamazon'); }
    w.close();
  }
  console.log(`${n - fails}/${n} passed`);
  process.exit(fails ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
