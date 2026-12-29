"""Regenerate the original travel collage with Pillow."""
from PIL import Image, ImageDraw, ImageChops
import random, math
random.seed(142)
W,H=1500,780
im=Image.new('RGB',(W,H),'#abd9ed')
d=ImageDraw.Draw(im)
ink='#202f47'
def poly(points,c): d.polygon(points,fill=c)
def line(points,c,w=5): d.line(points,fill=c,width=w,joint='curve')
def edge(points):
    out=[]
    for (x,y),(u,v) in zip(points,points[1:]):
        n=max(1,int(math.hypot(x-u,y-v)/6))
        for i in range(n):
            out.append((x+(u-x)*i/n+random.uniform(-4,4),y+(v-y)*i/n+random.uniform(-4,4)))
    return out+[points[-1]]
def layer(points,c,trim=6):
    pts=edge(points)+[(W,H),(0,H)]
    poly([(x,y-trim) for x,y in pts],'#fff7e6')
    poly(pts,c)
def tree(x,y,s,c):
    line([(x,y),(x,y-s)],c,int(s*.045)+1)
    for i in range(4):
        h=y-s+i*s*.17
        r=s*(.11+i*.032)
        poly(edge([(x,h),(x-r,h+s*.36),(x+r,h+s*.35)]),c)
d.ellipse((112,79,438,405),'#ffbe3e')
for x,y,w in [(0,233,280),(473,125,205),(1150,277,350),(865,352,140)]:
    for i in range(4):
        r=w*random.uniform(.1,.21)
        a=x+w*(i+1)/5
        d.ellipse((a-r,y-1.5*r,a+r,y+.3*r),'#fff9e8')
    poly(edge([(x-20,y),(x+w,y-19),(x+w+28,y+6),(x,y+14)]),'#fff9e8')
layer([(0,320),(195,462),(412,305),(600,465),(716,395),(888,488),(1210,340),(1500,475)],'#739bc4')
layer([(0,332),(98,270),(374,495),(495,432),(708,563),(1002,459),(1070,484),(1347,307),(1500,399)],'#4062a6')
poly(edge([(1206,398),(1347,305),(1453,370),(1354,343),(1367,385),(1304,351)]),'#fff8e5')
layer([(0,425),(325,521),(496,503),(640,556),(885,564),(1198,463),(1500,418)],'#237777')
d.rectangle((0,571,W,H),'#70cdd0')
for _ in range(110):
    x=random.randrange(W); y=random.randrange(579,H)
    line([(x,y),(x+random.randrange(10,130),y)],random.choice(['#f8ebbc','#339899','#fff9e8']),random.randrange(1,6))
for side in (1,-1):
    for _ in range(72):
        t=random.randrange(490)
        x=t if side==1 else W-t
        tree(x,555+t*.13,random.uniform(.13,.5)*(500-t)+30,'#155357')
layer([(0,545),(470,595),(590,646),(400,671),(0,700)],'#efae3e')
layer([(0,643),(335,670),(512,735),(800,763),(1130,637),(1500,546)],'#206358')
for x,y,s in [(43,690,340),(182,671,268),(652,812,125),(1333,720,244),(1480,700,380),(1130,767,200)]:
    tree(x,y,s,ink)
poly([(275,630),(275,548),(344,475),(490,552),(490,631)],'#ff704b')
poly([(275,630),(275,548),(344,475),(405,545),(405,630)],'#fff3cf')
poly([(261,557),(335,463),(447,463),(514,556),(395,556),(336,484),(277,557)],ink)
d.rectangle((319,569,358,630),ink)
d.rectangle((431,570,466,599),'#ffda74')
for j in range(3):
    x=460+j*47;y=219-(j%2)*30
    line([(x,y),(x+15,y+9),(x+29,y-5)],ink,5)
# A dashed looping flight trail
prev=None
for i in range(601):
    t=i/600
    x=284+755*t+166*math.sin(t*math.pi*2)
    y=337-90*t+96*math.sin(3*math.pi*t)
    if prev and i%19<11: line([prev,(x,y)],ink,6)
    prev=x,y
plane=[(834,155),(1291,50),(1108,330),(1012,244),(946,298),(949,216)]
line(plane+[plane[0]],'#fffdf5',34)
poly(plane,'#ff613d')
poly([(834,155),(1291,50),(949,216)],'#ffaf70')
poly([(949,216),(1291,50),(1012,244),(946,298)],'#fff6de')
line(plane+[plane[0]],ink,8)
line([(949,216),(1291,50),(1012,244)],ink,6)
for x,y,s in [(773,105,31),(1318,222,32),(605,414,23),(1392,148,17)]:
    poly([(x,y-s),(x+s*.25,y-5),(x+s,y),(x+6,y+6),(x,y+s),(x-6,y+5),(x-s,y),(x-6,y-5)],'#fffdea')
grain=Image.effect_noise(im.size,13).convert('RGB')
ImageChops.add(im,grain,1,128*-1).save('app/src/main/res/drawable-nodpi/postcard.jpg',quality=94)
