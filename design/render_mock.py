from PIL import Image, ImageDraw, ImageFilter, ImageFont
import sys
S=2  # supersample
W,H=1200,900
def hexc(h,a=255): h=h.lstrip('#'); return (int(h[0:2],16),int(h[2:4],16),int(h[4:6],16),a)
PAL=[('#FF9AC9','#FF4F9A','#E62E7D'),('#8EC2FF','#3D8BFF','#1F66E0'),('#9BF0BF','#22CC6E','#13A556'),('#FFD27A','#FF9F1C','#F07C00'),('#C7AFFF','#8B5CFF','#6A3BE6')]
font=lambda s: ImageFont.truetype('/usr/share/fonts/opentype/inter/Inter-Bold.otf', s*S)
img=Image.new('RGBA',(W*S,H*S))
# wallpaper gradient
d=ImageDraw.Draw(img)
for y in range(H*S):
    t=y/(H*S); c=(int(40+60*t),int(30+40*t),int(90+60*t),255); d.line([(0,y),(W*S,y)],fill=c)
def lerp(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(4))
def balloon(x,y,w,h,pi,label):
    x,y,w,h=[v*S for v in (x,y,w,h)]
    light,base,dark=[hexc(c) for c in PAL[pi]]
    r=min(w,h)//2
    # shadow
    sh=Image.new('RGBA',img.size,(0,0,0,0)); sd=ImageDraw.Draw(sh)
    sd.rounded_rectangle([x+4*S,y+10*S,x+w-4*S,y+h+6*S],r,fill=dark[:3]+(110,))
    sh=sh.filter(ImageFilter.GaussianBlur(6*S)); img.alpha_composite(sh)
    # body gradient
    body=Image.new('RGBA',(w,h)); bd=ImageDraw.Draw(body)
    for yy in range(h):
        t=yy/h; c=lerp(light,base,t/0.5) if t<0.5 else lerp(base,dark,(t-0.5)/0.5); bd.line([(0,yy),(w,yy)],fill=c)
    mask=Image.new('L',(w,h),0); ImageDraw.Draw(mask).rounded_rectangle([0,0,w-1,h-1],r,fill=255)
    img.paste(body,(x,y),mask)
    d=ImageDraw.Draw(img)
    d.rounded_rectangle([x,y,x+w-1,y+h-1],r,outline=(255,255,255,110),width=3*S)
    # gloss
    gl=Image.new('RGBA',img.size,(0,0,0,0)); gd=ImageDraw.Draw(gl)
    gd.ellipse([x+r*0.45,y+h*0.12,x+r*0.45+min(w*0.35,r*1.4),y+h*0.12+h*0.2],fill=(255,255,255,190))
    gd.ellipse([x+r*0.45+min(w*0.35,r*1.4)+6*S,y+h*0.15,x+r*0.45+min(w*0.35,r*1.4)+6*S+h*0.09,y+h*0.15+h*0.09],fill=(255,255,255,160))
    img.alpha_composite(gl.filter(ImageFilter.GaussianBlur(1*S)))
    f=font(30 if h>90 else 26); tw=d.textlength(label,font=f)
    d.text((x+w/2-tw/2+1*S,y+h/2-17*S+3*S),label,font=f,fill=(0,0,0,70))
    d.text((x+w/2-tw/2,y+h/2-17*S),label,font=f,fill=(255,255,255,255))
def caption(x,y,s): ImageDraw.Draw(img).text((x*S,y*S),s,font=font(18),fill=(255,255,255,200))
labels=['KEN','JI','HUB','+']
# H4
caption(60,40,'Horizontal x4 (4x1)')
for i in range(4): balloon(60+i*150,75,138,90,i,labels[i])
# H2
caption(60,210,'Horizontal x2 (2x1)')
for i in range(2): balloon(60+i*150,245,138,90,i,labels[i])
# single
caption(420,210,'Single (1x1)')
balloon(420,245,110,110,0,'KEN')
# V3
caption(720,40,'Vertical x3 (1x3)')
for i in range(3): balloon(720,75+i*120,160,108,i,labels[i])
# V2 wide
caption(940,40,'Vertical x2 (2x2)')
for i in range(2): balloon(940,75+i*170,200,156,i+2,labels[i])
caption(60,430,'Palette: pink #FF4F9A  blue #3D8BFF  lime #22CC6E  orange #FF9F1C  purple #8B5CFF')
for i in range(5): balloon(60+i*150,470,138,70,i,['PINK','BLUE','LIME','ORANGE','PURPLE'][i])
caption(60,580,'Balloon = top-light gradient + soft colored drop shadow + white rim 2dp + gloss highlight + dot')
caption(60,610,'Text: white, bold, soft dark shadow. Widget root transparent (buttons float on wallpaper).')
img=img.resize((W,H),Image.LANCZOS)
img.convert('RGB').save(sys.argv[1],quality=92)
