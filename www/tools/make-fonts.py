#!/usr/bin/env python3
"""Makes the font files of the site (src/fonts/) from the font of the app.

The app's font, IBM Plex Sans KR, is 2.4 MB a weight: far too much for a web page. This cuts each weight down to
the letters the built pages really use, and renames the result, as the font's licence (SIL OFL 1.1, with the
reserved name "Plex") asks of a changed copy.

    npm run fonts                          (builds the pages into dist-test/, then runs this on them)
    python3 tools/make-fonts.py dist-test  (the second half alone)

It needs fontTools and brotli (pip install fonttools brotli). Run it after changing words on a page:
test/fonts.test.mjs fails, and names the letters, when a page uses a letter the files do not have.

What it writes, for each of the four weights:
  relay-sans-<weight>-latin.woff2    Latin letters, figures and signs: for pages in other languages
  relay-sans-<weight>-ko.woff2       everything a page written in Korean uses, in one file
and letters.json, the list of letters in each, which the test reads.

A page that is not in Korean shows no Korean letter: every country's page is written with that country's own
examples (README.md). This stops when one does, instead of making a file for those letters.

The same pages always give the same bytes: nothing here depends on the day or the computer.
"""
import json
import pathlib
import sys
from html.parser import HTMLParser

from fontTools import subset
from fontTools.ttLib import TTFont

HERE = pathlib.Path(__file__).resolve().parent
SOURCE = HERE.parent.parent / 'app' / 'src' / 'main' / 'res' / 'font'
OUT = HERE.parent / 'src' / 'fonts'

WEIGHTS = {400: ('regular', 'Regular'), 500: ('medium', 'Medium'), 600: ('semibold', 'SemiBold'), 700: ('bold', 'Bold')}

# What the Latin file always holds, whether or not a page uses it yet: writing a new English sentence must not
# mean making the fonts again. (The font has few accented letters; a page in French or Portuguese needs
# IBM Plex Sans itself, not this Korean member of the family.)
ALWAYS = (
    list(range(0x20, 0x7F))            # Basic Latin
    + list(range(0xA0, 0x100))         # Latin-1: · × © and the like
    + list(range(0x2010, 0x2028))      # dashes, quotes, bullet, ellipsis
    + [0x2030, 0x2032, 0x2033, 0x20A9, 0x20AC, 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212]
)

# The letters of the Korean files start here (CJK signs, then Hangul); styles/site.css splits at the same place.
KOREAN_FROM, KOREAN_TO = 0x3000, 0xD7FF

# U+2011, the hyphen that does not break a line ("F‑Droid"), has no drawing of its own in the font.
# It is drawn with the plain hyphen.
ALIASES = {0x2011: 0x2D}

NAME_IDS = [0, 1, 2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 13, 14, 16, 17]
DESCRIPTION = ('A part of IBM Plex Sans KR, cut down to the letters the PickyRelay website uses, '
               'and renamed as the SIL Open Font License asks of modified versions.')


class Letters(HTMLParser):
    """Every character a page holds: its text and the values of its attributes (some of those are drawn, too)."""

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.lang = None
        self.found = set()

    def handle_starttag(self, tag, attrs):
        for name, value in attrs:
            if tag == 'html' and name == 'lang':
                self.lang = value
            if value:
                self.found.update(value)

    def handle_data(self, data):
        self.found.update(data)


def read_pages(folder):
    korean, others = set(), set()
    pages = sorted(folder.rglob('*.html'))
    if not pages:
        sys.exit(f'No pages in {folder}. Build them first: npm run fonts')
    for page in pages:
        letters = Letters()
        letters.feed(page.read_text(encoding='utf-8'))
        if letters.lang is None:
            sys.exit(f'{page} does not say which language it is in (<html lang>).')
        (korean if letters.lang.split('-')[0] == 'ko' else others).update(ord(one) for one in letters.found)
    return korean, others


def cut(source, letters, family, style):
    """One weight of the font with only `letters` in it, under the name `family`."""
    options = subset.Options()
    options.hinting = False
    options.notdef_outline = True
    options.name_IDs = NAME_IDS
    options.name_languages = ['*']
    options.recalc_timestamp = False
    font = TTFont(source, recalcTimestamp=False)
    cutter = subset.Subsetter(options)
    cutter.populate(unicodes=sorted(letters))
    cutter.subset(font)
    # the packed format browsers load: without this the file would be a plain TrueType font under a .woff2 name
    font.flavor = 'woff2'

    for table in font['cmap'].tables:
        if table.isUnicode():
            for alias, drawn_as in ALIASES.items():
                if drawn_as in table.cmap:
                    table.cmap[alias] = table.cmap[drawn_as]

    compact = family.replace(' ', '')
    names = font['name']
    for record in list(names.names):
        text = record.toUnicode()
        if record.nameID in (1, 4, 16):
            text = family if record.nameID != 4 or style == 'Regular' else f'{family} {style}'
        elif record.nameID in (2, 17):
            text = style
        elif record.nameID == 3:
            text = f'PickyRelay;{compact}-{style}'
        elif record.nameID == 5:
            text = f'{text}; a part, renamed'
        elif record.nameID == 6:
            text = f'{compact}-{style}'
        names.setName(text, record.nameID, record.platformID, record.platEncID, record.langID)
    names.setName(DESCRIPTION, 10, 3, 1, 0x409)
    if any('Plex' in record.toUnicode() for record in names.names if record.nameID in (1, 2, 3, 4, 6, 16, 17)):
        sys.exit('The reserved name is still in the font. Stopping.')
    return font


def as_text(letters):
    return ''.join(chr(one) for one in sorted(letters))


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    korean_pages, other_pages = read_pages(pathlib.Path(sys.argv[1]))

    sizes, lists = {}, {}
    for weight, (file_name, style) in WEIGHTS.items():
        source = SOURCE / f'ibm_plex_sans_kr_{file_name}.ttf'
        has = set(TTFont(source, lazy=True).getBestCmap()) | set(ALIASES)

        is_korean = lambda one: KOREAN_FROM <= one <= KOREAN_TO
        strays = sorted(one for one in other_pages if is_korean(one))
        if strays:
            sys.exit('A page that is not in Korean shows Korean letters: ' + ''.join(chr(one) for one in strays)
                     + '\nEvery page is written with the examples of its own country (README.md).')
        latin = {one for one in set(ALWAYS) | other_pages | korean_pages if one < KOREAN_FROM and one in has}
        korean = latin | {one for one in korean_pages if is_korean(one) and one in has}
        # letters of a page that the font cannot draw: the browser draws them in another font
        missing = {one for one in other_pages | korean_pages if one >= 0x20 and one not in has}

        for part, letters, family in (('latin', latin, 'Relay Sans'), ('ko', korean, 'Relay Sans KR')):
            font = cut(source, letters, family, style)
            target = OUT / f'relay-sans-{weight}-{part}.woff2'
            font.save(target)
            sizes[target.name] = target.stat().st_size
        lists = {'latin': as_text(latin), 'ko': as_text(korean), 'missing': as_text(missing)}

    (OUT / 'letters.json').write_text(json.dumps(lists, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    for name, size in sizes.items():
        print(f'{size / 1024:7.1f} KB  {name}')
    print(f'{sum(sizes.values()) / 1024:7.1f} KB  in all')
    print(f"Korean letters: {sum(1 for one in lists['ko'] if ord(one) >= KOREAN_FROM)}, all on pages in Korean")
    if lists['missing']:
        print('Not in the font, drawn in another one: ' + ' '.join(f'{one} (U+{ord(one):04X})' for one in lists['missing']))


if __name__ == '__main__':
    main()
