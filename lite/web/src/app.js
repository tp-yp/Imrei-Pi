/* אמרי פי — Android 4.4 edition. The whole app in one page:
 * home (today's prayers), reader (reader.js + the siduron engine), sections, settings, zmanim.
 * window.LiteNative is the Android side (MainActivity.kt); in a desktop browser it is mocked.
 * Shabbat and Yom Tov prayers are never offered (the app's rule: no phone use then).
 */
(function (global) {
  'use strict';
  var doc = global.document;
  var N = global.LiteNative || null;

  var DEFAULTS = {
    nusach: 'edot_mizrach', city: 'jerusalem', withMinyan: true, gender: 'male', purimDate: 'fourteenth',
    theme: 'light', fontFamily: 'Frank Ruehl CLM', fontSize: 22, lineHeight: 1.5, align: 'right',
    divineName: 'yy', nikud: true, teamim: true, speed: 3, keepOn: true, fullscreen: false,
  };

  var EXTRAS = [
    ['birkat_hamazon', 'ברכת המזון', 'ברכות הנהנין'],
    ['meein_shalosh', 'ברכה מעין שלוש', 'ברכות הנהנין'],
    ['borei_nefashot', 'בורא נפשות', 'ברכות הנהנין'],
    ['asher_yatzar', 'אשר יצר', 'ברכות הנהנין'],
    ['tefilat_haderech', 'תפילת הדרך', 'תפילות'],
    ['kriat_shema_al_hamita', 'קריאת שמע שעל המיטה', 'תפילות'],
    ['kiddush_levana', 'קידוש לבנה', 'תפילות'],
    ['tikkun_chatzot', 'תיקון חצות', 'תפילות'],
    ['avinu_malkenu', 'אבינו מלכנו', 'תפילות'],
    ['havdala', 'הבדלה', 'תפילות'],
    ['tefila_kenisa_beit_midrash', 'תפילה בכניסה לבית המדרש', 'תפילות'],
    ['tefila_yetzia_beit_midrash', 'תפילה ביציאה מבית המדרש', 'תפילות'],
    ['tefila_lecholeh', 'תפילה לחולה', 'תפילות'],
    ['vayiten_lecha', 'ויתן לך', 'תפילות'],
    ['hadlakat_ner_chanukah', 'הדלקת נרות חנוכה', 'מועדים ואירועים'],
    ['megillat_esther', 'מגילת אסתר', 'מועדים ואירועים'],
    ['megillat_eicha', 'מגילת איכה', 'מועדים ואירועים'],
    ['kinot_tisha_beav', 'קינות לתשעה באב', 'מועדים ואירועים'],
    ['sheva_brachot', 'שבע ברכות', 'מועדים ואירועים'],
    ['brit_milah', 'סדר ברית מילה', 'מועדים ואירועים'],
  ];
  var SERVICES = { shacharit: 'שחרית', mincha: 'מנחה', maariv: 'ערבית', omer: 'ספירת העומר', slichot: 'סליחות' };
  var FONTS = [
    ['Frank Ruehl CLM', 'פרנק ריהל'], ['David Libre', 'דוד'], ['Keter YG', 'כתר'], ['Shofar', 'שופר'],
    ['Alef', 'אלף'], ['Simple CLM', 'סימפל'], ['Stam Ashkenaz CLM', 'סת״ם'], ['', 'גופן המכשיר'],
  ];
  // The accepted division of Tehillim by the days of the Hebrew month: [chapter, from verse, to verse].
  var MONTH = [[1, 9], [10, 17], [18, 22], [23, 28], [29, 34], [35, 38], [39, 43], [44, 48], [49, 54], [55, 59],
    [60, 65], [66, 68], [69, 71], [72, 76], [77, 78], [79, 82], [83, 87], [88, 89], [90, 96], [97, 103],
    [104, 105], [106, 107], [108, 112], [113, 118], [119, 119, 1, 96], [119, 119, 97, 176], [120, 134],
    [135, 139], [140, 144], [145, 150]];

  /* ────────────── native side ────────────── */
  var mock = {
    s: '{}',
    getSettings: function () { return this.s; },
    setSettings: function (j) { this.s = j; },
    day: function () {
      var t = new Date(), iso = t.getFullYear() + '-' + ('0' + (t.getMonth() + 1)).slice(-2) + '-' + ('0' + t.getDate()).slice(-2);
      var h = t.getHours(), cur = h < 12 ? 'shacharit' : h < 17 ? 'mincha' : 'maariv';
      var order = { shacharit: ['shacharit', 'mincha', 'maariv'], mincha: ['mincha', 'maariv', 'shacharit'], maariv: ['maariv', 'shacharit', 'mincha'] }[cur];
      return JSON.stringify({ place: 'ירושלים', israel: true, current: cur, restDay: false, hebrewDate: '', dayInfo: '',
        services: order, seasonal: [], hebDay: t.getDate(), monthDays: 30, dayDate: iso,
        dates: { shacharit: iso, mincha: iso, maariv: iso, omer: iso, slichot: iso } });
    },
    zmanim: function () { return JSON.stringify({ place: 'ירושלים', hebrewDate: '', list: [] }); },
    cities: function () { return JSON.stringify([{ id: 'jerusalem', name: 'ירושלים', israel: true }]); },
    keepScreenOn: function () {}, fullscreen: function () {}, exit: function () {}, version: function () { return 'dev'; },
  };
  var host = N || mock;
  function nat(name) {
    try { return host[name].apply(host, Array.prototype.slice.call(arguments, 1)); } catch (e) { return null; }
  }
  function natJson(name) { try { return JSON.parse(nat(name) || 'null'); } catch (e) { return null; } }

  /* ────────────── settings ────────────── */
  var S = (function () {
    var o = {}, saved = natJson('getSettings') || {}, k;
    for (k in DEFAULTS) o[k] = DEFAULTS[k];
    for (k in saved) if (Object.prototype.hasOwnProperty.call(DEFAULTS, k)) o[k] = saved[k];
    return o;
  })();
  function save() { nat('setSettings', JSON.stringify(S)); }

  function colors() {
    return S.theme === 'dark'
      ? { bg: '#000000', text: '#E8E6E3', instr: '#B3A48A', accent: '#E0B050', subtle: 'rgba(224,176,80,0.14)', dark: true }
      : { bg: '#FFFDF8', text: '#1B1B1B', instr: '#6B5B3E', accent: '#8A5A00', subtle: 'rgba(138,90,0,0.14)', dark: false };
  }
  function display() {
    return {
      divineName: S.divineName, nikud: S.nikud, teamim: S.teamim, align: S.align, fontSize: S.fontSize,
      lineHeight: S.lineHeight, fontFamily: S.fontFamily, fontUrl: '', margin: 6, speed: S.speed, colors: colors(),
    };
  }
  function applyDisplay() {
    if (global.SiduriReader) global.SiduriReader.setDisplay(display());
    else { var c = colors(), k; for (k in c) if (k !== 'dark') global.SiduriCss.set('--' + k, c[k]); }
  }

  /* ────────────── helpers ────────────── */
  function esc(s) { return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); }
  function $(id) { return doc.getElementById(id); }
  var GEM = [[400, 'ת'], [300, 'ש'], [200, 'ר'], [100, 'ק'], [90, 'צ'], [80, 'פ'], [70, 'ע'], [60, 'ס'], [50, 'נ'], [40, 'מ'],
    [30, 'ל'], [20, 'כ'], [10, 'י'], [9, 'ט'], [8, 'ח'], [7, 'ז'], [6, 'ו'], [5, 'ה'], [4, 'ד'], [3, 'ג'], [2, 'ב'], [1, 'א']];
  function gematriya(n) {
    var out = '', i;
    for (i = 0; i < GEM.length; i++) while (n >= GEM[i][0]) {
      if (n === 15) { out += 'טו'; n = 0; break; }
      if (n === 16) { out += 'טז'; n = 0; break; }
      out += GEM[i][1]; n -= GEM[i][0];
    }
    return out.length > 1 ? out.slice(0, -1) + '״' + out.slice(-1) : out + '׳';
  }

  /* ────────────── state ────────────── */
  var app, bar, day = null, screen = 'home', back = [], reader = { title: '', nav: [], open: false, auto: false };

  function show(name, html, fromReader) {
    screen = name;
    app.innerHTML = html;
    app.className = 'screen';
    app.scrollTop = 0;
    if (!fromReader) doc.body.className = 'ui';
    hideBar();
  }
  function go(name, fromReader) {
    back.push(screen);
    if (name === 'settings') renderSettings(fromReader);
    else if (name === 'zmanim') renderZmanim(fromReader);
    else if (name === 'nav') renderNav();
    else if (name === 'about') renderAbout(fromReader);
  }

  /* ────────────── home ────────────── */
  function item(id, title, sub, now) {
    return '<div class="item" data-open="' + esc(id) + '">' + esc(title) + (now ? '<span class="now">עכשיו</span>' : '') +
      (sub ? '<span class="sub">' + esc(sub) + '</span>' : '') + '</div>';
  }
  function renderHome() {
    day = natJson('day') || {};
    reader.open = false;
    nat('keepScreenOn', false); nat('fullscreen', false);
    var h = '<div class="hdr"><div class="t">אמרי פי</div><div class="s">' + esc(day.hebrewDate || '') +
      (day.dayInfo ? ' · ' + esc(day.dayInfo) : '') + (day.place ? ' · ' + esc(day.place) : '') + '</div></div>' +
      '<div class="tools"><span class="btn" data-go="zmanim">זמני היום</span><span class="btn" data-go="settings">הגדרות</span>' +
      '<span class="btn" data-go="about">אודות</span></div>';
    if (day.error) h += '<div class="msg">שגיאה בחישוב היום: ' + esc(day.error) + '</div>';
    if (day.restDay) {
      h += '<div class="msg"><div class="big">' + (day.shabbat ? 'שבת שלום' : 'חג שמח') + '</div>בשבת ויום טוב האפליקציה אינה מציגה תפילות.</div>';
      show('home', h);
      return;
    }
    h += '<div class="grp">תפילות היום</div>';
    (day.services || []).forEach(function (s, i) { h += item('svc:' + s, SERVICES[s] || s, '', i === 0 && s === day.current); });
    h += '<div class="grp">תהילים</div>' + item('teh:daily', 'תהילים יומי', 'יום ' + gematriya(day.hebDay || 1) + ' לחודש');
    var seasonal = day.seasonal || [];
    if (seasonal.length) {
      h += '<div class="grp">לימים אלה</div>';
      EXTRAS.forEach(function (e) { if (seasonal.indexOf(e[0]) >= 0) h += item('extra:' + e[0], e[1]); });
    }
    var group = '';
    EXTRAS.forEach(function (e) {
      if (seasonal.indexOf(e[0]) >= 0) return;
      if (e[2] !== group) { group = e[2]; h += '<div class="grp">' + esc(group) + '</div>'; }
      h += item('extra:' + e[0], e[1]);
    });
    show('home', h);
  }

  /* ────────────── opening a prayer ────────────── */
  function tehillimText() {
    var T = global.TEHILLIM || [], d = day.hebDay || 1, parts = [MONTH[d - 1]];
    if (d === 29 && day.monthDays === 29) parts.push(MONTH[29]);  // a short month finishes the book
    var lines = [];
    parts.forEach(function (p) {
      for (var ch = p[0]; ch <= p[1]; ch++) {
        var verses = T[ch - 1] || [], from = p[2] || 1, to = p[3] || verses.length;
        lines.push('# פרק ' + gematriya(ch) + (p[2] ? ' (' + gematriya(from) + '–' + gematriya(to) + ')' : ''));
        for (var v = from; v <= to; v++) if (verses[v - 1]) lines.push(verses[v - 1]);
        lines.push('');
      }
    });
    return lines.join('\n');
  }
  function openPrayer(id) {
    day = natJson('day') || day || {};
    if (day.restDay) { renderHome(); return; }
    var kind = id.split(':')[0], key = id.slice(kind.length + 1), dates = day.dates || {};
    var p = {
      nusach: S.nusach, withMinyan: S.withMinyan, purimDate: S.purimDate, gender: S.gender,
      isInIsrael: day.israel !== false, date: (kind === 'svc' && dates[key]) || day.dayDate, autoscroll: false, display: display(),
    };
    if (kind === 'svc') p.service = key;
    else if (kind === 'extra') p.extra = key;
    else if (kind === 'teh') p.custom = { title: 'תהילים יומי · יום ' + gematriya(day.hebDay || 1), text: tehillimText() };
    reader.open = true; reader.nav = []; reader.title = '';
    back = [];
    screen = 'reader';
    app.className = 'screen off';
    app.innerHTML = '';
    doc.body.className = '';
    hideBar();
    nat('keepScreenOn', !!S.keepOn); nat('fullscreen', !!S.fullscreen);
    global.SiduriReader.open(p);
  }
  function toReader() {
    screen = 'reader';
    app.className = 'screen off';
    app.innerHTML = '';
    doc.body.className = '';
  }

  /* ────────────── reader bar ────────────── */
  function showBar() {
    bar.innerHTML = '<div class="ttl">' + esc(reader.title) + '</div>' +
      '<span class="btn" data-act="home">לתפריט</span>' +
      (reader.nav.length ? '<span class="btn" data-act="nav">קטעים</span>' : '') +
      '<span class="btn" data-act="smaller">א־</span><span class="btn" data-act="bigger">א+</span>' +
      '<span class="btn' + (reader.auto ? ' on' : '') + '" data-act="auto">' + (reader.auto ? 'עצור גלילה' : 'גלילה') + '</span>' +
      '<span class="btn" data-act="theme">' + (S.theme === 'dark' ? 'בהיר' : 'כהה') + '</span>' +
      '<span class="btn" data-act="settings">הגדרות</span>';
    bar.className = 'bar';
  }
  function hideBar() { bar.className = 'bar hidden'; }
  function barAction(a) {
    var R = global.SiduriReader;
    if (a === 'home') { renderHome(); return; }
    if (a === 'nav') { go('nav'); return; }
    if (a === 'settings') { go('settings', true); return; }
    if (a === 'smaller' || a === 'bigger') {
      S.fontSize = Math.max(12, Math.min(48, S.fontSize + (a === 'bigger' ? 2 : -2)));
      save(); R.setDisplay({ fontSize: S.fontSize });
      return;
    }
    if (a === 'auto') { hideBar(); R.toggleAutoscroll(); return; }
    if (a === 'theme') { S.theme = S.theme === 'dark' ? 'light' : 'dark'; save(); applyDisplay(); showBar(); }
  }

  /* ────────────── sections ────────────── */
  function renderNav() {
    var h = '<div class="hdr"><div class="t">' + esc(reader.title) + '</div><div class="s">מעבר לקטע</div></div>';
    reader.nav.forEach(function (n) { h += '<div class="item" data-jump="' + esc(n.anchor) + '">' + esc(n.label) + '</div>'; });
    show('nav', h, true);
  }

  /* ────────────── settings ────────────── */
  function choice(key, label, opts) {
    var h = '<div class="row"><div class="l">' + esc(label) + '</div>';
    opts.forEach(function (o) {
      h += '<span class="btn' + (S[key] === o[0] ? ' on' : '') + '" data-set="' + key + '" data-val="' + esc(JSON.stringify(o[0])) + '">' + esc(o[1]) + '</span>';
    });
    return h + '</div>';
  }
  function select(key, label, opts) {
    var h = '<div class="row"><div class="l">' + esc(label) + '</div><select data-sel="' + key + '">';
    opts.forEach(function (o) { h += '<option value="' + esc(o[0]) + '"' + (S[key] === o[0] ? ' selected' : '') + '>' + esc(o[1]) + '</option>'; });
    return h + '</select></div>';
  }
  var settingsFromReader = false;
  function renderSettings(fromReader) {
    settingsFromReader = !!fromReader;
    var cities = (natJson('cities') || []).map(function (c) { return [c.id, c.name + (c.israel ? '' : ' (חו״ל)')]; });
    var h = '<div class="hdr"><div class="t">הגדרות</div></div>' +
      choice('nusach', 'נוסח', [['ashkenaz', 'אשכנז'], ['sfard', 'ספרד'], ['edot_mizrach', 'עדות המזרח']]) +
      select('city', 'עיר (לזמנים ולחו״ל/ארץ ישראל)', cities) +
      choice('withMinyan', 'תפילה', [[true, 'עם מניין'], [false, 'ביחידות']]) +
      choice('gender', 'נוסח המתפלל', [['male', 'איש'], ['female', 'אישה']]) +
      choice('purimDate', 'פורים', [['fourteenth', 'י״ד'], ['fifteenth', 'ט״ו (מוקפות)'], ['both', 'שניהם']]) +
      choice('theme', 'רקע', [['light', 'בהיר'], ['dark', 'כהה']]) +
      select('fontFamily', 'גופן', FONTS) +
      '<div class="row"><div class="l">גודל אות</div><span class="btn" data-step="fontSize" data-d="-2">א־</span> ' +
      '<b>' + S.fontSize + '</b> <span class="btn" data-step="fontSize" data-d="2">א+</span></div>' +
      choice('lineHeight', 'מרווח שורות', [[1.3, 'צפוף'], [1.5, 'רגיל'], [1.8, 'מרווח']]) +
      choice('align', 'יישור', [['right', 'לימין'], ['justify', 'לשני הצדדים']]) +
      choice('divineName', 'הצגת שם ה׳', [['yy', 'יְיָ'], ['yedovid', 'יְדֹוָד'], ['hashem', 'ה׳'], ['source', 'ככתוב']]) +
      choice('nikud', 'ניקוד', [[true, 'עם ניקוד'], [false, 'בלי']]) +
      choice('teamim', 'טעמי המקרא', [[true, 'עם טעמים'], [false, 'בלי']]) +
      '<div class="row"><div class="l">מהירות גלילה</div><span class="btn" data-step="speed" data-d="-1">איטי</span> ' +
      '<b>' + S.speed + '</b> <span class="btn" data-step="speed" data-d="1">מהיר</span></div>' +
      choice('keepOn', 'מסך דולק בזמן תפילה', [[true, 'כן'], [false, 'לא']]) +
      choice('fullscreen', 'מסך מלא בזמן תפילה', [[true, 'כן'], [false, 'לא']]);
    show('settings', h, fromReader);
  }
  function changed(key) {
    save();
    if (['divineName', 'nikud', 'teamim', 'align', 'fontSize', 'lineHeight', 'fontFamily', 'speed', 'theme'].indexOf(key) >= 0) applyDisplay();
    if (key === 'keepOn' && reader.open) nat('keepScreenOn', !!S.keepOn);
    if (key === 'fullscreen' && reader.open) nat('fullscreen', !!S.fullscreen);
    var y = app.scrollTop;
    renderSettings(settingsFromReader);
    app.scrollTop = y;
  }

  /* ────────────── zmanim / about ────────────── */
  function renderZmanim(fromReader) {
    var z = natJson('zmanim') || {};
    var h = '<div class="hdr"><div class="t">זמני היום</div><div class="s">' + esc(z.place || '') + ' · ' + esc(z.hebrewDate || '') + '</div></div>';
    if (z.error) h += '<div class="msg">' + esc(z.error) + '</div>';
    h += '<table class="z">';
    (z.list || []).forEach(function (r) { h += '<tr><td>' + esc(r.label) + '</td><td class="v">' + esc(r.time) + '</td></tr>'; });
    h += '</table><div class="about">הזמנים לפי KosherJava. יש לבדוק מול לוח מוסמך.</div>';
    show('zmanim', h, fromReader);
  }
  function renderAbout(fromReader) {
    show('about', '<div class="hdr"><div class="t">אמרי פי</div><div class="s">גרסה לאנדרואיד 4.4 · ' + esc(nat('version') || '') + '</div></div>' +
      '<div class="about">סידור תפילה לימות החול.<br><br>' +
      'נוסחי התפילה ומנוע הסידור: פרויקט אוצריא.<br>' +
      'תהילים: ספריא (נחלת הכלל).<br>זמני היום: KosherJava.<br>' +
      'גופנים: Culmus (GPL) ו־Google Fonts (OFL).<br><br>' +
      'בשבת ויום טוב האפליקציה אינה מציגה תפילות.<br><br>' +
      'לחיצה במרכז המסך בזמן תפילה פותחת תפריט. לחיצה בחלק העליון או התחתון, או מקשי עוצמת השמע, מעבירים עמוד.</div>', fromReader);
  }

  /* ────────────── events ────────────── */
  function onAppClick(e) {
    e.stopPropagation();  // keep reader.js's page-turn taps out of the screens
    var t = e.target;
    while (t && t !== app && t !== bar && !(t.getAttribute && (t.getAttribute('data-open') || t.getAttribute('data-go') ||
      t.getAttribute('data-set') || t.getAttribute('data-step') || t.getAttribute('data-jump') || t.getAttribute('data-act')))) t = t.parentNode;
    if (!t || t === app || t === bar) return;
    var a = function (n) { return t.getAttribute(n); };
    if (a('data-open')) openPrayer(a('data-open'));
    else if (a('data-go')) go(a('data-go'), reader.open);
    else if (a('data-jump')) { back = []; toReader(); global.SiduriReader.jump(a('data-jump')); }
    else if (a('data-act')) barAction(a('data-act'));
    else if (a('data-set')) { var k = a('data-set'); S[k] = JSON.parse(a('data-val')); changed(k); }
    else if (a('data-step')) {
      var key = a('data-step'), lim = key === 'speed' ? [1, 10] : [12, 48];
      S[key] = Math.max(lim[0], Math.min(lim[1], S[key] + (+a('data-d'))));
      changed(key);
    }
  }
  function onAppChange(e) {
    var k = e.target.getAttribute('data-sel');
    if (!k) return;
    S[k] = e.target.value;
    changed(k);
  }

  function goBack() {
    if (screen === 'reader') {
      if (bar.className.indexOf('hidden') < 0) { hideBar(); return; }
      if (reader.auto) { global.SiduriReader.autoscroll(false); return; }
      renderHome();
      return;
    }
    if (screen === 'home') { nat('exit'); return; }
    var prev = back.pop();
    if (reader.open && (!prev || prev === 'reader' || prev === 'nav')) toReader();
    else renderHome();
  }

  global.LiteApp = {
    back: goBack,
    key: function (k) {
      var R = global.SiduriReader;
      if (k === 'menu') { if (screen === 'reader') { if (bar.className.indexOf('hidden') >= 0) showBar(); else hideBar(); } return; }
      var dir = k === 'down' ? 1 : -1;
      if (screen === 'reader') R.page(dir);
      else app.scrollTop += dir * Math.max(40, app.clientHeight * 0.8);
    },
    onResume: function () { if (screen === 'home') renderHome(); },
    _state: function () { return { screen: screen, reader: reader, settings: S, day: day }; },
  };

  // reader.js talks to its host through window.SiduriHost.
  global.SiduriHost = {
    onReady: function () {},
    onLoaded: function (title, navJson) {
      reader.title = title;
      try { reader.nav = JSON.parse(navJson) || []; } catch (e) { reader.nav = []; }
    },
    onError: function () {},
    onTapCenter: function () { if (screen !== 'reader') return; if (bar.className.indexOf('hidden') >= 0) showBar(); else hideBar(); },
    onAutoscroll: function (on) { reader.auto = !!on; },
    onSection: function () {},
    onActivity: function () {},
    onNav: function () {},
  };

  doc.addEventListener('DOMContentLoaded', function () {
    app = $('app'); bar = $('bar');
    app.addEventListener('click', onAppClick);
    bar.addEventListener('click', onAppClick);
    app.addEventListener('change', onAppChange);
    applyDisplay();
    global.SiduriCss.now();
    renderHome();
  });
})(window);
