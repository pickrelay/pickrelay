# pickyrelay-parser (Python)

**English** · [한국어](README.ko.md)

Reads, on your server, the texts and app notifications that the PickyRelay app sent. It uses the same recipes as the app and gets the same results.

## Install

It isn't on PyPI yet. Get a copy of the PickyRelay repository and install `parsers/python` from it:

```bash
pip install <your copy of the repository>/parsers/python
```

It needs Python 3.9 or later. The only other thing it installs is `tzdata`, the time zone data (so that computers without any, such as Windows, get the same results).
While installing, pip downloads the tool that builds packages (setuptools) and `tzdata` from PyPI.

- When you update your copy of the repository, **run the same line again.** What is installed is a copy and doesn't change by itself (pip installs it again even if the version is the same).
- pip may leave `build/` and `src/pickyrelay_parser.egg-info/` behind in your copy. Git ignores both, and you can delete them.
  If you delete `build/` before installing again, files that are gone from the repository can't come along from there.

## Use

```python
from pickyrelay_parser import parse

# Hand over the webhook body (JSON) after json.loads, as it is
recipe, parsed = parse(event)

if parsed["type"] == "transaction.v1":
    print(parsed["direction"], parsed["amount"], parsed["counterparty"])   # in 120.00 Jane Doe
else:
    print("couldn't read it:", parsed["reason"])                            # unparsed
```

What you can hand to `parse`:

| What | Example |
|---|---|
| The whole event the app sent | `{"schema": 1, "eventId": "…", "recipe": {…}, "raw": {…}}` |
| Only its `raw` | `{"type": "raw.v1", "source": "sms", "from": "12345", "text": "…", "receivedAt": "…"}` |
| Something you wrote yourself | `{"via": "sms", "from": "12345", "text": "…", "receivedAt": "2026-11-04T14:14:07-05:00"}` |

- `via` (or `source`) is `"sms"` or `"push"`. A text has `from`; an app notification has `app` (the package name) and `title`.
- `receivedAt` is when the phone got it: text with an offset (`2026-11-04T14:14:07-05:00`), a `datetime` with a time zone, or milliseconds since 1970.
  Without it, it's taken to be now. **Messages don't name the year, and this is what settles it**, so always give it when you read older texts again.
- If the event names a `recipe`, that recipe is asked first.

What you get back is `Parsed(recipe, parsed)` (the recipe for US banks here is made up; there is none yet):

```python
Parsed(
    recipe={"id": "us.bank.transactions", "version": 1},   # the recipe that knows this sender or app, or None
    parsed={
        "type": "transaction.v1",
        "institution": "example", "direction": "in", "amount": "120.00", "currency": "USD",
        "counterparty": "Jane Doe", "balance": "1325.40", "accountMask": "****4321",
        "occurredAt": "2026-11-04T14:14:00-05:00",
        "rule": "example-1", "ruleVersion": 1, "confidence": "high",
        "dedupeKey": "ef8f7f6854ceca7c9b24a300b403f9e7", "extra": {},
    },
)
```

What the fields mean is in `contracts/event/` of the repository. Amounts and balances are **decimals written as text** (calculate with `decimal.Decimal(parsed["amount"])`).

If no rule could read it, `parsed` is `{"type": "unparsed", "reason": …}`.

| `reason` | Meaning |
|---|---|
| `no-text` | There's nothing to read: the event has only the details, or Android hid the words of the notification |
| `unknown-source` | No recipe knows this sender or app |
| `filtered` | A recipe knows the sender, but this isn't a text it wants (an ad, a notice) |
| `raw-only` | The recipe only passes this sender's or app's words on as they are (it has no rules) |
| `no-rule` | There are rules, but none fits this text. **It may be a new format.** Tell the repository about it, and there will be a rule |

## The recipe list

```python
from pickyrelay_parser import RecipeBook

book = RecipeBook.bundled()        # the list in the package, the one parse() uses
book.version                       # 1
book.published                     # "2026-12-28"
book.recipes                       # [{"id": "global.messenger.chat", "version": 2}, …]
book.parse(event)                  # the same as parse(event)

# A new list you downloaded: used only if the maintainer's signature fits
newer = RecipeBook.from_signed_list(file_bytes, public_keys)

# How a single recipe reads a text (in the words of the test texts: none, filtered, original, details)
book.read("global.messenger.chat", {"via": "push", "app": "com.whatsapp", "title": "…", "text": "…"})
```

- `from_signed_list(file, public_keys)`: `file` is the downloaded file as it is, and `public_keys` are `recipes.publicKeys` from `brands/default/brand.json`.
  If the signature doesn't fit, it raises a `ValueError` and uses nothing. **The package never downloads anything itself.**
  It checks the signature (ECDSA P-256) itself, too, without another package.
- `from_list(listed)`: a list file without a signature (text, bytes, or the result of `json.loads`), for trying a list you made. If it isn't a list, it raises a `ValueError`.
- A recipe it can't read (an unknown shape, a regular expression that can't be used) is left out, and the others are used.

## Good to know

- Reading one text takes less than a millisecond (measured on a laptop). Regular expressions are read by an engine inside the package, in time proportional to the length of the text.
- Type hints are included (`py.typed`).

## Tests

```bash
cd parsers/python
python3 -m unittest discover -s tests
```

They run only inside the repository, because they read the files of `recipes/` and `contracts/`. They read the code in `src/` directly, without installing it.

Since nothing is installed, `tzdata` doesn't come along, either. On a computer whose time zone data lacks the older names (such as `Asia/Calcutta`; a recent Ubuntu is one),
one test fails, so install that data first with `python3 -m pip install tzdata`. The checks on GitHub do the same.

## License

The code is under Apache-2.0 (`LICENSE`). The recipe list in the package (`recipe-list.json`) is under [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (`LICENSE-CC0`):
anyone can use it without conditions. If a rule in the list names another license (`license`), that one applies to the rule. There is no such rule now.
