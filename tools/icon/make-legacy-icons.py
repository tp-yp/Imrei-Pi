# Makes the PNG launcher icons for Android 4.4–7 (mipmap-*dpi/ic_launcher.png) from drawable/ic_launcher_fg.xml.
# Some launchers on old phones cast the app icon to a bitmap and crash on an XML icon.
# Run: pip install resvg-py; python3 tools/icon/make-legacy-icons.py
import re, sys, os, resvg_py, base64
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
src=open(os.path.join(ROOT, 'app/src/main/res/drawable/ic_launcher_fg.xml')).read()
paths=[]
# parse <path ...> or <path ...>...</path> with optional aapt gradient
for m in re.finditer(r'<path(.*?)(/>|>(.*?)</path>)', src, re.S):
    attrs=m.group(1); inner=m.group(3) or ''
    d=re.search(r'android:pathData="([^"]+)"',attrs).group(1)
    fill=re.search(r'android:fillColor="([^"]+)"',attrs)
    stroke=re.search(r'android:strokeColor="([^"]+)"',attrs)
    sw=re.search(r'android:strokeWidth="([^"]+)"',attrs)
    cap=re.search(r'android:strokeLineCap="([^"]+)"',attrs)
    def col(c):
        c=c.lstrip('#')
        if len(c)==8: return '#'+c[2:], int(c[:2],16)/255
        return '#'+c,1.0
    a=''
    gid=None
    g=re.search(r'<gradient(.*?)>(.*?)</gradient>',inner,re.S)
    if g:
        gid='g%d'%len(paths)
        ga=g.group(1)
        xy={k:re.search(r'android:%s="([^"]+)"'%k,ga).group(1) for k in ['startX','startY','endX','endY']}
        stops=''.join('<stop offset="%s" stop-color="%s" stop-opacity="%.3f"/>'%(o,*col(c)) for o,c in re.findall(r'android:offset="([^"]+)" android:color="([^"]+)"',g.group(2)))
        paths.append('<defs><linearGradient id="%s" gradientUnits="userSpaceOnUse" x1="%s" y1="%s" x2="%s" y2="%s">%s</linearGradient></defs>'%(gid,xy['startX'],xy['startY'],xy['endX'],xy['endY'],stops))
        a+=' fill="url(#%s)"'%gid
    elif fill:
        c,o=col(fill.group(1)); a+=' fill="%s" fill-opacity="%.3f"'%(c,o)
    else: a+=' fill="none"'
    if stroke:
        c,o=col(stroke.group(1)); a+=' stroke="%s" stroke-opacity="%.3f" stroke-width="%s"'%(c,o,sw.group(1) if sw else '1')
        if cap: a+=' stroke-linecap="%s"'%cap.group(1)
    paths.append('<path d="%s"%s/>'%(d,a))
svg='''<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">
<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#B5761A"/><stop offset="1" stop-color="#5E3A06"/></linearGradient></defs>
<circle cx="54" cy="54" r="51" fill="url(#bg)"/>
<g transform="translate(54 56) scale(1.1) translate(-54 -56)">%s</g></svg>'''%''.join(paths)
for name,px in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    b=resvg_py.svg_to_bytes(svg_string=svg, width=px, height=px)
    data=bytes(b) if not isinstance(b,str) else base64.b64decode(b)
    d = os.path.join(ROOT, f'app/src/main/res/mipmap-{name}')
    os.makedirs(d, exist_ok=True)
    open(os.path.join(d, 'ic_launcher.png'),'wb').write(data)
    print(name, len(data))
