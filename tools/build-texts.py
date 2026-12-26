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

open(os.path.join(out, 'SOURCE.txt'), 'w', encoding='utf-8').write(
    'parashat_haman.txt: שמות טז, ד–לו.\n'
    '  Hebrew: Sefaria "Tanach with Ta\'amei Hamikra" (Westminster Leningrad Codex), Public Domain.\n'
    '  Targum Onkelos: Sefaria "Torat Emet" (toratemetfreeware.com), CC-BY-NC.\n'
    'tefilat_hashelah.txt: שני לוחות הברית, מסכת תמיד, נר מצוה (Sefaria, "Shenei Luchot HaBrit, based on Amsterdam, 1698 ed. Part II",\n'
    '  NLI, Public Domain). שיר המעלות (תהלים קכח) and יהיו לרצון (תהלים יט, טו) written out from the same Tanach.\n'
    'Built by tools/build-texts.py.\n')
print('ok')
