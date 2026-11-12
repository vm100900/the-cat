#!/usr/bin/env python3
"""Draws a 1280x720 gallery banner for The Cat as pixel art (original artwork, not a game screenshot).
Uses the Canvas class from make_logo.py. Usage: python3 make_gallery.py [output_dir]"""
import os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_logo import Canvas, lerp, sparkle, rgba

W, H = 320, 180
FONT = {
 'T': ["11111","00100","00100","00100","00100"], 'H': ["10001","10001","11111","10001","10001"],
 'E': ["11111","10000","11110","10000","11111"], 'C': ["01111","10000","10000","10000","01111"],
 'A': ["01110","10001","11111","10001","10001"], 'S': ["01111","10000","01110","00001","11110"],
 'K': ["10001","10010","11100","10010","10001"], 'Y': ["10001","01010","00100","00100","00100"],
 'B': ["11110","10001","11110","10001","11110"], 'L': ["10000","10000","10000","10000","11111"],
 'O': ["01110","10001","10001","10001","01110"], 'U': ["10001","10001","10001","10001","01110"],
 'R': ["11110","10001","11110","10010","10001"], 'V': ["10001","10001","10001","01010","00100"],
 'I': ["11111","00100","00100","00100","11111"], ' ': ["00000"]*5,
}

def text(cv, s, x, y, c, shadow=None, k=1):
    for ch in s:
        g = FONT[ch]
        for r, row in enumerate(g):
            for q, b in enumerate(row):
                if b == '1':
                    for dy in range(k):
                        for dx in range(k):
                            if shadow: cv.set(x + q*k + dx + k, y + r*k + dy + k, shadow)
        for r, row in enumerate(g):
            for q, b in enumerate(row):
                if b == '1':
                    for dy in range(k):
                        for dx in range(k):
                            cv.set(x + q*k + dx, y + r*k + dy, c)
        x += (len(g[0]) + 1) * k

def width(s, k=1): return sum((len(FONT[c][0]) + 1) * k for c in s) - k

def draw():
    rnd = random.Random(11)
    cv = Canvas(W, H)
    top, bottom = (10, 12, 34), (86, 44, 110)
    for y in range(H):
        row = lerp(top, bottom, y / (H - 1))
        for x in range(W): cv.set(x, y, rgba(*row))
    for _ in range(90):
        x, y = rnd.randrange(W), rnd.randrange(0, 110)
        b = rnd.choice((190, 225, 255)); cv.set(x, y, rgba(b, b, 255))
    moon = rgba(252, 240, 196)
    cv.ellipse(268, 34, 15, 15, moon)
    for y in range(0, 70):
        for x in range(240, 320):
            if ((x - 275) / 13.5) ** 2 + ((y - 30) / 13.5) ** 2 <= 1.0:
                cv.set(x, y, rgba(*lerp(top, bottom, y / (H - 1))))

    # floating island
    grass, grass_hi, grass_lo = rgba(86, 168, 64), rgba(128, 206, 92), rgba(58, 124, 48)
    da, db, dc = rgba(124, 88, 58), rgba(98, 68, 46), rgba(146, 106, 72)
    gy = 122
    widths = [200,198,196,192,188,182,176,168,158,146,132,116,98,80,60,40,22,10]
    for i, w in enumerate(widths):
        for x in range(160 - w // 2, 160 + w // 2):
            cv.set(x, gy + 3 + i, rnd.choice((da, da, db, dc)))
    for x in range(60, 260):
        cv.set(x, gy, grass_hi if (x * 7) % 5 else grass)
        cv.set(x, gy + 1, grass)
        cv.set(x, gy + 2, grass_lo)
        if x % 3 == 0: cv.set(x, gy + 3, grass_lo)

    # spruce tree (left)
    trunk = rgba(84, 58, 36)
    cv.rect(88, gy - 24, 90, gy - 1, trunk)
    leaf, leaf_hi = rgba(30, 84, 52), rgba(48, 116, 70)
    for i, w in enumerate([5, 9, 13, 17, 21, 15, 19, 23]):
        y = gy - 62 + i * 5
        for dy in range(5):
            for x in range(89 - w // 2, 90 + w // 2 + 1):
                cv.set(x, y + dy, leaf_hi if (x + y + dy) % 7 == 0 else leaf)
    cv.rect(89, gy - 66, 89, gy - 63, leaf_hi)

    # chest
    cv.rect(112, gy - 9, 126, gy - 1, rgba(150, 100, 48)); cv.rect(112, gy - 9, 126, gy - 7, rgba(176, 124, 64))
    cv.rect(118, gy - 7, 120, gy - 5, rgba(220, 200, 90))

    # dog pen: dark dirt block box with a sleeping dog
    pen_a, pen_b = rgba(70, 48, 34), rgba(88, 60, 42)
    for y in range(gy - 24, gy):
        for x in range(200, 236):
            cv.set(x, y, rnd.choice((pen_a, pen_a, pen_b)))
    cv.rect(206, gy - 18, 230, gy - 4, rgba(28, 20, 16))
    dog = rgba(130, 96, 70); dog_lo = rgba(98, 70, 50)
    cv.ellipse(218, gy - 9, 9, 5, dog); cv.ellipse(228, gy - 9, 4, 3.5, dog_lo)
    cv.rect(209, gy - 10, 212, gy - 7, dog_lo)
    cv.set(226, gy - 10, rgba(255, 70, 60)); cv.set(229, gy - 10, rgba(255, 70, 60))
    for (zx, zy, s) in ((232, gy - 30, 3), (238, gy - 38, 4), (246, gy - 48, 5)):
        zc = rgba(240, 240, 255)
        for i in range(s): cv.set(zx + i, zy, zc); cv.set(zx + s - 1 - i, zy + i, zc); cv.set(zx + i, zy + s - 1, zc)

    # the cat, sitting in the middle, gold collar, glowing eyes
    fur, fur_hi, fur_lo = rgba(52, 50, 66), rgba(80, 78, 98), rgba(34, 32, 46)
    cx, by = 160, gy - 1
    cv.polygon([(cx-22, by), (cx-26, by-12), (cx-27, by-26), (cx-22, by-30), (cx-19, by-26), (cx-22, by-18), (cx-18, by-6)], fur)
    cv.ellipse(cx, by - 18, 18, 19, fur); cv.ellipse(cx, by - 12, 12, 13, fur_hi); cv.ellipse(cx - 12, by - 10, 7, 10, fur_lo)
    cv.rect(cx - 6, by - 14, cx - 2, by, fur_hi); cv.rect(cx + 3, by - 14, cx + 7, by, fur_hi)
    cv.ellipse(cx, by - 46, 15, 13, fur)
    cv.polygon([(cx-14, by-52), (cx-12, by-68), (cx-3, by-57)], fur); cv.polygon([(cx+3, by-57), (cx+12, by-68), (cx+14, by-52)], fur)
    cv.polygon([(cx-12, by-55), (cx-11, by-63), (cx-6, by-57)], rgba(200, 120, 140)); cv.polygon([(cx+6, by-57), (cx+11, by-63), (cx+12, by-55)], rgba(200, 120, 140))
    for ex in (cx - 9, cx + 4):
        cv.rect(ex, by - 49, ex + 4, by - 45, rgba(255, 214, 64)); cv.rect(ex + 1, by - 49, ex + 1, by - 48, rgba(255, 246, 180)); cv.rect(ex + 2, by - 48, ex + 2, by - 46, rgba(50, 36, 10))
    cv.set(cx, by - 43, rgba(238, 148, 160))
    gold, gold_lo = rgba(255, 196, 40), rgba(196, 140, 20)
    for x in range(cx - 11, cx + 12):
        cv.set(x, by - 35, gold); cv.set(x, by - 34, gold_lo if x % 3 == 0 else gold)
    cv.rect(cx - 1, by - 33, cx, by - 30, rgba(255, 232, 130))

    for (x, y, s, c) in ((120, 70, 5, rgba(255, 226, 110)), (205, 62, 4, rgba(255, 255, 255)), (96, 40, 3, rgba(255, 255, 255)),
                         (190, 96, 5, rgba(255, 226, 110)), (130, 96, 3, rgba(255, 226, 110)), (60, 80, 4, rgba(255, 226, 110))):
        sparkle(cv, x, y, s, c)

    # title
    t = "THE CAT"; k = 3
    text(cv, t, (W - width(t, k)) // 2, 10, rgba(255, 226, 110), rgba(40, 20, 60), k)
    s = "SKYBLOCK SURVIVAL"
    text(cv, s, (W - width(s)) // 2, 34, rgba(235, 235, 255), rgba(40, 20, 60))
    return cv

if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    os.makedirs(out, exist_ok=True)
    draw().scaled(4).save(os.path.join(out, "gallery-1280x720.png"))
    print("wrote gallery-1280x720.png to", out)
