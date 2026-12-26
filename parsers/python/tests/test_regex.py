import json
import time
import unittest

import repo
from pickyrelay_parser import _regex as regex

# contracts/recipe/regex-vectors.json: what every engine takes, refuses and reads. RE2/J is held to the same file.
vectors = repo.json_of("contracts/recipe/regex-vectors.json")


def spans(text, groups):
    """Where each group starts and ends, counted in characters as the vectors count them."""
    if groups is None:
        return None
    out = []
    for group in groups:
        if group is None:
            out.append(None)
        else:
            assert group[0] == text[group[1] : group[2]]
            out.append([group[1], group[2]])
    return out


class RegexTest(unittest.TestCase):
    def test_patterns_every_engine_takes(self):
        self.assertGreater(len(vectors["valid"]), 100)
        for vector in vectors["valid"]:
            pattern = vector["pattern"]
            with self.subTest(pattern=pattern):
                self.assertEqual(regex.Pattern(pattern).group_count, vector["groups"])
                self.assertEqual(regex.cost(pattern), vector["cost"])
                self.assertLessEqual(regex.cost(pattern), regex.MAX_COST)

    def test_patterns_every_engine_refuses(self):
        self.assertGreater(len(vectors["invalid"]), 100)
        for vector in vectors["invalid"]:
            pattern = vector["pattern"]
            with self.subTest(pattern=pattern):
                with self.assertRaises(regex.PatternError):
                    regex.Pattern(pattern)
                self.assertEqual(regex.cost(pattern), vector["cost"])
        for not_text in (None, 5, {}, ["a"], b"a"):
            with self.assertRaises(regex.PatternError):
                regex.Pattern(not_text)

    def test_how_a_text_fits_a_pattern(self):
        for part, least in (("matches", 100), ("matchesOfRules", 100), ("matchesAtRandom", 100)):
            texts = 0
            fitting = 0
            for vector in vectors[part]:
                made = regex.Pattern(vector["pattern"])
                for case in vector["texts"]:
                    got = spans(case["text"], made.match(case["text"]))
                    self.assertEqual(got, case["groups"], "%s: %s on %s" % (part, json.dumps(vector["pattern"]), json.dumps(case["text"])))
                    texts += 1
                    fitting += case["groups"] is not None
            self.assertGreater(texts, least, part)
            self.assertGreater(fitting, least // 2, part)

    def test_the_rules_of_the_repository_fit_well_under_the_size_limit(self):
        rules = 0
        for folder in repo.recipe_folders():
            for rule in repo.json_of(folder + "/recipe.json")["parse"]:
                rules += 1
                self.assertLessEqual(regex.cost(rule["pattern"]), regex.MAX_COST // 2, rule["id"])
                regex.Pattern(rule["pattern"])
        self.assertGreater(rules, 0)

    def test_patterns_that_take_other_engines_ages_finish(self):
        """No pattern makes this engine go back and try again: the time grows with the length of the text only."""
        text = "a" * 999 + "!"
        for pattern in ("(.*a){20}", "(a+)+b", "(a|aa)+c", "(.{1,40}?){20}z", "(?:a{1,40}){40}b"):
            made = regex.Pattern(pattern)
            started = time.perf_counter()
            self.assertIsNone(made.match(text))
            seconds = time.perf_counter() - started
            self.assertLess(seconds, 30, "%s took %.1f s" % (pattern, seconds))

    def test_a_long_text_is_read_in_step_with_its_length(self):
        made = regex.Pattern("^(?:[가-힣]+ ?)+([0-9,]+)원$")
        text = "가나다 " * 249 + "1,000원"
        self.assertEqual(made.match(text)[1][0], "1,000")
        self.assertIsNone(made.match(text + "!"))


if __name__ == "__main__":
    unittest.main()
