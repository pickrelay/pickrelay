import unittest

import repo
from pickyrelay_parser import RecipeBook
from pickyrelay_parser import _recipes as recipes
from pickyrelay_parser._regex import Pattern, PatternError

folders = repo.recipe_folders()
bank = repo.json_of("recipes/kr/bank/recipe.json")

TEXT = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
SENT = {"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": "2026-12-03T09:12:41+09:00"}


def list_of(*entries):
    """A list with these recipes and nothing else, as the app builds one."""
    return {"schema": 1, "version": 1, "published": "2026-12-22", "recipes": list(entries)}


def why_not(recipe):
    """What to tell the one who wrote a recipe this parser does not read. Most often it is a pattern with something
    recipes may not use: each such rule is named with the reason and the place."""
    refused = []
    rules = recipe.get("parse") if isinstance(recipe, dict) else None
    for rule in rules if isinstance(rules, list) else []:
        if not isinstance(rule, dict) or not isinstance(rule.get("pattern"), str):
            continue
        try:
            Pattern(rule["pattern"])
        except PatternError as e:
            refused.append("rule %s: %s" % (rule.get("id"), e))
    if not refused:
        return "the parser does not read this recipe: contracts/recipe/reading.md §9 lists what a recipe must keep to"
    return "; ".join(refused) + " (contracts/recipe/reading.md §5-1 lists what a pattern may use)"


def changed(change):
    """The bank recipe with one thing changed."""
    recipe = repo.copy(bank)
    change(recipe)
    return recipe


def rule(change):
    return changed(lambda r: change(r["parse"][0]))


def sms(change):
    return changed(lambda r: change(r["sources"]["sms"][0]))


def push(change):
    return changed(lambda r: change(r["sources"]["push"][0]))


def put(key, value):
    """A change that sets one key."""
    return lambda part: part.__setitem__(key, value)


def drop(key):
    """A change that takes one key out."""
    return lambda part: part.__delitem__(key)


def first_row(key, value):
    return changed(lambda r: r["institutions"][0].__setitem__(key, value))


def twice(listed):
    return listed + [repo.copy(listed[0])]


class RecipesTest(unittest.TestCase):
    def read_as_written(self, where, recipe, tests):
        """Reads every text of a tests file (contracts/recipe-tests) with `recipe` and holds the result to what the
        file says."""
        book = RecipeBook.from_list(list_of(recipe))
        read = 0
        for t in tests:
            got = book.read(recipe["id"], t)
            self.assertEqual(got.read, t["expect"]["read"], "%s: %s" % (where, t["name"]))
            self.assertEqual(got.parsed, t["expect"].get("parsed"), "%s: %s" % (where, t["name"]))
            read += 1
        return read

    def test_the_parser_reads_every_recipe_of_the_repository(self):
        self.assertGreaterEqual(len(folders), 3)
        for folder in folders:
            recipe = repo.json_of(folder + "/recipe.json")
            if recipes.load(recipe) is None:
                self.fail("%s: %s" % (folder, why_not(recipe)))

    def test_a_recipe_that_is_not_read_is_told_why(self):
        why = why_not({
            "parse": [
                {"id": "fine", "pattern": "입금([0-9,]+)원"},
                {"id": "named", "pattern": "입금(?P<amount>[0-9,]+)원"},
                {"id": "open", "pattern": "입금([0-9,]+원"},
            ],
        })
        self.assertTrue("rule named: " in why and "(at character 4)" in why and "rule open: " in why, why)
        self.assertTrue("rule fine" not in why and "§5-1" in why, why)
        self.assertIn("§9", why_not({"parse": []}))

    def test_every_test_text_reads_as_written(self):
        read = 0
        for folder in folders:
            read += self.read_as_written(folder, repo.json_of(folder + "/recipe.json"), repo.json_of(folder + "/tests.json")["tests"])
        self.assertGreaterEqual(read, 130, "only %d texts were read" % read)

    def test_the_examples_of_the_contract_read_as_written(self):
        by_id = {}
        for file in repo.json_files("contracts/recipe/examples/valid"):
            recipe = repo.json_of(file)
            if recipes.load(recipe) is not None:
                by_id[recipe["id"]] = recipe
        files = repo.json_files("contracts/recipe-tests/examples/valid")
        self.assertGreater(len(files), 0)
        for file in files:
            tests = repo.json_of(file)
            self.assertIn(tests["recipe"], by_id, file)
            self.assertGreater(self.read_as_written(file, by_id[tests["recipe"]], tests["tests"]), 0)

    def test_the_bank_recipe_as_it_is(self):
        loaded = recipes.load(bank)
        self.assertEqual(loaded.id, "kr.bank.transactions")
        self.assertEqual(loaded.institution_code("nh-local"), "nh", "a second row carries the name of the first")
        self.assertEqual(loaded.institution_code("kb"), "kb")
        self.assertIs(loaded.recipe, bank, "the recipe is kept as it was written")

    def test_a_field_this_parser_does_not_know_is_left_alone(self):
        self.assertIsNotNone(recipes.load(changed(put("somethingNew", "a later parser reads this"))))
        self.assertIsNotNone(recipes.load(rule(put("somethingNew", 3))))
        self.assertIsNotNone(recipes.load(sms(put("somethingNew", None))))
        # A recipe has no place to say where to send. A field that tries is just a field the parser does not know.
        self.assertIsNotNone(recipes.load(changed(put("sendTo", "https://example.com/collect"))))

    def test_another_shape_is_skipped(self):
        self.assertIsNone(recipes.load(changed(put("schema", 2))))
        self.assertIsNone(recipes.load(changed(put("schema", "1"))))
        self.assertIsNone(recipes.load(changed(put("schema", 1.0))))
        self.assertIsNone(recipes.load(changed(put("schema", True))))
        self.assertIsNone(recipes.load(changed(drop("schema"))))
        for not_recipe in ([], "recipe", 1, None, True):
            self.assertIsNone(recipes.load(not_recipe))

    def test_what_does_not_hang_together_is_skipped(self):
        bad = {
            "no id": changed(drop("id")),
            "an id with capitals": changed(put("id", "KR.bank")),
            "an id with a line break": changed(put("id", "kr.bank\n")),
            "version 0": changed(put("version", 0)),
            "a version that is a text": changed(put("version", "1")),
            "a version that is no whole number": changed(put("version", 1.5)),
            "a version written with a dot": changed(put("version", 1.0)),
            "a version that is true": changed(put("version", True)),
            "a version too big for the app": changed(put("version", 2147483648)),
            "no English name": changed(put("name", {"ko": "은행"})),
            "an English name of blanks": changed(lambda r: r["name"].__setitem__("en", " \u3000")),
            "a name that is no text": changed(lambda r: r["name"].__setitem__("ko", 3)),
            "a country that is no code": changed(put("country", ["Korea"])),
            "countries that are no list": changed(put("country", "KR")),
            "no category": changed(drop("category")),
            "a readiness nobody knows": changed(put("readiness", "perfect")),
            "a readiness that is a list": changed(put("readiness", ["parsed"])),
            "an output this parser does not make": changed(put("output", "message.v1")),
            "an output nobody knows": changed(put("output", "order.v9")),
            "details promised, original only": changed(put("output", "raw.v1")),
            "no rules for a recipe that reads details": changed(put("parse", [])),
            "no rules field": changed(drop("parse")),
            "no sources": changed(put("sources", {})),
            "sources that are no lists": changed(lambda r: r["sources"].__setitem__("sms", None)),
            "rows that are no list": changed(put("institutions", None)),
            "a time zone that does not exist": changed(put("timeZone", "Mars/Olympus")),
            "a time zone in small letters": changed(put("timeZone", "asia/seoul")),
            "a second name of a time zone in small letters": changed(put("timeZone", "Asia/kolkata")),
            "a time zone written as an offset": changed(put("timeZone", "UTC+9")),
            "a short name of a time zone": changed(put("timeZone", "JST")),
            "a time zone outside the continents and oceans": changed(put("timeZone", "Etc/GMT+9")),
            "times read without a zone": changed(drop("timeZone")),
            "one sign for thousands and decimals": changed(put("numberFormat", {"group": ",", "decimal": ","})),
            "a sign of two characters": changed(put("numberFormat", {"group": ",,", "decimal": None})),
            "a number format without its decimal sign": changed(put("numberFormat", {"group": ","})),
            "a sender named by a signature in the text": sms(put("senderMatch", "prefixTag")),
            "a way of naming senders nobody knows": sms(put("senderMatch", "guess")),
            "a sender of blanks": sms(put("from", "  ")),
            "a source without where it is known from": sms(drop("basis")),
            "a source of a row that is not there": sms(put("institution", "shinhan")),
            "a source of no row": push(drop("institution")),
            "a source with a readiness nobody knows": sms(put("readiness", "perfect")),
            "a filter that is a word": sms(put("filter", "입금")),
            "a filter whose words are no list": sms(put("filter", {"include": "입금"})),
            "an app name that is no package": push(put("app", "NH Bank")),
            "an app without the title field": push(drop("title")),
            "an app whose title is a number": push(put("title", 5)),
            "a row twice": changed(lambda r: r.__setitem__("institutions", twice(r["institutions"]))),
            "a row whose id is no id": first_row("id", "NH"),
            "a row that is the same as itself": first_row("sameAs", "nh"),
            "a row that is the same as a row that is not there": first_row("sameAs", "shinhan"),
            "a row that is the same as a row that is the same as another": changed(
                lambda r: [row for row in r["institutions"] if row["id"] == "nh"][0].__setitem__("sameAs", "nh-local")
            ),
            "a rule id twice": changed(lambda r: r.__setitem__("parse", twice(r["parse"]))),
            "a rule without the words it must not take": rule(drop("reject")),
            "a rule whose words are no texts": rule(put("reject", [1])),
            "a rule for no channel": rule(put("via", [])),
            "a rule for a channel nobody knows": rule(put("via", ["fax"])),
            "a rule of a row that is not there": rule(put("institution", "shinhan")),
            "a rule that only passes texts on": rule(put("readiness", "raw")),
            "a rule version that is a text": rule(put("version", "1")),
            "a rule version written with a dot": rule(put("version", 1.0)),
            "a rule without a pattern": rule(drop("pattern")),
            "look-ahead": rule(put("pattern", "^(?=농협)농협 입금 ?([0-9,]+)원 ([0-9]{2})/([0-9]{2}) ([0-9]{2}):([0-9]{2}) ([0-9*-]+) (.+?) 잔액([0-9,*]+)원$")),
            "a back-reference": rule(put("pattern", "^(a)\\1(b)(c)(d)(e)(f)(g)(h)$")),
            "a pattern that does not close": rule(put("pattern", "^(농협")),
            "a pattern longer than allowed": rule(put("pattern", "(a)(b)(c)(d)(e)(f)(g)(h)" + "x" * 500)),
            "a pattern that grows huge": rule(put("pattern", "(a)(b)(c)(d)(e)(f)(g)((?:x{1000}){1000})")),
            "a pattern that repeats what can be empty": rule(put("pattern", "(a)(b)(c)(d)(e)(f)(g)((?:h*)*)")),
            "a pattern with a named group": rule(put("pattern", "(?P<a>a)(b)(c)(d)(e)(f)(g)(h)")),
            "a pattern that repeats a piece no times": rule(put("pattern", "(a)(b)(c)(d)(e)(f)(g)(h)x{0}")),
            "a group the pattern does not have": rule(lambda x: x["fields"].__setitem__("balance", 9)),
            "group 0": rule(lambda x: x["fields"].__setitem__("balance", 0)),
            "a group named by a text": rule(lambda x: x["fields"].__setitem__("balance", "8")),
            "a group written with a dot": rule(lambda x: x["fields"].__setitem__("balance", 8.0)),
            "no fields": rule(put("fields", {})),
            "no amount": rule(lambda x: x["fields"].__delitem__("amount")),
            "a time without its hour": rule(lambda x: x["fields"].__delitem__("hour")),
            "a field the engine fills in": rule(lambda x: x["fields"].__setitem__("dedupeKey", 8)),
            "the institution read from the text": rule(lambda x: x["fields"].__setitem__("institution", 8)),
            "the direction read from the text": rule(lambda x: x["fields"].__setitem__("direction", 8)),
            "a field name that is no name": rule(lambda x: x["fields"].__setitem__("Account Mask", 6)),
            "no direction": rule(lambda x: x["set"].__delitem__("direction")),
            "a direction nobody knows": rule(lambda x: x["set"].__setitem__("direction", "sideways")),
            "no currency": rule(lambda x: x["set"].__delitem__("currency")),
            "a currency that is no code": rule(lambda x: x["set"].__setitem__("currency", "won")),
            "the amount set, not read": rule(lambda x: x["set"].__setitem__("amount", "1000")),
            "a field both read and set": rule(lambda x: x["set"].__setitem__("counterparty", "김철수")),
            "a field set to a number": rule(lambda x: x["set"].__setitem__("channel", 5)),
            "nothing set": rule(put("set", None)),
            "words forbidden in a field the rule does not read": rule(put("rejectIn", {"memo": ["잔액"]})),
            "words forbidden that are no list": rule(put("rejectIn", {"counterparty": "잔액"})),
            "half a character in the name": changed(lambda r: r["name"].__setitem__("en", "Bank\ude42")),
            "half a character in a word of a filter": sms(put("filter", {"include": ["입금\ud83d"]})),
            "half a character in what a rule sets": rule(lambda x: x["set"].__setitem__("memo", "a\ude42")),
            "half a character in a field this parser does not know": changed(put("later", "\ud83d")),
            "half a character in the name of a field this parser does not know": changed(put("later", {"a\ud83d": 1})),
        }
        for why, recipe in bad.items():
            self.assertIsNone(recipes.load(recipe), why)
        # A whole character is a character like any other.
        self.assertIsNotNone(recipes.load(changed(lambda r: r["name"].__setitem__("en", "Bank \U0001f642"))))
        self.assertIsNotNone(recipes.load(changed(put("later", {"\U0001f642": "\U0001f642"}))))
        # A recipe built by hand that holds itself is looked at once.
        self.assertIsNotNone(recipes.load(changed(lambda r: r.__setitem__("later", [r]))))

    def test_a_text_with_half_a_character_reads_as_the_text_with_a_question_mark_there(self):
        bundled = RecipeBook.bundled()
        read = details = 0
        for folder in folders:
            recipe = repo.json_of(folder + "/recipe.json")
            book = RecipeBook.from_list(list_of(recipe))
            for t in repo.json_of(folder + "/tests.json")["tests"]:
                pairs = []
                for half in ("\ud83d", "\ude42"):
                    text = t.get("text")
                    if isinstance(text, str):
                        for at in (0, len(text) // 2, len(text)):
                            pairs.append(({**t, "text": text[:at] + half + text[at:]}, {**t, "text": text[:at] + "?" + text[at:]}))
                    if isinstance(t.get("from"), str):
                        pairs.append(({**t, "from": t["from"] + half}, {**t, "from": t["from"] + "?"}))
                    if isinstance(t.get("title"), str):
                        pairs.append(({**t, "title": t["title"] + half}, {**t, "title": t["title"] + "?"}))
                for broken, mended in pairs:
                    where = "%s: %s" % (folder, t["name"])
                    got = book.read(recipe["id"], broken)
                    self.assertEqual(got, book.read(recipe["id"], mended), where)
                    self.assertEqual(bundled.parse(broken), bundled.parse(mended), where)
                    details += got.read == "details"
                    read += 1
        self.assertTrue(read > 500 and details > 50, "only %d texts were read, %d with details" % (read, details))

    def test_a_recipe_without_rows_names_the_institution_at_its_sources(self):
        nothing = object()

        def without_rows(of_source, of_rule):
            def change(r):
                del r["institutions"]
                r["sources"]["sms"] = [r["sources"]["sms"][0]]
                del r["sources"]["push"]
                r["parse"] = [r["parse"][0]]
                for part, institution in ((r["sources"]["sms"][0], of_source), (r["parse"][0], of_rule)):
                    if institution is nothing:
                        part.pop("institution", None)
                    else:
                        part["institution"] = institution

            return changed(change)

        def read(recipe):
            return RecipeBook.from_list(list_of(recipe)).read("kr.bank.transactions", SENT)

        self.assertEqual(read(without_rows("exbank", "exbank")).parsed["institution"], "exbank")
        self.assertEqual(read(without_rows("exbank", nothing)).parsed["institution"], "exbank", "a rule for every source takes the name of the source")
        self.assertEqual(tuple(read(without_rows("exbank", "other"))), ("original", None), "a rule of another institution is not asked")
        self.assertEqual(tuple(read(without_rows(nothing, nothing))), ("original", None), "nobody names the institution: no details")
        for not_an_id in ("NH", "", "nh bank", "농협", "n" * 41, 5):
            self.assertIsNone(recipes.load(without_rows("exbank", not_an_id)), "rule: %r" % (not_an_id,))
            self.assertIsNone(recipes.load(without_rows(not_an_id, nothing)), "source: %r" % (not_an_id,))

    def test_other_fields_go_out_as_extra(self):
        """What a rule reads or sets under a name of its own goes out in `extra`, as written."""

        def change(x):
            del x["fields"]["accountMask"]
            x["fields"]["memo"] = 6
            x["set"]["channel"] = "branch"

        got = RecipeBook.from_list(list_of(rule(change))).read("kr.bank.transactions", SENT)
        self.assertEqual(got.read, "details")
        self.assertEqual(got.parsed["extra"], {"memo": "351-****-5678-90", "channel": "branch"})
        self.assertIsNone(got.parsed["accountMask"])


if __name__ == "__main__":
    unittest.main()
