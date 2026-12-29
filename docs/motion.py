"""Run from the root with `python docs/motion.py` (Pillow 13)."""
from math import sin, cos, pi
from PIL import Image, ImageDraw
from illustrate import cover, font, ink, blue, cream, mint, yellow, coral, paper, paste, sparkle, out, res


def animate(name, render, count, interval):
    # A shared palette keeps static artwork still and makes GIF deltas small.
    first = render(0)
    palette = first.quantize(240, dither=Image.Dither.NONE)
    frames = [render(i/count).quantize(palette=palette, dither=Image.Dither.NONE)
              for i in range(count)]
    frames[0].save(out / f"{name}.gif", save_all=True, append_images=frames[1:],
                   duration=interval, loop=0, optimize=True, disposal=1)


def header(t):
    return cover(t).resize((1200, 488), Image.Resampling.LANCZOS)


def card(color, tilt):
    s = Image.new("RGBA", (529, 452))
    d = ImageDraw.Draw(s)
    d.rounded_rectangle((27, 30, 512, 438), 37, ink)
    d.rounded_rectangle((19, 18, 504, 426), 37, color, ink, 6)
    paste(back, s, 280+560*len(tiles), 254, tilt)
    tiles.append(tilt)


back = paper(2240, 524)
tiles = []
for shade, angle in [("#ffdd91", 3), ("#ffd0bd", -2), ("#c2d6ff", 2), ("#a7ebcd", -3)]:
    card(shade, angle)
for i, label in enumerate(["Chat", "Share photos", "Voice notes", "Call"]):
    ImageDraw.Draw(back).text((280+560*i, 374), label, ink, font(66, True), anchor="mm")

photo = Image.new("RGBA", (235, 195), "white")
photo.paste(Image.open(res/"drawable-nodpi/postcard.jpg").resize((205, 128)), (15, 15))
ImageDraw.Draw(photo).rectangle((0, 0, 234, 194), outline=ink, width=7)
phone = Image.new("RGBA", (210, 210))
hand = ImageDraw.Draw(phone)
hand.arc((17, -151, 360, 191), 92, 178, ink, 56)
for x, y in [(49, 45), (161, 157)]:
    hand.rounded_rectangle((x-40, y-34, x+40, y+34), 16, ink)


def features(t):
    im = back.copy()
    d = ImageDraw.Draw(im)
    a = t*2*pi
    # Typing dots rise one after another.
    d.rounded_rectangle((154, 115, 407, 272), 59, "white", ink, 7)
    d.polygon([(215, 260), (203, 310), (279, 260)], "white")
    d.line([(210, 270), (203, 310), (264, 270)], ink, 7)
    for j in range(3):
        x = 220+j*60
        y = 198-32*max(0, sin(2*a-j*.8))**2
        d.ellipse((x-17, y-17, x+17, y+17), blue)
    paste(im, photo, 811, 193, 13)
    paste(im, photo, 868+16*sin(a), 210-13*sin(a), -10-6*sin(a))
    sparkle(d, 1023, 133, 30+14*cos(2*a), "white")
    # Decorative audio waveform, not a live recording.
    for j in range(15):
        x = 1225+j*25
        h = 12+(28+68*sin(pi*j/14))*(.5+.5*sin(3*a+j*1.7))
        d.rounded_rectangle((x-8, 205-h, x+8, 205+h), 8, blue if j%3 else ink)
    wiggle = max(0, sin(2*a))
    paste(im, phone, 1950, 200, 12*wiggle*sin(12*a))
    for r in [40, 70, 100]:
        radius = r+wiggle*11
        d.arc((1962-radius, 184-radius, 1962+radius, 184+radius), 273, 357, blue, 11)
    return im.resize((1120, 262), Image.Resampling.LANCZOS)


def route(t):
    return 565+1390*t+107*sin(2*pi*t), 143-35*sin(4*pi*t)-63*t


def footer(t):
    im = paper(2240, 306, "#dfebff", "#b6c6e9")
    d = ImageDraw.Draw(im)
    d.text((75, 151), "See you nearby!", ink, font(81, True), anchor="lm")
    for i in range(0, 120, 2):
        d.line([route(i/120), route((i+1)/120)], blue, 5)
    for x, y in [(524, 80), (1107, 198), (1644, 64), (2090, 173)]:
        sparkle(d, x, y, 23+12*cos(4*pi*t+x), coral if x%2 else blue)
    plane = Image.new("RGBA", (219, 176))
    p = ImageDraw.Draw(plane)
    path = [(13, 47), (206, 12), (122, 158), (85, 113), (52, 136), (59, 90)]
    p.line(path+[path[0]], "white", 21, joint="curve")
    p.polygon(path, "#ff7454")
    p.polygon([path[0], path[1], path[5]], yellow)
    p.polygon([path[1], path[3], path[4], path[5]], cream)
    p.line(path+[path[0]], ink, 6, joint="curve")
    p.line([path[5], path[1], path[3]], ink, 5)
    progress = min(1, t/.9)
    scale = min(1, progress*12, (1-progress)*12)
    if scale > .02:
        x, y = route(progress)
        paste(im, plane.resize((int(219*scale), int(176*scale))), x, y+16, -19+13*cos(4*pi*progress))
    return im.resize((1120, 153), Image.Resampling.LANCZOS)


if __name__ == "__main__":
    animate("cover", header, 60, 80)
    animate("features", features, 48, 80)
    animate("flight", footer, 64, 70)
