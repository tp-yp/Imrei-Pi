#!/usr/bin/env python3
"""Builds the bundled texts in app/src/main/assets/texts/ (format: the reader's personal-prayer format:
'# heading', '> instruction', blank line between paragraphs).

  python3 tools/build-texts.py <dir with Sefaria JSON files>

Files expected in that dir (from storage.googleapis.com/sefaria-export):
  Exodus.json, Psalms.json  Tanakh/.../Hebrew/Tanach with Ta'amei Hamikra.json   (WLC, Public Domain)
  OnkelosExodus.json        Tanakh/Targum/Onkelos/Torah/Onkelos Exodus/Hebrew/Torat Emet.json   (CC-BY-NC)
  ShelahII.json             Musar/Acharonim/Shenei Luchot HaBerit/Hebrew/... Part II.json   (Public Domain)
"""
import json, os, re, sys

src = sys.argv[1]
out = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'assets', 'texts')
os.makedirs(out, exist_ok=True)
load = lambda n: json.load(open(os.path.join(src, n), encoding='utf-8'))


def clean_verse(s):
    s = re.sub(r'\s*\((?:פ|ס)\)\s*$', '', s)
    s = re.sub(r'[א-ת]+־?\s?\[([^\]]+)\]', r'\1', s)       # ketiv [qere] -> qere
    s = s.replace('\u200d', '')
    s = re.sub(r'־\s+', '־', s)
    s = re.sub(r'\s*׀\s*', ' ׀ ', s)
    return re.sub(r'\s+', ' ', s).strip()


def strip_tags(s):
    return re.sub(r'\s+', ' ', re.sub(r'<[^>]+>', '', s)).strip()


# ── פרשת המן: שמות טז, ד–לו, שנים מקרא ואחד תרגום ──
ex = load('Exodus.json')['text'][15]
onk = load('OnkelosExodus.json')['text'][15]
lines = ['# פרשת המן', '> שנים מקרא ואחד תרגום (שמות טז, ד–לו)', '']
for v in range(4, 37):
    heb, tg = clean_verse(ex[v - 1]), strip_tags(onk[v - 1])
    assert heb and tg, v
    lines += [heb, heb, tg, '']
open(os.path.join(out, 'parashat_haman.txt'), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')

# ── תפילת השל"ה: שני לוחות הברית, עשרה מאמרות, מסכת תמיד, נר מצוה ──
ner = load('ShelahII.json')['text']['Aseret HaDibrot']['Tamid']['Ner Mitzva']
t = strip_tags(ner[166]).replace('[בי]', 'בי')
assert t.startswith('אתה הוא') and 'שומע תפלה' in t
ps = load('Psalms.json')['text']
ps128 = '\n'.join(clean_verse(x) for x in ps[127])
t = t.replace(" שיר המעלות אשרי כל ירא כו' עד שלום על ישראל.", ':\n\n' + ps128 + '\n\n')
t = t.replace("יהיו לרצון אמרי פי כו':", '\n\n' + clean_verse(ps[18][14]))
assert "כו'" not in t, t[-200:]
paras = [p.strip() for chunk in t.split('\n\n') for p in re.split(r'(?<=[.:])\s+(?=(?:ובכן|אבינו אב|כי על כן|ויהיו|ותן לכל|ותזמין|אתה ה\' יודע|אנא ה\'))', chunk) if p.strip()]
lines = ['# תפילת השל"ה',
         '> נאמרת בערב ראש חודש סיון, על הבנים ועל הדורות הבאים. נוסח השל"ה הקדוש (שני לוחות הברית, מסכת תמיד, נר מצוה)', '']
for p in paras:
    lines += [p, '']
open(os.path.join(out, 'tefilat_hashelah.txt'), 'w', encoding='utf-8').write('\n'.join(lines))


def write(name, title, intro, paras):
    lines = ['# ' + title] + (['> ' + intro] if intro else []) + ['']
    for x in paras:
        lines += [x, ''] if not x.startswith(('#', '>')) else [x, '']
    open(os.path.join(out, name + '.txt'), 'w', encoding='utf-8').write('\n'.join(lines))


def small_only(s):
    t = re.sub(r'</?b>', '', s.strip())
    return re.fullmatch(r'<small>(?:(?!</?small>).)*</small>', t) is not None


def te_paras(items):
    """Torat Emet siddur items: short all-<small> items are instructions, the rest text."""
    res = []
    for it in items:
        t = strip_tags(it.replace('<br>', ' '))
        if not t:
            continue
        res.append('> ' + t if small_only(it) and len(t) < 300 else t)
    return res


# ── נשמת כל חי, עדות המזרח (סידור עדות המזרח, תורת אמת) ──
pd = load('SiddurEM_TE.json')['text']['Shabbat Shacharit']["Pesukei D'Zimra"]
plain = lambda t: re.sub('[\u0591-\u05c7]', '', strip_tags(t))
assert plain(pd[19]).startswith('נשמת') and plain(pd[29]).startswith('ישתבח'), (plain(pd[19])[:20], plain(pd[29])[:20])
acro = ' '.join(strip_tags(x) for x in pd[23:27])        # בפי ישרים... (יצחק רבקה)
nm = [strip_tags(x) for x in pd[19:23]] + [acro, strip_tags(pd[27]), strip_tags(pd[29])]
write('nishmat_em', 'נשמת כל חי (עדות המזרח)', None, nm)

# ── נשמת כל חי, אשכנז (סידור דעת, נחלת הכלל). The Daat text lost its holam and sin marks:
#    restore each word from the same word in the Torat Emet siddurim, a few by hand. ──
import collections
def walk(x):
    if isinstance(x, dict):
        for v in x.values(): yield from walk(v)
    elif isinstance(x, list):
        for v in x: yield from walk(v)
    elif isinstance(x, str): yield x
key = lambda w: re.sub('[\u05b9\u05ba\u05c2]', '', w)
words = collections.defaultdict(collections.Counter)
for f in ('SiddurSefard_TE.json', 'SiddurEM_TE.json'):
    for st in walk(load(f)['text']):
        for w in re.findall('[\u05d0-\u05ea\u05b0-\u05c7]+', re.sub(r'<[^>]+>|[\u0591-\u05af\u05bd]', '', st)):
            words[key(w)][w] += 1
fix = {'בָּשר': 'בָּשָׂר', 'וְהַמֵּשיחַ': 'וְהַמֵּשִׂיחַ', 'וְשפְתותֵינוּ': 'וְשִׂפְתוֹתֵינוּ', 'שֶׁעָשיתָ': 'שֶׁעָשִׂיתָ',
       'וּבְשבָע': 'וּבְשָׂבָע', 'שמְתָּ': 'שַׂמְתָּ', 'לְּבָבות': 'לְּבָבוֹת', 'וְנִשּא': 'וְנִשָּׂא', 'יִשרָאֵל': 'יִשְׂרָאֵל'}
import unicodedata
nfc = lambda x: unicodedata.normalize('NFC', x)
nfix = {nfc(k): k for k in fix}
def restore(t):
    def one(m):
        w = m.group(0)
        if nfc(w) in nfix: return fix[nfix[nfc(w)]]
        c = words.get(key(w))
        return c.most_common(1)[0][0] if c else w
    return re.sub('[\u05d0-\u05ea\u05b0-\u05c7]+', one, t)
da = load('DaatAshkenaz.json')['text']['Shabbat']['Shacharit']['Pesukei Dezimra']
nish = strip_tags(da['Nishmat Kol Chai'][0])
na = []
for seg in re.split(r'(?<=[:.])\s+', nish):
    if not na or plain(seg).startswith(('אלהי הראשונים', 'אלו פינו', 'על כן אברים', 'מי ידמה')):
        na.append(seg)
    else:
        na[-1] += ' ' + seg
assert len(na) == 5, len(na)
sa = [strip_tags(re.sub(r'<em>.*?</em>', '', x.replace('<br>', ' '))) for x in da['Shochen Ad']]
na += sa + [strip_tags(da['Yishtabach'][0])]
write('nishmat_ashkenaz', 'נשמת כל חי (אשכנז)', None, [restore(x) for x in na])

# ── פרק שירה (תורת אמת) ──
pk = load('PerekShirah_TE.json')['text']
heb_num = ['א', 'ב', 'ג', 'ד', 'ה', 'ו']
pp = []
for i, ch in enumerate(pk['']):
    if not ch: continue
    pp.append('# פרק ' + heb_num[i])
    pp += [strip_tags(x) for x in ch if strip_tags(x)]
pp.append('# ' + strip_tags(pk['Concluding Prayer'][0]))
pp += [strip_tags(x) for x in pk['Concluding Prayer'][1:]]
write('perek_shira', 'פרק שירה', None, pp)

# ── אגרת הרמב"ן (ויקיטקסט) ──
rb = [strip_tags(x) for x in load('IggeretHaRamban_Wiki.json')['text']]
write('igeret_haramban', 'אגרת הרמב"ן', 'אגרת הרמב"ן לבנו. "תקרא האגרת הזאת פעם אחת בשבוע ולא תפחות"', rb)

# ── שיר השירים (עם טעמים) ──
sh = load('SongOfSongs.json')['text']
pp = []
for i, ch in enumerate(sh):
    pp.append('# פרק ' + 'אבגדהוזח'[i])
    pp += [' '.join(clean_verse(v) for v in ch)]
write('shir_hashirim', 'שיר השירים', None, pp)

# ── סדר ברכת האילנות (סידור עדות המזרח, תורת אמת) ──
il = load('SiddurEM_TE.json')['text']['Nissan']['Blessing of the Trees']
write('birkat_hailanot', 'סדר ברכת האילנות', 'בחודש ניסן, כשרואה אילנות פורחים', te_paras(il[2:]))

# ── צעטיל קטן, רבי אלימלך מליזענסק (נועם אלימלך, לבוב תקמ"ח) ──
tz = load('NoamElimelech.json')['text']['Introduction']['The Tzetel Katan']
tz = [strip_tags(x.replace('<br>', '\n')) for x in tz]
first = tz[0].split('א.', 1)
write('tzetel_katan', 'צעטיל קטן', 'מאת הרבי רבי אלימלך מליזענסק. ' + first[0].strip(), ['א.' + first[1]] + tz[1:-1])

open(os.path.join(out, 'SOURCE.txt'), 'w', encoding='utf-8').write(
    'parashat_haman.txt: שמות טז, ד–לו.\n'
    '  Hebrew: Sefaria "Tanach with Ta\'amei Hamikra" (Westminster Leningrad Codex), Public Domain.\n'
    '  Targum Onkelos: Sefaria "Torat Emet" (toratemetfreeware.com), CC-BY-NC.\n'
    'tefilat_hashelah.txt: שני לוחות הברית, מסכת תמיד, נר מצוה (Sefaria, "Shenei Luchot HaBrit, based on Amsterdam, 1698 ed. Part II",\n'
    '  NLI, Public Domain). שיר המעלות (תהלים קכח) and יהיו לרצון (תהלים יט, טו) written out from the same Tanach.\n'
    'nishmat_em.txt, birkat_hailanot.txt: Sefaria "Siddur Edot HaMizrach, Torat Emet 357", CC-BY-NC.\n'
    'nishmat_ashkenaz.txt: Sefaria "Daat Siddur Ashkenaz" (daat.ac.il), Public Domain; holam/sin marks restored from Torat Emet.\n'
    'perek_shira.txt: Sefaria "Perek Shirah, Torat Emet 357", CC-BY-NC.\n'
    'igeret_haramban.txt: Sefaria "Iggeret HaRamban, HeWiki" (he.wikisource.org), CC-BY-SA.\n'
    'shir_hashirim.txt: Sefaria "Tanach with Ta\'amei Hamikra" (WLC), Public Domain.\n'
    'tzetel_katan.txt: Sefaria "Noam Elimelech, Lvov, 1788" (he.wikisource.org), Public Domain.\n'
    'Built by tools/build-texts.py.\n')
print('ok')
