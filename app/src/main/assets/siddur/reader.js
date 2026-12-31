/* reader.js — the prayer reader shown inside the app's WebView.
 *
 * Builds one prayer with the siduron engine (calendar → services/assembler →
 * render), applies the display settings, and talks to the native app through
 * window.SiduriHost (an Android JavascriptInterface; absent in a desktop browser).
 *
 * Native → JS:  SiduriReader.open(params), .setDisplay(display), .page(dir),
 *               .scrollBy(px), .jump(anchor), .autoscroll(on), .setSpeed(level)
 * JS → native:  SiduriHost.onLoaded(title, navJson), .onError(msg),
 *               .onTapCenter(), .onAutoscroll(on), .onSection(anchor, label), .onActivity(), .onFontSize(n)
 */
(function (global) {
  'use strict';

  var Host = global.SiduriHost || null;
  var doc = global.document;

  var SERVICES = {
    shacharit: { he: 'שחרית', template: function (n) { return 'shacharit_' + n; }, weekday: 'shacharit' },
    mincha: { he: 'מנחה', template: function () { return 'mincha'; }, weekday: 'mincha' },
    maariv: { he: 'מעריב', template: function (n) { return 'maariv_' + n; }, weekday: 'arvit' },
    omer: { he: 'ספירת העומר', template: function (n) { return 'sefirat_haomer_' + n; } },
    slichot: { he: 'סליחות' },
  };

  var state = {
    params: null,       // last open() params
    raw: '',            // engine HTML before display transforms
    display: {
      divineName: 'yy', nikud: true, teamim: true, align: 'right',
      fontSize: 22, lineHeight: 1.5, fontFamily: '', margin: 6,
      colors: null, speed: 3,
    },
    auto: false,
  };

  /* ────────────── helpers ────────────── */
  function parseDate(s) {
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s || '');
    if (!m) { var d = new Date(); return new Date(d.getFullYear(), d.getMonth(), d.getDate()); }
    return new Date(+m[1], +m[2] - 1, +m[3]);
  }
  function call(name) {
    if (!Host || typeof Host[name] !== 'function') return;
    try { Host[name].apply(Host, Array.prototype.slice.call(arguments, 1)); } catch (e) { /* ignore */ }
  }
  function esc(s) { return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;'); }
  function content() { return doc.getElementById('content'); }
  function setState(kind, title, msg) {
    var R = global.SiduronRender;
    content().innerHTML = R && R.stateHtml ? R.stateHtml(kind, title, { message: msg })
      : '<div class="state">' + esc(title) + '</div>';
  }

  // Which Shabbat / Yom-Tov service applies (mirrors siduron js/app.js).
  function shabbatKey(id, flags) {
    var f = (flags && flags.flags) || [];
    return (id === 'shacharit' || id === 'mincha' || id === 'maariv') && f.indexOf('shabbat') >= 0 ? id : null;
  }
  function yomtovKey(id, flags) {
    var f = (flags && flags.flags) || [];
    function has(x) { return f.indexOf(x) >= 0; }
    var chm = has('chol_hamoed_pesach') || has('chol_hamoed_sukkot');
    var yt = (has('pesach') || has('shavuot') || has('sukkot') || has('shemini_atzeret') || has('simchat_torah')) && !chm;
    return yt && (id === 'shacharit' || id === 'mincha' || id === 'maariv') ? id : null;
  }
  function maariveNight(flags) {
    var f = (flags && flags.flags) || [];
    function has(x) { return f.indexOf(x) >= 0; }
    if (has('yom_kippur')) return 'ליל יום כיפור';
    if (has('rosh_hashanah')) return 'ליל ראש השנה';
    if (has('shabbat')) return 'ליל שבת';
    if (has('pesach') && !has('chol_hamoed_pesach')) return 'ליל פסח';
    if (has('shavuot')) return 'ליל שבועות';
    if (has('sukkot') && !has('chol_hamoed_sukkot')) return 'ליל סוכות';
    if (has('shemini_atzeret')) return 'ליל שמיני עצרת';
    if (has('simchat_torah')) return 'ליל שמחת תורה';
    if (has('motzaei_shabbat')) return 'מוצאי שבת';
    return '';
  }

  /* ────────────── building a prayer ────────────── */
  // Resolves to { html, nav, title }.
  // מוצאי שבת before a week with a יום טוב: no ויהי נעם / ואתה קדוש
  function yomTovInWeek(date, il) {
    try {
      var H = global.hebcal, start = new H.HDate(date), end = new H.HDate(new Date(date.getTime() + 6 * 864e5));
      var evs = H.HebrewCalendar.calendar({ start: start, end: end, il: il });
      for (var i = 0; i < evs.length; i++) if (evs[i].getFlags() & H.flags.CHAG) return true;
    } catch (e) { /* keep the default */ }
    return false;
  }

  // Gender wording. The weekday texts give the women's form in parentheses
  // ("גּוֹי (לנקבה: גּוֹיָה)", "מוֹדֶה (נשים אומרות: מוֹדָה)") and, in עדות המזרח, as
  // separate lines after "גברים מברכים:" / "נשים אומרות…:". Keep only the reader's form.
  var NIQ = /[\u0591-\u05C7]/g;
  // words are plain text tokens; a closing tag right after the word (the first-word span) is kept
  var GENDER_ALT = /((?:[^\s<>()]+\s+){0,2})([^\s<>()]+)((?:<\/[a-z]+>)?)\s*\((?:לנקבה|נשים אומרות|האשה אומרת|אשה אומרת)\s*[:\-–]\s*([^()<]+?)\)/g;
  function applyGender(html, gender) {
    var female = gender === 'female';
    html = html.replace(GENDER_ALT, function (all, before, word, close, alt) {
      if (!female) return before + word + close;
      // "שלא עשני אשה (לנקבה: שעשני כרצונו)" replaces the whole phrase
      if (alt.replace(NIQ, '').indexOf('שעשני') === 0 && before.replace(NIQ, '').trim() === 'שלא עשני') return alt + close;
      if (alt.replace(NIQ, '').indexOf('שעשני') === 0) {
        var b = before.split(/\s+/).filter(Boolean);
        if (b.length && b[b.length - 1].replace(NIQ, '') === 'עשני') {
          b.splice(-1, 1);
          if (b.length && b[b.length - 1].replace(NIQ, '') === 'שלא') b.splice(-1, 1);
          return (b.length ? b.join(' ') + ' ' : '') + alt + close;
        }
      }
      return before + alt + close;
    });
    if (!doc || !doc.createElement) return html;
    var t = doc.createElement('template');
    t.innerHTML = html;
    var root = t.content || t;
    var ins = root.querySelectorAll ? root.querySelectorAll('.s-instruction') : [];
    for (var i = 0; i < ins.length; i++) {
      var txt = ins[i].textContent.replace(NIQ, '').trim();
      var forMen = /^גברים (מברכים|אומרים)/.test(txt), forWomen = /^(נשים|האשה|אשה) (אומרות|אומרת|מברכות|מברכת)/.test(txt);
      if (!forMen && !forWomen) continue;
      if (forMen === female) {
        var next = ins[i].nextElementSibling;
        if (next && !next.classList.contains('s-instruction') && !/^H\d$/.test(next.tagName)) next.parentNode.removeChild(next);
        ins[i].parentNode.removeChild(ins[i]);
      } else if (forMen) {
        ins[i].parentNode.removeChild(ins[i]);  // "גברים מברכים:" says nothing to the man reading it
      }  // the women's line ("בלי שם ומלכות") is kept: it is a halachic instruction
    }
    return t.innerHTML;
  }

  // רשימת שמות לתפילה: the names go into רפאנו (before "כי אל") and into the תפילה לחולה
  var M = '[\u0591-\u05C7]*';
  function marked(word) { return word.split('').map(function (ch) { return ch === ' ' ? '\\s+' : ch + M; }).join(''); }
  function sickWord(names) {
    var fem = names.every(function (n) { return / בת /.test(' ' + n + ' '); });
    if (names.length > 1) return fem ? 'לַחוֹלוֹת' : 'לַחוֹלִים';
    return fem ? 'לַחוֹלָה' : 'לַחוֹלֶה';
  }
  function insertNames(html, p) {
    var names = (p.names || []).map(function (n) { return String(n).trim(); }).filter(Boolean);
    if (!names.length || !doc) return html;
    var list = esc(names.join(', '));
    if (p.extra === 'tefila_lecholeh') {
      return html
        .replace(new RegExp(marked('לחולה') + '\\s*\\(לנקבה:[^)]*\\)'), sickWord(names))
        .replace(/:=:=/, '<span class="s-names">' + list + '</span>');
    }
    if (!p.service || p.service === 'slichot' || p.service === 'omer') return html;
    var t = doc.createElement('div');
    t.innerHTML = html;
    var segs = t.querySelectorAll('.s-seg, .s-line');
    var chatima = new RegExp(marked('רופא חולי עמו ישראל'));
    var kiEl = new RegExp('(' + marked('כי אל') + ')(?![\\s\\S]*' + marked('כי אל') + ')');
    for (var i = 0; i < segs.length; i++) {
      var el = segs[i];
      if (!chatima.test(el.textContent)) continue;
      if (el.classList.contains('s-seg') && el.querySelector('.s-line')) continue;  // use the line itself
      var yr = 'יְהִי רָצוֹן מִלְּפָנֶיךָ יהוה אֱלֹהַי וֵאלֹהֵי אֲבוֹתַי, ' +
        'שֶׁתִּשְׁלַח מְהֵרָה רְפוּאָה שְׁלֵמָה מִן הַשָּׁמַיִם, רְפוּאַת הַנֶּפֶשׁ וּרְפוּאַת הַגּוּף, ' + sickWord(names) + ' ' + list +
        ' בְּתוֹךְ שְׁאָר חוֹלֵי יִשְׂרָאֵל.';
      if (kiEl.test(el.innerHTML)) {
        el.innerHTML = el.innerHTML.replace(kiEl, '<span class="s-names">' + yr + '</span> $1');
        return t.innerHTML;
      }
      if (new RegExp('^\\s*' + marked('כי אל')).test(el.textContent)) {   // "כי אל" opens its own line
        var add = doc.createElement('div');
        add.className = el.className;
        add.innerHTML = '<span class="s-names">' + yr + '</span>';
        el.parentNode.insertBefore(add, el);
        return t.innerHTML;
      }
    }
    return html;
  }

  // The first 30 days after a seasonal change, the changed words stand out (winter: light blue, summer:
  // soft orange). p.season = { mashiv: 'winter'|'summer', bracha: 'winter'|'summer' }, each only in its first 30 days.
  // The engine puts each seasonal insert in its own .s-special block; those blocks are colored.
  var SEASON = {
    mashiv: { winter: ['משיב הרוח'], summer: ['מוריד הטל'] },
    bracha: { winter: ['טל ומטר', 'ברך עלינו'], summer: ['ברכה', 'ברכנו'] },
  };
  function markSeason(html, p) {
    var s = p.season || {};
    if (!p.service || !doc || (!s.mashiv && !s.bracha)) return html;
    var t = doc.createElement('div');
    t.innerHTML = html;
    var blocks = t.querySelectorAll('.s-special');
    for (var i = 0; i < blocks.length; i++) {
      var text = norm(blocks[i].textContent).replace(/^ו/, '');
      ['mashiv', 'bracha'].forEach(function (k) {
        (s[k] && SEASON[k][s[k]] || []).forEach(function (w) {
          if (text === w || text.indexOf(w + ' ') === 0 || text.indexOf(w + ',') === 0) blocks[i].classList.add('s-season-' + s[k]);
        });
      });
    }
    return t.innerHTML;
  }

  // Whole Bible passages outside פסוקי דזמרא (תיקון חצות, קריאת שמע, העקדה, שיר של יום ...) with טעמי
  // המקרא, from teamim-passages.js. A line changes only when nearly all of it is verses we have, letter
  // for letter (apart from ו and י, which are written or left out differently), so a verse quoted inside
  // a prayer stays as it is and no text is ever changed, only its marks.
  var passages = null;
  var LETTERS = /[א-ת]/;
  function bare(t) { return t.replace(/[^א-ת]/g, '').replace(/[וי]/g, ''); }
  function loadPassages() {
    if (passages) return passages;
    var src = global.SIDURI_TEAMIM_PASSAGES || {}, prev = null;
    passages = {};
    Object.keys(src).forEach(function (k) {
      var at = k.lastIndexOf('|'), v = { text: src[k], key: bare(src[k]), chapter: k.slice(0, at), verse: +k.slice(at + 1), next: null };
      if (prev && prev.chapter === v.chapter && prev.verse + 1 === v.verse) prev.next = v;
      prev = v;
      var start = v.key.slice(0, 6);
      (passages[start] = passages[start] || []).push(v);
    });
    return passages;
  }
  function teamimLine(text) {
    var words = [], all = '', m, re = /[^\s\-\u05BE]+/g;
    while ((m = re.exec(text))) {
      if (!LETTERS.test(m[0])) continue;
      words.push({ from: m.index, to: re.lastIndex, at: all.length });
      all += bare(m[0]);
    }
    var ends = {}, i;
    for (i = 0; i < words.length; i++) ends[i + 1 < words.length ? words[i + 1].at : all.length] = i;
    function fits(v, at) { return all.substr(at, v.key.length) === v.key && ends[at + v.key.length] !== undefined; }
    function run(v, at) { for (var n = 0; v && fits(v, at); v = v.next) { n++; at += v.key.length; } return n; }
    var out = '', done = 0, covered = 0, count = 0, first = null, lastV = null;
    for (i = 0; i < words.length;) {
      var at = words[i].at, best = null, len = 0;
      (loadPassages()[all.substr(at, 6)] || []).forEach(function (v) { var n = run(v, at); if (n > len) { best = v; len = n; } });
      if (!best) { i++; continue; }
      var last = ends[at + best.key.length];
      out += text.slice(done, words[i].from) + best.text;
      done = words[last].to;
      covered += best.key.length;
      count++; first = first || best; lastV = best;
      i = last + 1;
    }
    return covered && covered >= all.length * 0.85 ? { text: out + text.slice(done), count: count, first: first, last: lastV } : null;
  }
  function addTeamim(root) {
    var els = root.querySelectorAll('.s-section, .s-line'), found = [], psukei = false, i;
    for (i = 0; i < els.length; i++) {
      var el = els[i], text = el.textContent;
      if (el.classList.contains('s-section')) {
        // פסוקי דזמרא have their own mapping (siduron's teamim-map.js)
        var h = norm(text);
        if (h.indexOf('פסוקי דזמר') === 0) psukei = true;
        else if (h.indexOf('קריאת שמע') === 0) psukei = false;
        continue;
      }
      if (psukei || /[\u0591-\u05AF]/.test(text) || el.querySelector(':not(.s-firstword)') || el.closest('.s-instruction')) continue;
      var r = teamimLine(text);
      if (r) { r.el = el; r.at = i; found.push(r); }
    }
    function follows(a, b) { return !!(a && b) && a.at + 1 === b.at && a.last.next === b.first; }
    found.forEach(function (r, k) {
      // one verse of תהילים on its own is a sentence of the prayer ("ה' שפתי תפתח"), not a passage
      if (r.count < 2 && r.first.chapter.indexOf('תהילים') === 0 && !follows(found[k - 1], r) && !follows(r, found[k + 1])) return;
      var w = r.el.querySelector('.s-firstword') && /^\s*\S+/.exec(r.text);
      r.el.innerHTML = w ? '<span class="s-firstword">' + esc(w[0]) + '</span>' + esc(r.text.slice(w[0].length)) : esc(r.text);
    });
  }

  // The engine keeps several paragraphs in one block, one line each, so they were shown with no space
  // between them (ברוך שאמר and הודו, the psalms of תיקון חצות ...). A line next to a long one is a paragraph
  // of its own, and so is a short one that opens something new (OPENS). Other short lines (אבינו מלכנו, הרחמן,
  // piyutim) and קדיש stay together.
  var PARAGRAPH = 120;  // letters
  var OPENS = new RegExp('^(?:' + ['ו?יהי רצון מלפניך', 'לשם יחוד', 'וידבר יהוה אל משה', 'יברכך יהוה וישמרך', 'אלו דברים שאין להם',
    'ראשית חכמה', 'צור ישראל', 'לדור ודור נגיד', 'סלח לנו אבינו', 'רחום וחנון חטאתי', 'אדני שפתי תפתח', 'אין כאלהינו', 'אתה תקום תרחם',
    'קול דודי', 'שוש תשיש', 'שמח תשמח'].join('|') + ')');
  function splitParagraphs(root) {
    var segs = root.querySelectorAll('.s-seg');
    function letters(el) { return el.textContent.replace(/[^א-ת]/g, '').length; }
    function opens(el) { var m = OPENS.exec(norm(el.textContent.replace(/\u05BE/g, ' '))); return m ? m[0] : ''; }
    for (var i = 0; i < segs.length; i++) {
      var ls = segs[i].children;
      if (ls.length < 2 || /^יתגדל ויתקדש|יהא שלמא רבא/.test(norm(segs[i].textContent))) continue;
      for (var j = 1, before = letters(ls[0]); j < ls.length; j++) {
        var n = letters(ls[j]);
        var o = before < PARAGRAPH && n < PARAGRAPH && opens(ls[j]);  // the same opening again: a list, kept together
        if (before >= PARAGRAPH || n >= PARAGRAPH || (o && o !== opens(ls[j - 1]))) ls[j].classList.add('s-para');
        before = n;
      }
    }
  }
  function polish(html, p) {
    if (p.custom || !doc) return html;  // tehillim, bundled texts and personal prayers come ready
    var t = doc.createElement('div');
    t.innerHTML = html;
    if (p.teamimPsukei !== false) addTeamim(t);
    splitParagraphs(t);
    return t.innerHTML;
  }

  var teamimLoaded = false;
  function build(p) {
    var S = global.SiduronServices, E = global.SiduronExtras, C = global.SiduronCalendar;
    var nusach = p.nusach || 'edot_mizrach';
    var ctx = {
      nusach: nusach, gender: p.gender || 'male', isInIsrael: p.isInIsrael !== false,
      withMinyan: p.withMinyan !== false, purimDate: p.purimDate || 'fourteenth',
    };
    var flags = C.flagsFor(parseDate(p.date), ctx);
    if (flags.flags.indexOf('motzaei_shabbat') >= 0 && yomTovInWeek(parseDate(p.date), ctx.isInIsrael)) flags.flags.push('yomtov_in_week');

    // פסוקי דזמרא עם טעמי המקרא (siduron maps נוסח אשכנז only); verses are bundled, no library reads
    var TZ = global.SiduronTeamim;
    if (TZ) {
      if (!teamimLoaded && global.SIDURI_TEAMIM_VERSES && TZ._cache) {
        var vc = TZ._cache(), vs = global.SIDURI_TEAMIM_VERSES;
        for (var vk in vs) if (Object.prototype.hasOwnProperty.call(vs, vk)) vc[vk] = vs[vk];
        teamimLoaded = true;
      }
      TZ.setEnabled(p.teamimPsukei !== false && teamimLoaded);
    }
    if (p.custom) return Promise.resolve(buildCustom(p.custom));

    if (p.extra) {
      var item = (E.list() || []).filter(function (x) { return x.id === p.extra; })[0];
      var ek = E.dataKey(p.extra, nusach);
      return loadKeys(ek ? [ek] : []).then(function () {
        var r = E.renderExtra(p.extra, nusach, flags);
        return { html: r.html, nav: r.nav || [], title: item ? item.title : '' };
      });
    }

    var id = p.service || 'shacharit', svc = SERVICES[id] || SERVICES.shacharit;
    var yt = yomtovKey(id, flags), sh = shabbatKey(id, flags);
    var keys = S.requiredData(nusach, id, flags, { weekday: svc.weekday || null, yomtov: yt, shabbat: sh });
    if (S.retainData) S.retainData(keys);
    return loadKeys(keys).then(function () {
      var result;
      if (id === 'slichot') {
        if (!S.hasSlichot(nusach, flags)) {
          return { html: global.SiduronRender.stateHtml('empty', 'אין סליחות היום בנוסח זה'), nav: [], title: svc.he };
        }
        result = S.renderSlichot(nusach, flags);
      } else if (yt && S.hasYomtov(nusach, yt)) {
        result = S.renderYomtov(nusach, yt, flags);
      } else if (sh && S.hasShabbat(nusach, sh)) {
        result = S.renderShabbat(nusach, sh, flags);
      } else if (svc.weekday && S.has(nusach, svc.weekday)) {
        result = S.render(nusach, svc.weekday, flags);
      } else {
        var segs = global.SiduronAssembler.assemble(svc.template(nusach), ctx, flags);
        result = global.SiduronRender.render(segs);
      }
      var night = id === 'maariv' ? maariveNight(flags) : '';
      return { html: result.html, nav: result.nav || [], title: night ? svc.he + ' · ' + night : svc.he };
    });
  }
  // A personal prayer typed by the user: "# כותרת" = heading, "> טקסט" = instruction,
  // blank line = new paragraph.
  function buildCustom(c) {
    var lines = String(c.text || '').split(/\r?\n/), out = [], nav = [], para = [], n = 0;
    function flush() {
      if (para.length) out.push('<div class="s-seg">' + para.map(function (l) { return '<div class="s-line">' + esc(l) + '</div>'; }).join('') + '</div>');
      para = [];
    }
    lines.forEach(function (raw) {
      var t = raw.trim();
      if (!t) { flush(); return; }
      if (/^#/.test(t)) {
        flush();
        var label = t.replace(/^#+\s*/, ''), a = 'c-anchor-' + (n++);
        nav.push({ label: label, anchor: a });
        out.push('<h3 class="s-section" id="' + a + '">' + esc(label) + '</h3>');
      } else if (/^>/.test(t)) {
        flush();
        out.push('<div class="s-instruction"><div class="s-line">' + esc(t.replace(/^>\s*/, '')) + '</div></div>');
      } else para.push(t);
    });
    flush();
    return { html: out.join('') || '<div class="state">התפילה ריקה</div>', nav: nav, title: c.title || 'תפילה אישית' };
  }

  function loadKeys(keys) {
    var S = global.SiduronServices;
    return Promise.all((keys || []).filter(Boolean).map(function (k) { return S.loadData(k); }));
  }

  /* ────────────── display transforms ────────────── */
  var TEAMIM_RE = /[֑-֯]/g;
  var NIKUD_RE = /[ְ-ׇֽֿׁׂׅׄ]/g;
  function transform(html) {
    var d = state.display;
    html = global.SiduriDivineName.apply(html, d.divineName);
    if (!d.teamim || !d.nikud) html = html.replace(TEAMIM_RE, '');
    if (!d.nikud) html = html.replace(NIKUD_RE, '');
    return html;
  }
  function paint(keepScroll) {
    var sc = doc.scrollingElement || doc.documentElement;
    var ratio = keepScroll && sc.scrollHeight > 0 ? sc.scrollTop / sc.scrollHeight : 0;
    content().innerHTML = '<div class="prayer">' + transform(state.raw) + '</div>';
    if (keepScroll) sc.scrollTop = ratio * sc.scrollHeight;
  }
  function applyCss() {
    var d = state.display, r = doc.documentElement.style, c = d.colors || {};
    r.setProperty('--fs', d.fontSize + 'px');
    r.setProperty('--lh', String(d.lineHeight));
    r.setProperty('--pad', d.margin + 'px');
    // A font file from the device (imported or a system font) is served by the app at fontUrl.
    var fam = d.fontFamily;
    if (d.fontUrl) {
      var st = doc.getElementById('user-font');
      if (!st) { st = doc.createElement('style'); st.id = 'user-font'; doc.head.appendChild(st); }
      var css = '@font-face { font-family: "SiduriUserFont"; src: url("' + d.fontUrl + '"); }';
      if (st.textContent !== css) st.textContent = css;
      fam = 'SiduriUserFont';
    }
    r.setProperty('--ff', fam ? '"' + fam + '", "Frank Ruhl Libre", serif' : 'serif');
    if (c.bg) r.setProperty('--bg', c.bg);
    if (c.text) r.setProperty('--text', c.text);
    if (c.instr) r.setProperty('--instr', c.instr);
    if (c.accent) r.setProperty('--accent', c.accent);
    if (c.subtle) r.setProperty('--subtle', c.subtle);
    doc.documentElement.setAttribute('data-align', d.align === 'justify' ? 'justify' : 'right');
    doc.documentElement.setAttribute('data-dark', c.dark ? '1' : '0');
    doc.documentElement.setAttribute('data-instr', d.hideInstr ? '0' : '1');
  }

  /* ────────────── scrolling ────────────── */
  function scroller() { return doc.scrollingElement || doc.documentElement; }
  function page(dir) {
    var sc = scroller(), h = global.innerHeight;
    // keep one line of overlap so the reader doesn't lose their place
    var step = Math.max(40, h - state.display.fontSize * state.display.lineHeight * 1.2);
    sc.scrollTop += dir * step;
  }
  function lineHeightPx() { return state.display.fontSize * state.display.lineHeight; }
  function scrollLines(n) { scroller().scrollTop += n * lineHeightPx(); }

  // Section headings, in document order (the engine gives each an id).
  function headings() {
    return Array.prototype.slice.call(doc.querySelectorAll('#content .s-section[id]'));
  }
  function headingTop(el) {
    var p = el.parentNode;
    while (p && p !== doc.body) { if (p.tagName === 'DETAILS' && !p.open) return null; p = p.parentNode; }
    return el.getBoundingClientRect().top + scroller().scrollTop;
  }
  function currentIndex() {
    var y = scroller().scrollTop + 8, hs = headings(), idx = -1;
    for (var i = 0; i < hs.length; i++) {
      var t = headingTop(hs[i]);
      if (t == null) continue;
      if (t <= y) idx = i; else break;
    }
    return idx;
  }
  function gotoHeading(dir) {
    var hs = headings(), cur = currentIndex(), y = scroller().scrollTop;
    var i = dir > 0 ? cur + 1 : cur;
    // "previous" from the middle of a section goes to its start first
    if (dir < 0 && cur >= 0) {
      var t = headingTop(hs[cur]);
      if (t != null && y - t < 12) i = cur - 1;
    }
    for (; i >= 0 && i < hs.length; i += dir > 0 ? 1 : -1) {
      if (headingTop(hs[i]) != null) { api.jump(hs[i].id); return; }
    }
    if (dir < 0) scroller().scrollTop = 0;
  }
  // Open at a section chosen by name (anchors can shift on days with additions).
  function norm(t) { return String(t || '').replace(/[\u0591-\u05C7]/g, '').replace(/\s+/g, ' ').trim(); }
  function jumpToLabel(label, nav) {
    var want = norm(label), hit = null, i;
    for (i = 0; i < nav.length && !hit; i++) if (norm(nav[i].label) === want) hit = nav[i];
    for (i = 0; i < nav.length && !hit; i++) if (norm(nav[i].label).indexOf(want) === 0) hit = nav[i];
    if (hit) api.jump(hit.anchor);
    return !!hit;
  }

  var lastSection = -2, sectionTimer = null;
  function reportSection() {
    sectionTimer = null;
    var i = currentIndex();
    if (i === lastSection) return;
    lastSection = i;
    var hs = headings();
    call('onSection', i >= 0 ? hs[i].id : '', i >= 0 ? hs[i].textContent : '');
    var raw = '';
    if (i >= 0) (state.nav || []).forEach(function (n) { if (n.anchor === hs[i].id) raw = n.label; });
    call('onSectionRaw', raw);
  }
  // the native side uses this to see the reader is awake (שמירת ערנות)
  var lastActivity = 0;
  function activity() {
    var t = Date.now();
    if (t - lastActivity < 1000) return;
    lastActivity = t;
    call('onActivity');
  }
  // where the reader is, for "המשך מהמקום שעצרת"
  var posTimer = null;
  function reportPosition() {
    posTimer = null;
    var sc = scroller(), max = sc.scrollHeight - sc.clientHeight;
    var atEnd = max > 0 && sc.scrollTop >= max - 4;
    call('onPosition', atEnd ? -1 : (sc.scrollHeight > 0 ? sc.scrollTop / sc.scrollHeight : 0));
  }
  function onScroll() {
    if (!posTimer) posTimer = setTimeout(reportPosition, 700);
    if (!sectionTimer) sectionTimer = setTimeout(reportSection, 150);
    if (!state.auto) activity();
  }

  var autoLast = 0, autoAcc = 0, holdUntil = 0;
  // tapPause: a tap pauses the auto-scroll and another tap resumes it; a long press opens the toolbar
  // held: the app holds the scrolling while a dialog covers the text or the app is in the background
  var held = false;
  var paused = false, pauseBadge = null, longTimer = 0, longStart = null;
  function setPaused(on) {
    paused = !!on; autoLast = 0;
    if (!doc || !doc.body) return;
    if (!pauseBadge) {
      pauseBadge = doc.createElement('div');
      pauseBadge.id = 'siduri-pause';
      pauseBadge.textContent = '❚❚';
      pauseBadge.style.cssText = 'position:fixed;left:50%;bottom:10px;transform:translateX(-50%);padding:2px 10px;' +
        'border-radius:10px;background:rgba(0,0,0,.55);color:#fff;font:bold 14px sans-serif;z-index:30;pointer-events:none;display:none';
      doc.body.appendChild(pauseBadge);
    }
    pauseBadge.style.display = paused ? 'block' : 'none';
  }
  function tapPauseOn() { return state.auto && state.display.tapPause === true; }
  function onLongStart(e) {
    clearTimeout(longTimer); longTimer = 0;
    if (!tapPauseOn() || e.touches.length !== 1) return;
    longStart = { x: e.touches[0].clientX, y: e.touches[0].clientY };
    longTimer = setTimeout(function () {
      longTimer = 0; noClickUntil = performance.now() + 800; call('onTapCenter');
    }, 550);
  }
  function onLongMove(e) {
    if (!longTimer || !longStart || !e.touches[0]) return;
    var dx = e.touches[0].clientX - longStart.x, dy = e.touches[0].clientY - longStart.y;
    if (dx * dx + dy * dy > 144) { clearTimeout(longTimer); longTimer = 0; }
  }
  function onLongEnd() { clearTimeout(longTimer); longTimer = 0; }
  function pxPerSec() {
    // level 1..10 → roughly 0.25..4 lines per second
    var line = state.display.fontSize * state.display.lineHeight;
    return line * 0.25 * Math.pow(1.36, (state.display.speed || 3) - 1);
  }
  function autoTick(ts) {
    if (!state.auto) return;
    // a long gap between frames means the page was not on screen (the app was left, the screen went off):
    // that time is not scrolled, and the scrolling goes on from the same place
    if (autoLast && ts - autoLast < 500 && ts > holdUntil && !paused && !held) {
      autoAcc += (ts - autoLast) / 1000 * pxPerSec();
      var whole = Math.floor(autoAcc);
      if (whole >= 1) {
        var sc = scroller(), before = sc.scrollTop;
        sc.scrollTop = before + whole;
        autoAcc -= whole;
        if (sc.scrollTop === before && before > 0) { setAuto(false); return; }  // reached the end
      }
    }
    autoLast = ts;
    global.requestAnimationFrame(autoTick);
  }
  function setAuto(on) {
    on = !!on;
    if (state.auto === on) return;
    state.auto = on; autoLast = 0; autoAcc = 0;
    setPaused(false);
    if (on) global.requestAnimationFrame(autoTick);
    call('onAutoscroll', on);
  }

  /* ────────────── taps: top quarter = page back, bottom quarter = page on, middle = menu ────────────── */
  var touchStart = null;
  // Pinch to change the font size; the reading position is kept. The new size is saved by the app.
  var pinch = null, noClickUntil = 0;
  function dist(t) { var dx = t[0].clientX - t[1].clientX, dy = t[0].clientY - t[1].clientY; return Math.sqrt(dx * dx + dy * dy); }
  function onPinchStart(e) {
    if (e.touches.length !== 2) return;
    var sc = scroller();
    pinch = { d0: dist(e.touches), fs0: state.display.fontSize, fs: state.display.fontSize,
      ratio: sc.scrollHeight > 0 ? sc.scrollTop / sc.scrollHeight : 0 };
  }
  function onPinchMove(e) {
    if (!pinch || e.touches.length !== 2) return;
    e.preventDefault();
    var fs = Math.max(12, Math.min(60, Math.round(pinch.fs0 * dist(e.touches) / pinch.d0)));
    if (fs === pinch.fs) return;
    pinch.fs = fs;
    state.display.fontSize = fs;
    applyCss();
    var sc = scroller();
    sc.scrollTop = pinch.ratio * sc.scrollHeight;
  }
  function onPinchEnd(e) {
    if (!pinch || e.touches.length > 1) return;
    noClickUntil = performance.now() + 400;
    if (pinch.fs !== pinch.fs0) call('onFontSize', pinch.fs);
    pinch = null;
  }

  function onClick(e) {
    var t = e.target;
    if (t.closest && t.closest('summary, a, button, details > summary *')) return;
    var y = e.clientY, h = global.innerHeight;
    if (performance.now() < noClickUntil) return;  // the end of a pinch
    if (tapPauseOn()) { holdUntil = 0; setPaused(!paused); return; }
    if (state.auto) { holdUntil = 0; call('onTapCenter'); return; }
    if (state.display.tapPage === false) { call('onTapCenter'); return; }
    if (y < h * 0.22) page(-1);
    else if (y > h * 0.78) page(1);
    else call('onTapCenter');
  }

  /* ────────────── public API ────────────── */
  var openSeq = 0;
  var api = {
    open: function (p) {
      if (typeof p === 'string') p = JSON.parse(p);
      state.params = p;
      doc.documentElement.removeAttribute('data-sample');
      if (p.display) api.setDisplay(p.display, true);
      var seq = ++openSeq;
      setState('loading', 'טוען…');
      var run = function () {
        return build(p).then(function (r) {
          if (seq !== openSeq) return;
          state.nav = r.nav || [];
          state.raw = applyGender(markSeason(insertNames(polish(r.html, p), p), p), p.gender);
          paint(false);
          scroller().scrollTop = 0;
          if (p.resume > 0) { var sc0 = scroller(); sc0.scrollTop = p.resume * sc0.scrollHeight; }
          lastSection = -2; reportSection();
          doc.title = r.title;
          call('onLoaded', r.title, JSON.stringify(r.nav.map(function (n) {
            return { label: global.SiduriDivineName.apply(n.label, state.display.divineName), anchor: n.anchor };
          })));
          if (p.section && !(p.resume > 0)) jumpToLabel(p.section, r.nav);
          if (p.autoscroll) setAuto(true);
        });
      };
      return run().catch(function (e) {
        if (seq !== openSeq) return;
        if (global.console) console.warn('[siduri] build failed', e);
        setState('error', 'לא ניתן היה להציג את התפילה', String(e && e.message || e));
        call('onError', String(e && e.message || e));
      });
    },
    setDisplay: function (d, silent) {
      if (typeof d === 'string') d = JSON.parse(d);
      var before = JSON.stringify([state.display.divineName, state.display.nikud, state.display.teamim]);
      Object.keys(d || {}).forEach(function (k) { state.display[k] = d[k]; });
      applyCss();
      var after = JSON.stringify([state.display.divineName, state.display.nikud, state.display.teamim]);
      if (!silent && state.raw && before !== after) paint(true);
    },
    page: page,
    scrollBy: function (px) { scroller().scrollTop += px; },
    scrollLines: scrollLines,
    heading: gotoHeading,
    // Section list of a prayer without showing it (for choosing a start section in a rule).
    navFor: function (reqId, p) {
      if (typeof p === 'string') p = JSON.parse(p);
      build(p).then(function (r) {
        call('onNav', reqId, JSON.stringify(r.nav.map(function (n) {
          return { label: n.label, shown: global.SiduriDivineName.apply(n.label, state.display.divineName) };
        })));
      }, function () { call('onNav', reqId, '[]'); });
    },
    // Settings preview: show fixed sample HTML with the current display settings.
    showSample: function (html) { doc.documentElement.setAttribute('data-sample', '1'); state.raw = html; paint(false); },
    jumpLabel: function (label) { return jumpToLabel(label, state.nav || []); },
    jump: function (anchor) {
      var el = doc.getElementById(anchor);
      if (!el) return;
      var p = el.parentNode;
      while (p && p !== doc.body) { if (p.tagName === 'DETAILS') p.open = true; p = p.parentNode; }
      el.scrollIntoView({ block: 'start' });
      setTimeout(reportSection, 30);
    },
    autoscroll: function (on) { setAuto(on); },
    toggleAutoscroll: function () { setAuto(!state.auto); },
    hold: function (on) { held = !!on; autoLast = 0; },
    setSpeed: function (level) { state.display.speed = Math.max(1, Math.min(10, +level || 3)); },
    // for tests
    _build: build,
    _paused: function () { return paused; },
    _gender: applyGender, _polish: polish, _transform: transform, _state: state,
  };
  global.SiduriReader = api;

  if (doc && doc.addEventListener) {
    doc.addEventListener('click', onClick);
    global.addEventListener('scroll', onScroll, { passive: true });
    doc.addEventListener('touchstart', function () { if (state.auto) holdUntil = Infinity; activity(); }, { passive: true });
    // touchcancel: the system took the touch (a swipe to the home screen, the notifications); without it the
    // scrolling would stay on hold after coming back, until the next touch
    ['touchend', 'touchcancel'].forEach(function (name) {
      doc.addEventListener(name, function () { if (state.auto) holdUntil = performance.now() + 600; }, { passive: true });
    });
    doc.addEventListener('touchstart', onPinchStart, { passive: true });
    doc.addEventListener('touchstart', onLongStart, { passive: true });
    doc.addEventListener('touchmove', onLongMove, { passive: true });
    doc.addEventListener('touchend', onLongEnd, { passive: true });
    doc.addEventListener('touchcancel', onLongEnd, { passive: true });
    doc.addEventListener('touchmove', onPinchMove, { passive: false });
    doc.addEventListener('touchend', onPinchEnd, { passive: true });
    doc.addEventListener('touchcancel', onPinchEnd, { passive: true });
    doc.addEventListener('keydown', function (e) {
      if (e.key === 'PageDown' || e.key === ' ') { page(1); e.preventDefault(); }
      else if (e.key === 'PageUp') { page(-1); e.preventDefault(); }
    });
    doc.addEventListener('DOMContentLoaded', function () {
      applyCss();
      // Opened directly in a browser (tests / preview): read params from the hash.
      if (!Host && global.location && global.location.hash.length > 1) {
        try {
          var hp = JSON.parse(decodeURIComponent(global.location.hash.slice(1)));
          var r = api.open(hp);
          // preview/test hook: {"headings": n} moves n headings forward after loading
          if (hp.headings && r) r.then(function () { for (var k = 0; k < hp.headings; k++) gotoHeading(1); });
        } catch (e) { /* ignore */ }
      }
      call('onReady');
    });
  }
})(window);
