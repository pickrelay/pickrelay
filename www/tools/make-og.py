#!/usr/bin/env python3
"""Makes the pictures a shared link shows (public/og.png and one for each country page): 1200 × 630.

A link to a page, pasted into a chat or a post, is shown with this picture. It is drawn in the look of the pages:
the name, the title of the first screen, and the app's icon drawn large, with the one line that leaves.

    npm run og                   (or: python3 tools/make-og.py)

It needs Pillow (pip install pillow) and Node, which tells it the words (tools/og-words.mjs reads them from the
pages). Run it after changing a title or adding a page; test/pages.test.mjs only checks that every page has its
picture and that the picture has the right size.

The picture is drawn at twice the size and made smaller, so that its edges are smooth, with the font of the app.
"""
import json
import pathlib
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

HERE = pathlib.Path(__file__).resolve().parent
FONTS = HERE.parent.parent / 'app' / 'src' / 'main' / 'res' / 'font'
OUT = HERE.parent / 'public'

WIDTH, HEIGHT = 1200, 630
TWICE = 2                      # everything is drawn this many times larger, then made smaller

INK = '#17181a'
BAR = '#dcdcd6'
BLUE = '#1546d6'
WHITE = '#ffffff'

SIDE = 80                      # the space at the left
TITLE_TOP, TITLE_SIZE, TITLE_LINE = 164, 84, 1.15
TITLE_TRACKING = -0.03         # the titles of the pages are set this much tighter (styles/site.css, .h1)
LINES = (SIDE, 396, 620, 190)  # the icon drawn large: left, top, width, height (styles/site.css, .lines)


def px(value):
    return round(value * TWICE)


def font(weight, size):
    # the plain layout, so that the picture does not depend on what else is installed on the computer
    return ImageFont.truetype(str(FONTS / f'ibm_plex_sans_kr_{weight}.ttf'), px(size), layout_engine=ImageFont.Layout.BASIC)


def width_of(text, face, tracking=0.0):
    return sum(face.getlength(letter) for letter in text) + tracking * face.size * max(len(text) - 1, 0)


def write(draw, at, text, face, fill, tracking=0.0):
    """Text with its letters set closer or wider than the font has them; `at` is the left end of the baseline."""
    x, y = at
    for letter in text:
        draw.text((x, y), letter, font=face, fill=fill, anchor='ls')
        x += face.getlength(letter) + tracking * face.size


def mark(size):
    """The app icon (brands/default/icon/, the same drawing as components/Mark.astro), `size` wide."""
    unit = size * TWICE / 72
    icon = Image.new('RGB', (px(size), px(size)), BLUE)
    draw = ImageDraw.Draw(icon)

    def pill(left, top, right, fill):
        box = [(left - 18) * unit, (top - 18) * unit, (right - 18) * unit, (top + 12 - 18) * unit]
        draw.rounded_rectangle(box, radius=6 * unit, fill=fill)

    pill(29.5, 30, 66, '#7794e7')
    pill(29.5, 66, 59, '#7794e7')
    pill(29.5, 48, 62, '#0e33a6')
    pill(46, 48, 120, WHITE)       # the line that leaves runs out of the icon
    corners = Image.new('L', icon.size, 0)
    ImageDraw.Draw(corners).rounded_rectangle([0, 0, icon.size[0] - 1, icon.size[1] - 1], radius=px(size * 8 / 30), fill=255)
    return icon, corners


def draw_one(words):
    picture = Image.new('RGB', (px(WIDTH), px(HEIGHT)), WHITE)
    draw = ImageDraw.Draw(picture)

    # the name
    icon, corners = mark(48)
    picture.paste(icon, (px(SIDE), px(64)), corners)
    write(draw, (px(SIDE + 48 + 14), px(64 + 35)), words['name'], font('bold', 30), INK, -0.01)

    # the title, as large as fits
    size = TITLE_SIZE
    while max(width_of(line, font('bold', size), TITLE_TRACKING) for line in words['title']) > px(WIDTH - 2 * SIDE):
        size -= 2
    face = font('bold', size)
    for index, line in enumerate(words['title']):
        baseline = TITLE_TOP + size * 0.86 + index * size * TITLE_LINE
        write(draw, (px(SIDE), px(baseline)), line, face, INK, TITLE_TRACKING)

    # the icon drawn large: three alerts stay, one leaves and runs out of the picture
    left, top, wide, high = LINES
    radius = px(16)
    for at, share in ((0, 0.5), (0.364, 0.315), (0.727, 0.45)):
        box = [px(left), px(top + at * high), px(left + share * wide), px(top + (at + 0.273) * high)]
        draw.rounded_rectangle(box, radius=radius, fill=BAR)
    out = [px(left + 0.45 * wide), px(top + 0.345 * high), px(WIDTH) + radius, px(top + (0.345 + 0.309) * high)]
    draw.rounded_rectangle(out, radius=radius, fill=BLUE)
    middle = (out[1] + out[3]) / 2
    flow = font('semibold', 26)
    draw.text((out[0] + px(26), middle), words['flow'], font=flow, fill=WHITE, anchor='lm')

    return picture.resize((WIDTH, HEIGHT), Image.LANCZOS)


def main():
    asked = subprocess.run(['node', str(HERE / 'og-words.mjs')], capture_output=True, text=True, encoding='utf-8')
    if asked.returncode != 0:
        sys.exit(f'Could not read the words of the pages:\n{asked.stderr}')
    for words in json.loads(asked.stdout):
        target = OUT / words['file']
        draw_one(words).save(target, optimize=True)
        print(f'{target.stat().st_size / 1024:6.1f} KB  {target.name}')


if __name__ == '__main__':
    main()
