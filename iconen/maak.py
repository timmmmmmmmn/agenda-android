"""Maakt de iconen van Agenda (ook de 31 dagen) en Notities als vectoren, plus voorbeeld.svg.
Nodig: pip install fonttools skia-pathops"""
import os
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.boundsPen import BoundsPen
A=os.path.expanduser('~/AndroidStudioProjects/Agenda/app/src/main/res/'); N=os.path.expanduser('~/notities/android/app/src/main/res/')
f=instantiateVariableFont(TTFont(os.path.join(os.path.dirname(os.path.abspath(__file__)),'instrument_sans.ttf')),{'wght':700,**({'wdth':100} if any(a.axisTag=='wdth' for a in TTFont(os.path.join(os.path.dirname(os.path.abspath(__file__)),'instrument_sans.ttf'))['fvar'].axes) else {})})
from fontTools.ttLib.removeOverlaps import removeOverlaps
removeOverlaps(f,[f.getBestCmap()[ord(c)] for c in '0123456789'])
gs=f.getGlyphSet(); cm=f.getBestCmap()
def cijfers(t,cx,cy,h):
    # gecentreerd op (cx,cy), cijferhoogte h
    adv=0; delen=[]
    for c in t:
        g=cm[ord(c)]; bp=BoundsPen(gs); gs[g].draw(bp); delen.append((g,adv,bp.bounds)); adv+=gs[g].width+4
    x0=delen[0][1]+delen[0][2][0]; x1=delen[-1][1]+delen[-1][2][2]; y0=min(d[2][1] for d in delen); y1=max(d[2][3] for d in delen)
    s=h/(y1-y0); uit=''
    for g,a,b in delen:
        p=SVGPathPen(gs,ntos=lambda v:('%.2f'%v).rstrip('0').rstrip('.')); gs[g].draw(TransformPen(p,(s,0,0,-s,cx-(x0+x1)/2*s+a*s,cy+(y0+y1)/2*s))); uit+=p.getCommands()
    return uit
def rr(x,y,w,h,tl,tr=None,br=None,bl=None):
    tr=tl if tr is None else tr; br=tl if br is None else br; bl=tl if bl is None else bl
    n=lambda *v:' '.join(('%.2f'%i).rstrip('0').rstrip('.') for i in v)
    a=lambda r,dx,dy:f'a{n(r,r)} 0 0 1 {n(dx,dy)}' if r else ''
    return f'M{n(x+tl,y)}H{n(x+w-tr)}{a(tr,tr,tr)}V{n(y+h-br)}{a(br,-br,br)}H{n(x+bl)}{a(bl,-bl,-bl)}V{n(y+tl)}{a(tl,tl,-tl)}z'
def vector(paden):
    o='<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
    for d,k,*eo in paden:
        fr=' android:fillType="evenOdd"' if eo else ''
        if isinstance(k,tuple): o+=f'    <path android:pathData="{d}"{fr}>\n        <aapt:attr name="android:fillColor">\n            <gradient android:type="linear" android:startX="54" android:startY="18" android:endX="54" android:endY="90" android:startColor="{k[0]}" android:endColor="{k[1]}" />\n        </aapt:attr>\n    </path>\n'
        else: o+=f'    <path android:pathData="{d}" android:fillColor="{k}"{fr} />\n'
    return o+'</vector>\n'
def svg(lagen,maat=300,masker=True,kleur=None):
    ps='';defs='<clipPath id="m"><path d="M54 18C80 18 90 28 90 54S80 90 54 90 18 80 18 54 28 18 54 18z"/></clipPath>'
    i=0
    for l in lagen:
        for d,k,*eo in l:
            fr=' fill-rule="evenodd"' if eo else ''
            if isinstance(k,tuple):
                i+=1; defs+=f'<linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="54" y1="18" x2="54" y2="90"><stop stop-color="{k[0]}"/><stop offset="1" stop-color="{k[1]}"/></linearGradient>'; k=f'url(#g{i})'
            ps+=f'<path d="{d}" fill="{k}"{fr}/>'
    return f'<defs>{defs}</defs><g clip-path="url(#m)">{ps}</g>'
vol='M0 0H108V108H0z'
# Agenda: kaart met rode kop en een grote 15
abg=[(vol,('#30309A','#1C1C55'))]
k=(31,30,46,48)
d15=cijfers('15',54,62.2,21.5)
ring=lambda x:rr(x-1.9,26.2,3.8,9.6,1.9)
afg=[(rr(*k,11),'#FFFFFF'),(rr(31,30,46,14.6,11,11,0,0),('#E0262D','#B3141B')),(d15,'#14141C'),(ring(43)+ring(65),'#FFFFFF')]
gat=lambda x:rr(x-3.4,24.7,6.8,12.6,3.4)
amo=[(rr(31,47,46,31,2.5,2.5,11,11)+d15,'#FFFFFF',1),(rr(31,30,46,14.4,11,11,2.5,2.5),'#FFFFFF')]
# Notities: crème vel met zwarte titel, rode streep en regels
nbg=[(vol,('#C4262C','#8A1217'))]
vel=rr(33,28.5,42,51,12)
r=[rr(41,38,20,5,2.5),rr(41,49.6,26,3.6,1.8),rr(41,57.6,26,3.6,1.8),rr(41,65.6,16,3.6,1.8)]
nfg=[(vel,'#FCF6D2'),(r[0],'#1B1916'),(''.join(r[1:]),'#B8474B')]
nmo=[(vel+''.join(r),'#FFFFFF',1)]
for base,bg,fg,mo in((A,abg,afg,amo),(N,nbg,nfg,nmo)):
    os.makedirs(base+'drawable',exist_ok=True)
    for n,p in(('bg',bg),('fg',fg),('mono',mo)): open(base+f'drawable/ic_launcher_{n}.xml','w').write(vector(p))
for dag in range(1,32):
    c=cijfers(str(dag),54,62.2,21.5)
    open(A+f'drawable/ic_dag_fg_{dag}.xml','w').write(vector([afg[0],afg[1],(c,'#14141C'),afg[3]]))
    open(A+f'drawable/ic_dag_mono_{dag}.xml','w').write(vector([(rr(31,47,46,31,2.5,2.5,11,11)+c,'#FFFFFF',1),amo[1]]))
    open(A+f'mipmap-anydpi-v26/ic_dag_{dag}.xml','w').write(f'<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_launcher_bg" />\n    <foreground android:drawable="@drawable/ic_dag_fg_{dag}" />\n    <monochrome android:drawable="@drawable/ic_dag_mono_{dag}" />\n</adaptive-icon>\n')
def html(l,x,s): return f'<svg x="{x}" y="20" width="{s}" height="{s}" viewBox="18 18 72 72">{svg(l).replace("url(#g","url(#g%d_"%x).replace(chr(34)+"g","\"g%d_"%x).replace("#m","#m%d"%x).replace("\"m\"","\"m%d\""%x)}</svg>'
tint=lambda mo:[[(d,'#2B3A5E',*e) for d,_,*e in mo]]
T='<svg xmlns="http://www.w3.org/2000/svg" width="1000" height="300" viewBox="0 0 1000 300"><rect width="1000" height="300" fill="#8fa3b8"/>'
T+=html([abg,afg],20,240)+html([nbg,nfg],280,240)+html([[(vol,'#C9D7F5')]]+tint(amo),540,130)+html([[(vol,'#C9D7F5')]]+tint(nmo),690,130)+html([abg,afg],850,50)+html([nbg,nfg],920,50)+'</svg>'
open('/tmp/voorbeeld.svg','w').write(T)
