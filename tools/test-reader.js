// Smoke test for the WebView reader: loads reader.html in jsdom with the engine
// and renders every prayer in every nusach on a set of dates.
// Usage: NODE_PATH=<dir with jsdom> node tools/test-reader.js
const fs = require('fs'), path = require('path'), os = require('os');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.resolve(__dirname, '..');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'siduri-'));
fs.cpSync(path.join(root, 'app/build/engine/siddur'), dir, { recursive: true });
fs.cpSync(path.join(root, 'app/src/main/assets/siddur'), dir, { recursive: true });

function load() {
  return new Promise((resolve, reject) => {
    const vc = new VirtualConsole();
    vc.on('jsdomError', e => console.error('jsdom:', e.message));
    const dom = new JSDOM(fs.readFileSync(path.join(dir, 'reader.html'), 'utf8'), {
      url: 'file://' + dir + '/reader.html', runScripts: 'dangerously', resources: 'usable',
      pretendToBeVisual: true, virtualConsole: vc,
    });
    dom.window.addEventListener('load', () => resolve(dom.window));
    setTimeout(() => reject(new Error('load timeout')), 30000);
  });
}

(async () => {
  const w = await load();
  const R = w.SiduriReader;
  let fails = 0, n = 0;
  const dates = ['2026-12-16', '2026-12-19', '2027-01-08', '2027-03-23', '2027-04-22', '2027-04-27',
    '2027-06-11', '2027-09-02', '2027-10-16', '2027-12-29'];
  const nus = ['edot_mizrach', 'sfard', 'ashkenaz'];
  const services = ['shacharit', 'mincha', 'maariv', 'omer'];
  for (const d of dates) for (const nu of nus) for (const s of services) for (const minyan of [true, false]) {
    n++;
    try {
      const r = await R._build({ service: s, nusach: nu, date: d, withMinyan: minyan, isInIsrael: true });
      if (!r.html || r.html.length < (s === 'omer' ? 200 : 2000)) throw new Error('short html ' + (r.html || '').length);
      if (s === 'shacharit' && d === '2026-12-16' && nu === 'ashkenaz' && minyan)
        console.log('sample', r.title, r.html.length, 'nav', r.nav.length, JSON.stringify(r.nav.slice(0, 3)));
    } catch (e) { fails++; console.log('FAIL', d, nu, s, minyan, e.message); }
  }
  for (const it of w.SiduronExtras.list()) for (const nu of nus) {
    n++;
    try {
      const r = await R._build({ extra: it.id, nusach: nu, date: '2026-12-16' });
      if (!r.html || r.html.length < 200) throw new Error('short html');
    } catch (e) { fails++; console.log('FAIL extra', it.id, nu, e.message); }
  }
  // display transforms
  R._state.display.nikud = false;
  const t = R._transform('בָּרוּךְ אַתָּה יְהֹוָה');
  console.log('no-nikud:', t);
  // a full open() round trip
  await R.open({ service: 'mincha', nusach: 'sfard', date: '2026-12-16', display: { nikud: true } });
  console.log('content length after open:', w.document.getElementById('content').innerHTML.length);
  // personal prayer
  const c = await R._build({ custom: { title: 'שלי', text: '# פתיחה\n> לאמר בעמידה\nשורה א\nשורה ב\n\n# סיום\nשורה ג' } });
  n++; if (c.nav.length !== 2 || !c.html.includes('s-instruction')) { fails++; console.log('FAIL custom', JSON.stringify(c)); }
  // open at a section chosen by name (rule "open at section")
  {
    const params = { service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-16' };
    const b = await R._build(params);
    const target = b.nav[Math.min(3, b.nav.length - 1)];
    const label = target.label.replace(/[\u0591-\u05C7]/g, '');
    let jumped = null; const orig = R.jump; R.jump = a => { jumped = a; };
    await R.open(Object.assign({ section: label }, params));
    R.jump = orig;
    n++; if (jumped !== target.anchor) { fails++; console.log('FAIL section jump', label, jumped, target.anchor); }
    else console.log('section jump ok:', label);
    n++; if (typeof R.navFor !== 'function') { fails++; console.log('FAIL navFor api'); }
  }
  // Tehillim (public-domain text from assets/tehillim) through the personal-prayer format
  {
    const fs = require('fs'), path = require('path');
    const T = JSON.parse(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/tehillim/tehillim.json'), 'utf8'));
    n++; if (T.length !== 150 || T[118].length !== 176) { fails++; console.log('FAIL tehillim data', T.length); }
    const text = [1, 2, 3].map(c => '# פרק ' + c + '\n' + T[c - 1].join('\n') + '\n').join('\n');
    const r = await R._build({ custom: { title: 'תהילים', text } });
    n++; if (r.nav.length !== 3 || r.html.split('s-line').length - 1 !== T[0].length + T[1].length + T[2].length) { fails++; console.log('FAIL tehillim render', r.nav.length); }
  }
  // ואתה קדוש: only מוצאי שבת (not before a week with יום טוב), פורים night
  {
    const H = w.hebcal;
    const iso = d => d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
    const purim = iso(new H.HDate(14, H.HDate.isLeapYear(5787) ? 'Adar II' : 'Adar', 5787).greg());
    const pesach = new H.HDate(15, 'Nisan', 5787).greg();
    let sunBefore = new Date(pesach); while (sunBefore.getDay() !== 0) sunBefore = new Date(sunBefore.getTime() - 864e5);
    const cases = [['2026-12-20', true], ['2026-12-22', false], ['2026-12-24', false], [purim, true], [iso(sunBefore), false]];
    for (const nu of ['ashkenaz', 'sfard', 'edot_mizrach']) for (const [d, want] of cases) {
      const r = await R._build({ service: 'maariv', nusach: nu, date: d, isInIsrael: true });
      const has = r.nav.some(x => x.label === 'ואתה קדוש');
      n++; if (has !== want) { fails++; console.log('FAIL kadosh', nu, d, 'has', has); }
    }
    console.log('kadosh checked; purim', purim, 'sunday before pesach', iso(sunBefore));
  }
  // gender wording: only the reader's form stays
  {
    const strip = h => h.replace(/<[^>]+>/g, ' ').replace(/[\u0591-\u05C7]/g, '');
    for (const nu of ['ashkenaz', 'sfard', 'edot_mizrach']) {
      const r = await R._build({ service: 'shacharit', nusach: nu, date: '2026-12-21' });
      const m = strip(R._gender(r.html, 'male')), f = strip(R._gender(r.html, 'female'));
      const ok = !/\((לנקבה|נשים אומרות|האשה אומרת)/.test(m + f) && !/נשים אומרות|גברים מברכים/.test(m) && m.includes('שלא עשני אשה') && !m.includes('כרצונו ') &&
        f.includes('שעשני כרצונו') && !f.includes('שלא עשני אשה') && f.includes('גויה') && f.includes('שפחה') && /מודה /.test(m) && /מודה/.test(f);
      n++; if (!ok) { fails++; console.log('FAIL gender', nu); }
    }
  }
  // פסוקי דזמרא with טעמי המקרא (נוסח אשכנז), bundled verses
  {
    const TE = /[\u0591-\u05AF]/;
    const on = await R._build({ service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-21' });
    const off = await R._build({ service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-21', teamimPsukei: false });
    const cnt = h => (h.match(/[\u0591-\u05AF]/g) || []).length;
    const V = w.SIDURI_TEAMIM_VERSES, words = k => V[k].split(' ').slice(0, 3).join(' ');
    const txt = h => h.replace(/<[^>]+>/g, '').replace(/\s+/g, ' ');
    const okOn = ['שמות|15|1', 'תהילים|30|4', 'תהילים|150|1'].every(k => txt(on.html).includes(words(k))) && cnt(on.html) > cnt(off.html) + 800;
    const okOff = !off.html.includes(words('שמות|15|1'));
    n++; if (!okOn || !okOff) { fails++; console.log('FAIL teamim', okOn, okOff, cnt(on.html), cnt(off.html)); }
    else console.log('teamim marks on/off:', cnt(on.html), cnt(off.html));
  }
  // whole Bible passages outside פסוקי דזמרא with טעמי המקרא: only the marks change, never a letter
  {
    const box = h => { const d = w.document.createElement('div'); d.innerHTML = h; return d; };
    const bare = t => t.replace(/[^א-ת]/g, '').replace(/[וי]/g, '');
    const line = (d, start) => [...d.querySelectorAll('.s-line')].find(e => bare(e.textContent).startsWith(bare(start)));
    const has = e => !!e && (e.textContent.match(/[\u0591-\u05AF]/g) || []).length > 3;
    const cases = [
      [{ extra: 'tikkun_chatzot' }, ['על נהרות בבל', 'מזמור לאסף אלהים באו', 'זכר יהוה מה היה', 'הבט משמים', 'למנצח משכיל', 'שיר המעלות בשוב'], ['אנא יהוה', 'אשמנו']],
      [{ service: 'shacharit' }, ['שמע ישראל', 'ואהבת את יהוה', 'והיה אם שמע', 'ויאמר יהוה אל משה לאמר דבר', 'ויהי אחר הדברים'], ['אדני שפתי', 'יהיו לרצון', 'ברוך שאמר']],
    ];
    for (const nu of ['ashkenaz', 'sfard', 'edot_mizrach']) for (const [q, yes, no] of cases) {
      const p = Object.assign({ nusach: nu, date: '2026-12-31', withMinyan: true, isInIsrael: true }, q);
      const r = await R._build(p), d = box(R._polish(r.html, p)), off = box(R._polish(r.html, Object.assign({ teamimPsukei: false }, p)));
      const bad = yes.filter(t => !has(line(d, t)) || has(line(off, t))).concat(no.filter(t => has(line(d, t))));
      n++; if (bad.length || bare(d.textContent) !== bare(box(r.html).textContent)) { fails++; console.log('FAIL passages', nu, JSON.stringify(q), bad); }
    }
  }
  // paragraphs that the engine keeps in one block are spaced; קדיש is not
  {
    const p = { service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-31', withMinyan: true, isInIsrael: true };
    const d = w.document.createElement('div'); d.innerHTML = R._polish((await R._build(p)).html, p);
    const at = t => [...d.querySelectorAll('.s-line')].filter(e => e.textContent.replace(/[^א-ת ]/g, '').startsWith(t));
    const apart = ['הודו ליהוה קראו', 'ויושע יהוה', 'אלו דברים שאין', 'אין כאלהינו', 'אהבה רבה'].filter(t => !at(t).some(e => e.classList.contains('s-para')));
    n++; if (apart.length || at('יהא שמה רבא').some(e => e.classList.contains('s-para'))) { fails++; console.log('FAIL paragraphs', apart); }
  }
  // auto-scroll: time off the screen is not scrolled; the scrolling goes on by itself after coming back,
  // also when the system took the touch that left the app (touchcancel)
  {
    await R.open({ service: 'mincha', nusach: 'ashkenaz', date: '2026-12-31', display: { tapPause: false, speed: 10 } });
    const raf = w.requestAnimationFrame, sc = w.document.scrollingElement || w.document.documentElement;
    let cb = null, t = w.performance.now() + 5000;
    const run = ms => { for (const end = t + ms; t < end;) { t += 16; const f = cb; cb = null; if (f) f(t); } };
    w.requestAnimationFrame = f => { cb = f; return 1; };
    const touch = name => w.document.dispatchEvent(Object.assign(new w.Event(name), { touches: [{ clientX: 1, clientY: 1 }] }));
    sc.scrollTop = 0; R.autoscroll(true); run(1000);
    const a = sc.scrollTop; t += 600000; run(32);
    const b = sc.scrollTop; run(1000);
    const c = sc.scrollTop; R.hold(true); run(1000);
    const d = sc.scrollTop; R.hold(false); run(1000);
    const e = sc.scrollTop; touch('touchstart'); run(1000);
    const f = sc.scrollTop; touch('touchcancel'); run(2000);
    const g = sc.scrollTop;
    R.autoscroll(false); w.requestAnimationFrame = raf;
    n++; if (!(a > 0 && b - a < 20 && c > b && d === c && e > d && f === e && g > f)) { fails++; console.log('FAIL auto-scroll return', a, b, c, d, e, f, g); }
  }
  // tapPause: a tap pauses the auto-scroll, another resumes it
  {
    await R.open({ service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-21', display: { tapPause: true } });
    R.toggleAutoscroll();
    const click = () => w.document.getElementById('content').dispatchEvent(new w.MouseEvent('click', { bubbles: true, clientY: 100 }));
    click(); const p1 = R._paused(); click(); const p2 = R._paused();
    click(); R.toggleAutoscroll(); const p3 = R._paused();
    n++; if (!(p1 === true && p2 === false && p3 === false)) { fails++; console.log('FAIL tapPause', p1, p2, p3); }
  }
  // תחנון: the rest of תחנון after אבינו מלכנו is shown on days without it, and אבינו מלכנו on a fast
  {
    const P = h => h.replace(/<[^>]+>/g, ' ').replace(/[\u0591-\u05C7]/g, '').replace(/\s+/g, ' ');
    const want = [['ashkenaz', 'mincha', ['ויאמר דוד אל גד', 'שומר ישראל', 'ואנחנו לא נדע', 'תתקבל צלותהון']],
      ['sfard', 'mincha', ['ויאמר דוד אל גד', 'ואנחנו לא נדע', 'תתקבל צלותהון']],
      ['sfard', 'shacharit', ['ויאמר דוד אל גד', 'ואנחנו לא נדע', 'חצי קדיש']],
      ['ashkenaz', 'shacharit', ['ויאמר דוד אל גד', 'ואנחנו לא נדע']]];
    for (const [nu, svc, words] of want) {
      const t = P((await R._build({ service: svc, nusach: nu, date: '2026-12-29', withMinyan: true, isInIsrael: true })).html);
      const miss = words.filter(w => !t.includes(w)) .concat(t.includes('אבינו מלכנו, חטאנו לפניך') ? ['(avinu on a plain day)'] : []);
      n++; if (miss.length) { fails++; console.log('FAIL tachanun', nu, svc, miss); }
    }
    for (const nu of ['ashkenaz', 'sfard']) {
      const t = P((await R._build({ service: 'mincha', nusach: nu, date: '2026-12-20', withMinyan: true, isInIsrael: true })).html);
      n++; if (!t.includes('אבינו מלכנו, חטאנו לפניך') || !t.includes('שומר ישראל')) { fails++; console.log('FAIL avinu fast', nu); }
    }
  }
  // רשימת שמות: the names go into רפאנו before "כי אל", in every nusach and service
  {
    const P = h => h.replace(/<[^>]+>/g, ' ').replace(/[\u0591-\u05C7]/g, '').replace(/\s+/g, ' ');
    for (const nu of ['ashkenaz', 'sfard', 'edot_mizrach']) for (const svc of ['shacharit', 'mincha', 'maariv']) {
      await R.open({ service: svc, nusach: nu, date: '2026-12-29', names: ['ראובן בן לאה'], display: {} });
      const t = P(R._state.raw), i = t.indexOf('לחולה ראובן בן לאה בתוך שאר חולי ישראל'), k = t.indexOf('כי אל', i);
      n++; if (i < 0 || k < 0 || k - i > 60) { fails++; console.log('FAIL names', nu, svc, i, k); }
    }
    await R.open({ extra: 'tefila_lecholeh', nusach: 'ashkenaz', date: '2026-12-29', names: ['שרה בת רבקה', 'לאה בת רחל'], display: {} });
    const t = P(R._state.raw);
    n++; if (!t.includes('לחולות') || !t.includes('שרה בת רבקה, לאה בת רחל') || t.includes(':=:=')) { fails++; console.log('FAIL names lecholeh', t); }
  }
  // bookmarks: jump by the raw section label
  {
    await R.open({ service: 'shacharit', nusach: 'ashkenaz', date: '2026-12-29', display: {} });
    w.Element.prototype.scrollIntoView = w.Element.prototype.scrollIntoView || function () {};
    const nav = R._state.nav || [];
    const target = nav[Math.min(5, nav.length - 1)];
    n++; if (!target || R.jumpLabel(target.label) !== true || R.jumpLabel('אין כזה קטע') !== false) { fails++; console.log('FAIL bookmark jump'); }
  }
  // the first 30 days of a seasonal change: the inserts are colored
  for (const [nu, date, season, want] of [['ashkenaz', '2026-12-10', { bracha: 'winter' }, 'טל ומטר'], ['edot_mizrach', '2027-04-25', { mashiv: 'summer', bracha: 'summer' }, 'ברכנו'],
      ['sfard', '2026-10-12', { mashiv: 'winter' }, 'משיב הרוח']]) {
    await R.open({ service: 'shacharit', nusach: nu, date, season, isInIsrael: true, display: {} });
    const t = w.document.createElement('div'); t.innerHTML = R._state.raw;
    const hit = [...t.querySelectorAll('[class*="s-season-"]')].map(e => e.textContent.replace(/[\u0591-\u05C7]/g, ''));
    n++; if (!hit.some(x => x.includes(want)) || hit.length > 8) { fails++; console.log('FAIL season', nu, date, hit); }
  }
  // heading navigation API exists
  n++; if (typeof R.heading !== 'function' || typeof R.showSample !== 'function') { fails++; console.log('FAIL api'); }
  console.log(`${n - fails}/${n} passed`);
  process.exit(fails ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
