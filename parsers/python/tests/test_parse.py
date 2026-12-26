import json
import re
import unittest
from datetime import datetime, timedelta, timezone

import repo
from pickyrelay_parser import Parsed, RecipeBook, parse

BANK = "kr.bank.transactions"
TEXT = "농협 입금150,000원 12/03 09:12 351-****-5678-90 김철수 잔액1,204,500원"
RECEIVED = "2026-12-03T09:12:41+09:00"
RECEIVED_MS = 1796256761000


def event(name):
    return repo.json_of("contracts/event/examples/valid/" + name + ".json")


def unparsed(reason):
    return {"type": "unparsed", "reason": reason}


def sms(**fields):
    sent = {"via": "sms", "from": "15882100", "receivedAt": RECEIVED}
    sent.update(fields)
    return parse(sent)


class ParseTest(unittest.TestCase):
    def test_a_text_of_a_bank_becomes_a_transaction(self):
        recipe, parsed = parse({"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED})
        self.assertEqual(recipe, {"id": BANK, "version": [r for r in RecipeBook.bundled().recipes if r["id"] == BANK][0]["version"]})
        self.assertEqual(
            parsed,
            {
                "type": "transaction.v1",
                "institution": "nh",
                "direction": "in",
                "amount": "150000",
                "currency": "KRW",
                "counterparty": "김철수",
                "balance": "1204500",
                "accountMask": "351-****-5678-90",
                "occurredAt": "2026-12-03T09:12:00+09:00",
                "rule": "nh-2",
                "ruleVersion": parsed["ruleVersion"],
                "confidence": "high",
                "dedupeKey": parsed["dedupeKey"],
                "extra": {},
            },
        )
        self.assertRegex(parsed["dedupeKey"], "^[0-9a-f]{32}$")
        self.assertEqual(
            list(parsed),
            ["type", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask", "occurredAt", "rule", "ruleVersion", "confidence", "dedupeKey", "extra"],
        )

    def test_the_result_has_two_names(self):
        result = parse({"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED})
        self.assertIsInstance(result, Parsed)
        self.assertEqual(result.recipe["id"], BANK)
        self.assertEqual(result.parsed["type"], "transaction.v1")

    def test_an_event_as_the_app_sends_it_is_read_from_its_original_text(self):
        sent = event("transaction-with-original-text")
        recipe, parsed = parse(sent)
        self.assertEqual(recipe["id"], BANK)
        for key in ("type", "institution", "direction", "amount", "currency", "counterparty", "balance", "accountMask", "occurredAt", "rule", "confidence", "extra"):
            self.assertEqual(parsed[key], sent["parsed"][key], key)
        # The raw part alone, and the same fields under the names the tests of recipes use, read the same.
        self.assertEqual(parse(sent["raw"]).parsed, parsed)
        raw = sent["raw"]
        self.assertEqual(parse({"via": "sms", "from": raw["from"], "text": raw["text"], "receivedAt": raw["receivedAt"]}).parsed, parsed)
        self.assertEqual(parse(event("test-send")).parsed, parsed, "a test send is read like any other; what to do with it is the server's call")

    def test_the_same_transaction_has_the_same_key_however_it_arrived(self):
        first = sms(text=TEXT).parsed
        again = parse({"via": "sms", "from": "+82 1588-2100", "text": "[Web발신]\n" + TEXT.replace(" ", "  "), "receivedAt": "2026-12-03T09:13:59+09:00"}).parsed
        self.assertEqual(again["dedupeKey"], first["dedupeKey"])
        self.assertIs(again["extra"]["foreignSender"], True, "the bank's number written the international way is marked")
        other = sms(text=TEXT.replace("150,000", "150,001")).parsed
        self.assertNotEqual(other["dedupeKey"], first["dedupeKey"])

    def test_what_no_rule_reads_comes_back_unparsed_with_the_reason(self):
        self.assertEqual(sms(text=TEXT.replace("입금", "출금")).parsed, unparsed("no-rule"))
        self.assertEqual(sms(text=TEXT.replace("입금", "출금")).recipe["id"], BANK)
        self.assertEqual(sms(text="[Web발신] 농협 고객님 이벤트 안내").parsed, unparsed("filtered"))
        self.assertEqual(sms(text=TEXT + " 취소").parsed, unparsed("no-rule"), "a word the rule must not take")
        self.assertEqual(sms(text="").parsed, unparsed("filtered"))
        self.assertEqual(sms(text="입금 " + "가" * 1001).parsed, unparsed("no-rule"), "a text longer than 1000 characters")
        self.assertEqual(sms(text=TEXT.replace("김철수", "김\u0085철수")).parsed, unparsed("no-rule"), "a text with U+0085")
        self.assertEqual(tuple(sms(**{"from": "0212345678", "text": TEXT})), (None, unparsed("unknown-source")))
        self.assertEqual(tuple(sms(**{"from": None, "text": TEXT})), (None, unparsed("unknown-source")))
        self.assertEqual(tuple(parse({"via": "sms", "text": TEXT, "receivedAt": RECEIVED})), (None, unparsed("unknown-source")))
        chat = parse({"via": "push", "app": "com.kakao.talk", "title": "엄마", "text": "밥 먹었니", "receivedAt": 1797639247000})
        self.assertEqual(tuple(chat), ({"id": "global.messenger.chat", "version": chat.recipe["version"]}, unparsed("raw-only")))
        self.assertEqual(
            parse({"via": "push", "app": "nh.smart.banking", "title": "입금", "text": TEXT, "receivedAt": RECEIVED}).parsed,
            unparsed("raw-only"),
            "an app whose notifications are passed on as they are",
        )
        self.assertEqual(tuple(parse({"via": "push", "app": "com.example.unknown", "title": None, "text": TEXT, "receivedAt": RECEIVED})), (None, unparsed("unknown-source")))

    def test_events_without_a_text_to_read(self):
        self.assertEqual(tuple(parse(event("transaction-details-only"))), ({"id": BANK, "version": RecipeBook.bundled().recipes[0]["version"]}, unparsed("no-text")))
        self.assertEqual(parse(event("hidden-by-android")).parsed, unparsed("no-text"))
        self.assertEqual(parse(event("hidden-by-android")).recipe["id"], "global.messenger.chat")
        self.assertEqual(tuple(parse({"schema": 1, "eventId": "01JF8M2Q7T3W9K4C6X5B0N1R2D", "test": False, "recipe": None})), (None, unparsed("no-text")))
        self.assertEqual(sms(text=None).parsed, unparsed("no-text"))
        self.assertEqual(sms().parsed, unparsed("no-text"))
        self.assertEqual(parse(event("chat-message")).parsed, unparsed("raw-only"))
        self.assertEqual(parse(event("card-original-text-only")).parsed, unparsed("raw-only"))
        for name in ("chosen-by-hand", "text-without-sender", "system-notification"):
            self.assertEqual(tuple(parse(event(name))), (None, unparsed("unknown-source")), name)

    def test_the_recipe_an_event_names_is_asked_first(self):
        """And a recipe this parser does not have changes nothing."""
        sent = {"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}
        self.assertEqual(parse(dict(sent, recipe={"id": BANK, "version": 99})).parsed["rule"], "nh-2")
        self.assertEqual(parse(dict(sent, recipe=BANK)).parsed["rule"], "nh-2")
        self.assertEqual(parse(dict(sent, recipe={"id": "kr.card.payments", "version": 1})).recipe["id"], BANK, "the event named another recipe, but only this one reads the text")
        self.assertEqual(parse(dict(sent, recipe={"id": "xx.later.recipe", "version": 1})).recipe["id"], BANK)
        self.assertEqual(parse(dict(sent, recipe=None)).recipe["id"], BANK)
        self.assertEqual(tuple(parse({"schema": 1, "eventId": "x", "recipe": {"id": "xx.later.recipe", "version": 1}})), (None, unparsed("no-text")))

    def test_the_channel_is_taken_from_via_from_source_or_from_what_is_there(self):
        self.assertEqual(parse({"source": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}).parsed["rule"], "nh-2")
        self.assertEqual(parse({"from": "15882100", "text": TEXT, "receivedAt": RECEIVED}).parsed["rule"], "nh-2")
        self.assertEqual(parse({"app": "com.kakao.talk", "title": "엄마", "text": "밥 먹었니", "receivedAt": RECEIVED}).parsed["reason"], "raw-only")
        self.assertEqual(parse({"via": "push", "source": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}).parsed["reason"], "unknown-source", "via wins over source")

    def test_when_it_was_received_may_be_a_time_with_its_offset_a_datetime_or_milliseconds(self):
        self.assertEqual(json.loads(json.dumps(RECEIVED_MS)), RECEIVED_MS)
        expected = "2026-12-03T09:12:00+09:00"
        seoul = timezone(timedelta(hours=9))
        for given in (
            RECEIVED,
            RECEIVED_MS,
            float(RECEIVED_MS) + 0.5,
            datetime(2026, 12, 3, 9, 12, 41, tzinfo=seoul),
            datetime(2026, 12, 3, 0, 12, 41, 999999, tzinfo=timezone.utc),
            "2026-12-03T00:12:41Z",
            "2026-12-03T00:12:41.5Z",
        ):
            self.assertEqual(sms(text=TEXT, receivedAt=given).parsed["occurredAt"], expected, repr(given))
        # Without a year in the text, the year comes from the receipt.
        self.assertEqual(sms(text=TEXT, receivedAt="2031-12-04T00:00:00+09:00").parsed["occurredAt"], "2031-12-03T09:12:00+09:00")
        self.assertEqual(sms(text=TEXT, receivedAt="2032-01-02T00:00:00+09:00").parsed["occurredAt"], "2031-12-03T09:12:00+09:00")
        # Without a receipt, now: the text is of this year or of the one next to it.
        self.assertRegex(parse({"via": "sms", "from": "15882100", "text": TEXT}).parsed["occurredAt"], r"^[0-9]{4}-12-03T09:12:00\+09:00$")
        # A receipt far from any calendar: the text cannot be given a year, so no rule reads it.
        self.assertEqual(sms(text=TEXT, receivedAt=1e300).parsed, unparsed("no-rule"))
        self.assertEqual(sms(text=TEXT, receivedAt=-1e300).parsed, unparsed("no-rule"))
        self.assertEqual(sms(text=TEXT, receivedAt=10**30).parsed, unparsed("no-rule"))

    def test_what_cannot_be_an_event_is_said_aloud(self):
        sent = {"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}
        for not_event in (None, "text", 5, [], [sent]):
            with self.assertRaises(TypeError):
                parse(not_event)
        for wrong in ({"via": "fax"}, {"via": "SMS"}, {"text": 5}, {"from": 15882100}):
            with self.assertRaises(TypeError, msg=repr(wrong)):
                parse(dict(sent, **wrong))
        with self.assertRaises(TypeError):
            parse({"schema": 1, "eventId": "x", "raw": "text"})
        for bad in ("2026-12-03 09:12:41", "2026-12-03T09:12:41", "yesterday", "", {}, [], True, float("nan"), float("inf"), datetime(2026, 12, 3, 9, 12, 41)):
            with self.assertRaises(TypeError, msg=repr(bad)):
                parse(dict(sent, receivedAt=bad))

    def test_a_book_reads_with_its_own_list_and_tells_what_one_recipe_makes_of_a_text(self):
        book = RecipeBook.from_list({"schema": 1, "version": 3, "published": "2026-12-22", "recipes": [repo.json_of("recipes/global/messenger/recipe.json")]})
        sent = {"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}
        self.assertEqual(tuple(book.parse(sent)), (None, unparsed("unknown-source")))
        self.assertEqual(tuple(book.read("global.messenger.chat", {"via": "push", "app": "com.kakao.talk", "title": "엄마", "text": "밥", "receivedAt": RECEIVED})), ("original", None))
        self.assertEqual(tuple(book.read("global.messenger.chat", {"via": "push", "app": "com.example.other", "title": "엄마", "text": "밥", "receivedAt": RECEIVED})), ("none", None))
        with self.assertRaises(KeyError):
            book.read(BANK, sent)
        with self.assertRaises(TypeError, msg="an event without its original text"):
            book.read("global.messenger.chat", event("transaction-details-only"))

    def test_nothing_given_to_parse_is_changed(self):
        sent = event("transaction-with-original-text")
        before = json.dumps(sent, ensure_ascii=False, sort_keys=True)
        first = parse(sent)
        first.parsed["amount"] = "changed"
        first.parsed["extra"]["added"] = True
        self.assertEqual(json.dumps(sent, ensure_ascii=False, sort_keys=True), before)
        self.assertEqual(parse(sent).parsed["amount"], "73000", "a result does not share its parts with the next one")
        self.assertEqual(parse(sent).parsed["extra"], {})

    def test_the_result_can_be_written_as_json(self):
        parsed = parse({"via": "sms", "from": "15882100", "text": TEXT, "receivedAt": RECEIVED}).parsed
        self.assertTrue(re.fullmatch(r"\{.*\}", json.dumps(parsed, ensure_ascii=False)))


if __name__ == "__main__":
    unittest.main()
