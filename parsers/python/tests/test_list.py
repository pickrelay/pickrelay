import hashlib
import json
import re
import unittest

import repo
from pickyrelay_parser import RecipeBook
from pickyrelay_parser import _signed as signed

bank = repo.json_of("recipes/kr/bank/recipe.json")
card = repo.json_of("recipes/kr/card/recipe.json")
chat = repo.json_of("recipes/global/messenger/recipe.json")
vectors = repo.json_of("contracts/list/signature-vectors.json")


def list_of(version, entries):
    return {"schema": 1, "version": version, "published": "2026-12-22", "recipes": entries}


def ids(book):
    return [recipe["id"] for recipe in book.recipes]


def file_text(file):
    """The text of a file, the same on every computer (build-logic RecipeListFile does the same)."""
    text = repo.text_of(file)
    if text.startswith("\ufeff"):
        text = text[1:]
    return text.replace("\r\n", "\n").replace("\r", "\n")


def built_list():
    """The recipe list file as the build makes it from recipes/ (contracts/list.md §2).

    Every recipe as it is written, then the examples of the countries (§2-3) in the order of their codes, each as it
    is written. This parser does not read the examples; they are in the file because it is the one file the apps read.
    """
    info = repo.json_of("recipes/list.json")
    texts = [file_text("recipes/" + folder + "/recipe.json").strip(" \t\n") for folder in info["recipes"]]
    inside = "\n" + ",\n".join(texts) + "\n" if texts else ""
    examples = [
        '"%s":%s' % (folder.upper(), file_text("recipes/" + folder + "/example.json").strip(" \t\n"))
        for folder in sorted(info.get("examples", []))
    ]
    after = ',"examples":{\n' + ",\n".join(examples) + "\n}" if examples else ""
    return '{"schema":1,"version":%d,"published":"%s","recipes":[%s]%s}\n' % (info["version"], info["published"], inside, after)


class ListTest(unittest.TestCase):
    def test_the_list_that_comes_with_the_package_is_the_one_of_recipes(self):
        packaged = repo.text_of("parsers/python/src/pickyrelay_parser/recipe-list.json")
        self.assertTrue(
            packaged == built_list(),
            "parsers/python/src/pickyrelay_parser/recipe-list.json is not what recipes/ gives now. "
            "Make it again: ./gradlew :app:parserRecipeLists",
        )
        book = RecipeBook.bundled()
        info = repo.json_of("recipes/list.json")
        self.assertEqual(book.version, info["version"])
        self.assertEqual(book.published, info["published"])
        self.assertEqual(len(book.recipes), len(info["recipes"]), "every recipe of the list is one this parser reads")
        self.assertIs(RecipeBook.bundled(), book, "read once")

    def test_the_package_names_both_its_licences_apache_for_the_code_and_cc0_for_the_recipe_list_inside_it(self):
        # tomllib came with Python 3.11; the package runs from 3.9, so the line is read as text.
        declared = re.search(r'^license = "([^"]+)"$', repo.text_of("parsers/python/pyproject.toml"), re.MULTILINE)
        self.assertIsNotNone(declared)
        self.assertEqual(declared.group(1), "Apache-2.0 AND CC0-1.0")
        self.assertEqual(repo.json_of("parsers/js/package.json")["license"], "(Apache-2.0 AND CC0-1.0)", "the JavaScript package says the same")
        # Every rule of the list is CC0-1.0 today (recipes/README.md). A rule taken from another project comes under
        # the licence of that project: then both packages have to name that licence and carry what it asks for
        # (a copyright line, the text of the licence). This is where that is noticed.
        rules = 0
        listed = json.loads(repo.text_of("parsers/python/src/pickyrelay_parser/recipe-list.json"))
        for recipe in listed["recipes"]:
            for rule in recipe["parse"]:
                rules += 1
                self.assertEqual(rule["license"], "CC0-1.0", recipe["id"] + " / " + rule["id"])
        self.assertGreaterEqual(rules, 8, "the rules of the bank recipe are in the list")

    def test_the_texts_of_both_licences_come_with_the_package_letter_for_letter(self):
        # CC0 1.0 Universal as Creative Commons publishes it (creativecommons.org/publicdomain/zero/1.0/legalcode.txt,
        # taken 2026-12-23). The text of a licence is never edited: not a word, not a line break.
        cc0 = repo.bytes_of("recipes/LICENSE")
        self.assertEqual(len(cc0), 7048)
        self.assertEqual(
            hashlib.sha256(cc0).hexdigest(),
            "a2010f343487d3f7618affe54f789f5487602331c0a8d03f49e9a7c547cf0499",
            "recipes/LICENSE is not the text Creative Commons publishes",
        )
        self.assertEqual(repo.bytes_of("parsers/python/LICENSE-CC0"), cc0)
        self.assertEqual(repo.bytes_of("parsers/python/LICENSE"), repo.bytes_of("LICENSE"))
        self.assertIn(
            'license-files = ["LICENSE", "LICENSE-CC0"]',
            repo.text_of("parsers/python/pyproject.toml").splitlines(),
            "both texts go into the package",
        )

    def test_downloaded_files_are_taken_or_refused_as_the_contract_says(self):
        self.assertGreaterEqual(len(vectors["vectors"]), 17)
        taken = 0
        for vector in vectors["vectors"]:
            keys = [vectors["publicKeys"][name] for name in vector["keys"]]
            as_bytes = vector["file"].encode("utf-8")
            for file in (vector["file"], as_bytes, bytearray(as_bytes), memoryview(as_bytes)):
                listed = signed.open_signed(file, keys)
                self.assertEqual(listed is not None, vector["accept"], vector["name"])
                if listed is not None:
                    self.assertEqual(listed.decode("utf-8"), vector["list"], vector["name"])
            if vector["accept"]:
                taken += 1
                self.assertEqual(RecipeBook.from_signed_list(vector["file"], keys).version, json.loads(vector["list"])["version"], vector["name"])
            else:
                with self.assertRaisesRegex(ValueError, "not taken", msg=vector["name"]):
                    RecipeBook.from_signed_list(vector["file"], keys)
        self.assertGreaterEqual(taken, 5)

    def test_without_the_maintainers_keys_nothing_downloaded_is_taken(self):
        vector = [v for v in vectors["vectors"] if v["accept"]][0]
        keys = [vectors["publicKeys"][name] for name in vector["keys"]]
        self.assertIsNotNone(signed.open_signed(vector["file"], keys))
        for none in ([], None, "", keys[0], ["not a key"], [""], [5], [keys[0][:-4]]):
            self.assertIsNone(signed.open_signed(vector["file"], none), repr(none))
        # A key line may have blanks around it, as a file has.
        self.assertIsNotNone(signed.open_signed(vector["file"], [" " + keys[0] + "\n"]))
        for not_file in (None, 5, {}, []):
            self.assertIsNone(signed.open_signed(not_file, keys))
        self.assertIsNone(signed.open_signed(b" " * (signed.MAX_BYTES + 1), keys), "a file bigger than 2 MiB")

    def test_a_list_is_read_from_text_bytes_or_what_json_loads_made_of_it(self):
        listed = list_of(7, [bank, card, chat])
        text = json.dumps(listed, ensure_ascii=False)
        for given in (listed, text, text.encode("utf-8"), bytearray(text.encode("utf-8"))):
            book = RecipeBook.from_list(given)
            self.assertEqual(book.version, 7)
            self.assertEqual(book.published, "2026-12-22")
            self.assertEqual(
                book.recipes,
                [
                    {"id": "kr.bank.transactions", "version": bank["version"]},
                    {"id": "kr.card.payments", "version": card["version"]},
                    {"id": "global.messenger.chat", "version": chat["version"]},
                ],
            )
        self.assertEqual(ids(RecipeBook.from_list(list_of(1, [chat, bank]))), ["global.messenger.chat", "kr.bank.transactions"], "the order is the order of the list")
        self.assertEqual(ids(RecipeBook.from_list(list_of(1, []))), [])

    def test_what_is_not_a_recipe_list_is_refused(self):
        good = list_of(1, [bank])

        def but(**changes):
            listed = dict(good)
            for key, value in changes.items():
                if value is ...:
                    del listed[key]
                else:
                    listed[key] = value
            return listed

        bad = {
            "not JSON": "{",
            "JSON with a number that is not one": '{"schema":1,"version":NaN,"published":"2026-12-22","recipes":[]}',
            "a list of recipes without the list around it": [bank],
            "a recipe": bank,
            "another shape": but(schema=2),
            "no shape": but(schema=...),
            "a shape written as a text": but(schema="1"),
            "a shape written with a dot": but(schema=1.0),
            "a shape that is true": but(schema=True),
            "version 0": but(version=0),
            "a version written as a text": but(version="1"),
            "a version that is no whole number": but(version=1.5),
            "a version written with a dot": but(version=1.0),
            "a version too big for the app": but(version=2147483648),
            "no day": but(published=...),
            "a day that is no day": but(published="2026-02-30"),
            "a day written another way": but(published="22.12.2026"),
            "a day of the year 0": but(published="0000-01-01"),
            "a day with a sign": but(published="-2026-12-22"),
            "a day of a year with five digits": but(published="+12026-12-22"),
            "a day with a time": but(published="2026-12-22T00:00:00"),
            "a day written as a number": but(published=20261222),
            "recipes by path": but(recipes="kr/bank"),
            "nothing": None,
            "a number": 5,
        }
        for why, listed in bad.items():
            with self.assertRaises(ValueError, msg=why):
                RecipeBook.from_list(listed)
        # The first day there is, and a day of a leap year.
        for published in ("0001-01-01", "2028-02-29", "9999-12-31"):
            self.assertEqual(RecipeBook.from_list(but(published=published)).published, published)

    def test_a_recipe_this_parser_cannot_read_is_left_out_and_the_others_go_on_working(self):
        new_shape = dict(bank, schema=2, version=9)
        broken = dict(card, sources={})
        book = RecipeBook.from_list(list_of(2, [new_shape, broken, chat, "kr/bank", None, {"id": "Not An Id", "schema": 1}, {"id": "kr.x.y"}]))
        self.assertEqual(ids(book), ["global.messenger.chat"])

    def test_of_several_shapes_the_parser_takes_the_highest_it_reads(self):
        """A list may carry one recipe once for every shape, so that older readers keep a copy they can read."""
        for_later_readers = dict(bank, schema=2, version=9)
        for_this_reader = dict(bank, version=8)
        for entries in ([for_later_readers, for_this_reader, card], [for_this_reader, for_later_readers, card]):
            book = RecipeBook.from_list(list_of(2, entries))
            self.assertEqual(book.recipes, [{"id": "kr.bank.transactions", "version": 8}, {"id": "kr.card.payments", "version": card["version"]}])


if __name__ == "__main__":
    unittest.main()
