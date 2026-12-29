from PIL import Image,ImageDraw,ImageFont,ImageChops
from pathlib import Path
ink='#192846'
bg='#3452df'
im=Image.new('RGB',(1080,1080),bg)
d=ImageDraw.Draw(im)
for x in range(0,1080,45):
    for y in range(0,1080,45):d.ellipse((x,y,x+5,y+5),'#6683fb')
for x,y,w in [(310,374,41),(388,317,18),(759,680,36),(263,670,21)]:
    d.polygon([(x,y-w),(x+w*.25,y-w*.25),(x+w,y),(x+w*.25,y+w*.25),(x,y+w),(x-w*.25,y+w*.25),(x-w,y),(x-w*.25,y-w*.25)],'#ffec91')
plane=[(469,300),(694,241),(619,395),(572,356),(539,390),(539,345)]
d.line(plane+[plane[0]],'#fffcef',32,joint='curve')
d.polygon(plane,'#ff7550')
d.polygon([(469,300),(694,241),(539,345)],'#ffcf60')
d.polygon([(539,345),(694,241),(572,356),(539,390)],'#fff6df')
d.line(plane+[plane[0]],ink,9,joint='curve')
d.line([(539,345),(694,241),(572,356)],ink,7)
font=ImageFont.truetype('app/src/main/res/font/nunito.ttf',165)
font.set_variation_by_axes([1000])
for i,(c,color,angle) in enumerate(zip('VOZO',['#fff9ec','#ffcf52','#ff8e7c','#89e7c1'],[10,-6,7,-8])):
    tile=Image.new('RGBA',(240,275))
    t=ImageDraw.Draw(tile)
    t.rounded_rectangle((35,38,210,254),22,ink)
    t.rounded_rectangle((32,28,205,238),21,color,ink,9)
    t.text((118,139),c,font=font,fill=ink,anchor='mm',stroke_width=1)
    tile=tile.rotate(angle,Image.Resampling.BICUBIC)
    im.paste(tile,(i*151+194,[399,413,385,397][i]),tile)
d.line([(346,715),(438,695),(575,680),(690,688),(533,710),(472,734)],'#fffafa',13,joint='curve')
im=ImageChops.add(im,Image.effect_noise(im.size,9).convert('RGB'),1,-128)
im.resize((432,432),Image.Resampling.LANCZOS).save('app/src/main/res/drawable-nodpi/scraps.png')
im.crop((122,122,958,958)).resize((512,512),Image.Resampling.LANCZOS).save('VOZO-icon.png')
