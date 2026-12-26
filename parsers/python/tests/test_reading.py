import json
import unittest

import repo
from pickyrelay_parser import _reader as reader
from pickyrelay_parser import _senders as senders
from pickyrelay_parser._text import flatten, well_formed
from pickyrelay_parser._time import Zone, parse_iso

# contracts/recipe/reading-vectors.json: pieces of reading.md that the app and both parsers work out the same.
vectors = repo.json_of("contracts/recipe/reading-vectors.json")


class ReadingTest(unittest.TestCase):
    def test_half_a_character_is_read_as_a_question_mark(self):
        self.assertGreater(len(vectors["wellFormed"]), 30)
        for vector in vectors["wellFormed"]:
            self.assertEqual(well_formed(vector["raw"]), vector["read"], json.dumps(vector["raw"]))
            self.assertEqual(flatten(well_formed(vector["raw"])), vector["flat"], json.dumps(vector["raw"]))
        # A text of Python can hold the two halves of one character apart; they are that character.
        self.assertEqual(well_formed("\ud83d" + "\ude42"), "\U0001f642")
        self.assertEqual(well_formed("a" + "\ud83d" + "\ud83d" + "\ude42"), "a?\U0001f642")

    def test_a_text_is_made_one_line(self):
        self.assertGreater(len(vectors["flatten"]), 50)
        for vector in vectors["flatten"]:
            self.assertEqual(flatten(vector["raw"]), vector["flat"], json.dumps(vector["raw"]))

    def test_two_ways_of_writing_one_sender_are_the_same_sender(self):
        self.assertGreater(len(vectors["senders"]), 100)
        for vector in vectors["senders"]:
            a, b = vector["a"], vector["b"]
            self.assertEqual(senders.same(a, b), vector["same"], json.dumps([a, b]))
            self.assertEqual(senders.same(b, a), vector["same"], json.dumps([b, a]))

    def test_a_number_written_the_international_way_is_told(self):
        for vector in vectors["international"]:
            self.assertEqual(senders.is_international(vector["from"]), vector["international"], json.dumps(vector["from"]))

    def test_a_number_as_texts_write_it_is_made_a_decimal(self):
        self.assertGreater(len(vectors["numbers"]), 50)
        for vector in vectors["numbers"]:
            self.assertEqual(reader.number(vector["text"], vector["format"], vector["signed"]), vector["number"], json.dumps(vector, ensure_ascii=False))

    def test_the_time_a_text_tells(self):
        self.assertGreater(len(vectors["moments"]), 70)
        for vector in vectors["moments"]:
            moment = reader.moment(vector["read"], Zone(vector["timeZone"]), vector["receivedAt"])
            where = json.dumps(vector, ensure_ascii=False)
            self.assertEqual(None if moment is None else moment.text, vector["occurredAt"], where)
            self.assertEqual(None if moment is None else moment.utc_minute, vector["utcMinute"], where)
            if moment is not None:
                self.assertEqual(parse_iso(moment.text), moment.ms, where)

    def test_only_names_of_the_time_zone_database_are_time_zones(self):
        self.assertGreater(len(vectors["timeZones"]), 60)
        for vector in vectors["timeZones"]:
            name = vector["name"]
            if vector["known"]:
                self.assertEqual(Zone(name).name, name)
            else:
                with self.assertRaises(ValueError, msg=json.dumps(name)):
                    Zone(name)
        # A second name of a zone is taken only as the database spells it, too.
        for name in ("Asia/kolkata", "Asia/CALCUTTA", "america/Argentina/Buenos_Aires", "America/argentina/Buenos_Aires"):
            with self.assertRaises(ValueError, msg=name):
                Zone(name)
        for not_text in (None, 9, {}, ["Asia/Seoul"], b"Asia/Seoul"):
            with self.assertRaises(ValueError):
                Zone(not_text)

    def test_a_time_with_its_offset_is_read_to_the_second(self):
        self.assertEqual(parse_iso("2026-12-19T09:14:07+09:00"), 1797639247000)
        self.assertEqual(parse_iso("2026-12-19T00:14:07Z"), 1797639247000)
        self.assertEqual(parse_iso("2026-12-19T00:14:07.999Z"), 1797639247000)
        self.assertEqual(parse_iso("2026-12-18T18:44:07-05:30"), 1797639247000)
        self.assertEqual(parse_iso("1970-01-01T00:00:00Z"), 0)
        for bad in (
            "2026-12-19T09:14:07",
            "2026-12-19 09:14:07+09:00",
            "2026-12-19T09:14+09:00",
            "2026-02-30T00:00:00Z",
            "2026-13-01T00:00:00Z",
            "2026-12-19T24:00:00Z",
            "2026-12-19T09:14:07+0900",
            "2026-12-19T09:14:07z",
            "",
            "now",
        ):
            self.assertIsNone(parse_iso(bad), bad)


if __name__ == "__main__":
    unittest.main()
