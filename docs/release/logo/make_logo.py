#!/usr/bin/env python3
"""Draws The Cat's logo as 64x64 pixel art and writes PNGs (no third-party libraries).

Original artwork made for this mod; no Mojang textures or assets are used.
Usage: python3 make_logo.py [output_dir]
"""
import math
import os
import random
import struct
import sys
import zlib

W = H = 64


def rgba(r, g, b, a=255):
    return (r, g, b, a)


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x]

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, c)

    def ellipse(self, cx, cy, rx, ry, c):
        for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
            for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0:
                    self.set(x, y, c)

    def polygon(self, pts, c):
        ys = [p[1] for p in pts]
        for y in range(min(ys), max(ys) + 1):
            xs = []
            n = len(pts)
            for i in range(n):
                x1, y1 = pts[i]
                x2, y2 = pts[(i + 1) % n]
                if y1 == y2:
                    continue
                if min(y1, y2) <= y < max(y1, y2):
                    xs.append(x1 + (y - y1) * (x2 - x1) / (y2 - y1))
            xs.sort()
            for i in range(0, len(xs) - 1, 2):
                for x in range(int(math.floor(xs[i])), int(math.ceil(xs[i + 1]))):
                    self.set(x, y, c)

    def scaled(self, k):
        out = Canvas(self.w * k, self.h * k)
        for y in range(self.h):
            for x in range(self.w):
                c = self.px[y][x]
                for dy in range(k):
                    for dx in range(k):
                        out.px[y * k + dy][x * k + dx] = c
        return out

    def save(self, path):
        raw = bytearray()
        for row in self.px:
            raw.append(0)
            for (r, g, b, a) in row:
                raw += bytes((r, g, b, a))

        def chunk(tag, data):
            body = tag + data
            return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

        png = b"\x89PNG\r\n\x1a\n"
        png += chunk(b"IHDR", struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0))
        png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        png += chunk(b"IEND", b"")
        with open(path, "wb") as f:
            f.write(png)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def sparkle(cv, cx, cy, size, c):
    """Four-pointed sparkle."""
    cv.set(cx, cy, c)
    for i in range(1, size + 1):
        for (dx, dy) in ((i, 0), (-i, 0), (0, i), (0, -i)):
            cv.set(cx + dx, cy + dy, c)
    dim = (c[0], c[1], c[2], 150)
    for (dx, dy) in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
        cv.set(cx + dx, cy + dy, dim)


def draw():
    rnd = random.Random(7)
    cv = Canvas(W, H)

    # --- night sky gradient
    top, bottom = (12, 14, 38), (70, 38, 98)
    for y in range(H):
        row = lerp(top, bottom, y / (H - 1))
        for x in range(W):
            cv.set(x, y, rgba(*row))

    # --- stars
    for _ in range(26):
        x, y = rnd.randrange(W), rnd.randrange(0, 38)
        b = rnd.choice((200, 230, 255))
        cv.set(x, y, rgba(b, b, 255 if rnd.random() < 0.5 else 210))

    # --- crescent moon
    moon = rgba(252, 240, 196)
    cv.ellipse(47, 13, 7.5, 7.5, moon)
    for y in range(0, 28):
        for x in range(36, 64):
            if ((x - 50.5) / 6.6) ** 2 + ((y - 11.2) / 6.6) ** 2 <= 1.0:
                t = y / (H - 1)
                cv.set(x, y, rgba(*lerp(top, bottom, t)))

    # --- floating island: grass top, tapering dirt body
    grass, grass_hi, grass_lo = rgba(86, 168, 64), rgba(128, 206, 92), rgba(58, 124, 48)
    dirt_a, dirt_b, dirt_c = rgba(124, 88, 58), rgba(98, 68, 46), rgba(146, 106, 72)
    cy0 = 46
    widths = [42, 41, 40, 38, 36, 34, 32, 29, 26, 22, 18, 13, 8, 4]
    for i, w in enumerate(widths):
        y = cy0 + 1 + i
        x0 = 32 - w // 2
        for x in range(x0, x0 + w):
            c = rnd.choice((dirt_a, dirt_a, dirt_b, dirt_c))
            cv.set(x, y, c)
    # grass layer (two rows) with ragged underside
    for x in range(11, 54):
        edge = min(x - 11, 53 - x)
        if edge < 1 and False:
            continue
        cv.set(x, cy0 - 1, grass_hi if (x * 7) % 5 else grass)
        cv.set(x, cy0, grass)
        cv.set(x, cy0 + 1, grass_lo if x % 3 else grass)
        if x % 4 == 0:
            cv.set(x, cy0 + 2, grass_lo)
    # round off the grass corners
    for (x, y) in ((11, cy0 - 1), (53, cy0 - 1)):
        cv.set(x, y, rgba(*lerp(top, bottom, y / (H - 1))))
    # hanging roots / pebbles
    for (x, y) in ((22, 62), (40, 61), (30, 63)):
        cv.set(x, y, dirt_b)

    # --- the cat (sitting, three-quarter view), standing on the grass
    fur, fur_hi, fur_lo = rgba(52, 50, 66), rgba(78, 76, 96), rgba(34, 32, 46)
    base_y = cy0 - 2  # paws rest on the grass surface

    # tail curling up on the left
    tail = [(20, 43), (19, 41), (18, 38), (18, 35), (19, 33), (21, 32), (22, 34), (21, 36), (22, 39), (23, 42)]
    cv.polygon(tail, fur)
    cv.set(20, 33, fur_hi)

    # body
    cv.ellipse(31, 39, 9, 8.5, fur)
    cv.ellipse(31, 41, 6, 6, fur_hi)
    # haunch shading
    cv.ellipse(25, 41, 4, 5, fur_lo)
    # front legs
    cv.rect(30, 42, 32, base_y, fur_hi)
    cv.rect(34, 42, 36, base_y, fur_hi)
    cv.rect(29, base_y, 33, base_y + 1, fur_hi)
    cv.rect(33, base_y, 37, base_y + 1, fur_hi)
    # hind paw
    cv.rect(23, base_y, 28, base_y + 1, fur)

    # head
    cv.ellipse(33, 26, 8, 7, fur)
    # ears
    cv.polygon([(26, 23), (27, 15), (32, 20)], fur)
    cv.polygon([(34, 20), (39, 15), (40, 23)], fur)
    cv.polygon([(27, 21), (28, 17), (30, 20)], rgba(200, 120, 140))
    cv.polygon([(36, 20), (38, 17), (39, 21)], rgba(200, 120, 140))
    # eyes (glowing gold)
    for ex in (30, 36):
        cv.rect(ex, 25, ex + 1, 26, rgba(255, 214, 64))
        cv.set(ex, 25, rgba(255, 244, 170))
        cv.set(ex + 1, 26, rgba(60, 40, 10))
    # nose and mouth
    cv.set(33, 28, rgba(238, 148, 160))
    cv.set(32, 29, fur_lo)
    cv.set(34, 29, fur_lo)
    # whiskers
    for dy in (0, 1):
        cv.set(26 - dy, 28 + dy, rgba(200, 200, 215, 200))
        cv.set(25 - dy, 28 + dy, rgba(200, 200, 215, 130))
        cv.set(40 + dy, 28 + dy, rgba(200, 200, 215, 200))
        cv.set(41 + dy, 28 + dy, rgba(200, 200, 215, 130))

    # gold collar with a little tag
    gold, gold_hi, gold_lo = rgba(255, 196, 40), rgba(255, 232, 130), rgba(196, 140, 20)
    for x in range(27, 40):
        cv.set(x, 32, gold)
        cv.set(x, 33, gold_lo if x % 3 == 0 else gold)
    cv.rect(33, 34, 34, 35, gold_hi)
    cv.set(33, 34, rgba(255, 255, 210))

    # --- magic sparkles around the cat
    gold_s = rgba(255, 226, 110)
    white_s = rgba(255, 255, 255)
    sparkle(cv, 14, 24, 3, gold_s)
    sparkle(cv, 50, 30, 2, white_s)
    sparkle(cv, 17, 12, 2, white_s)
    sparkle(cv, 54, 40, 3, gold_s)
    sparkle(cv, 58, 22, 1, gold_s)
    sparkle(cv, 8, 38, 2, gold_s)

    return cv


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
    os.makedirs(out, exist_ok=True)
    art = draw()
    art.save(os.path.join(out, "logo-64.png"))
    art.scaled(2).save(os.path.join(out, "icon-128.png"))
    art.scaled(8).save(os.path.join(out, "logo-512.png"))
    print("wrote logo-64.png, icon-128.png, logo-512.png to", out)


if __name__ == "__main__":
    main()
