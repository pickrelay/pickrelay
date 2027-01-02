# What comes with a request: headers and signature (version 0)

**English** · [한국어](signing.ko.md)

This page says how the app sends one text or app notification to your server, and what it adds to the request.
If you're building the server that receives it, this page is all you need to check that **the request really came from your phone**.

- The shape of the body (JSON) is in [`event/`](event/).
- The test values here are in [`signing/vectors.json`](signing/vectors.json), and the tests of this repository calculate them again every time.
- This is version 0. It can change until 1.0, and when it does we'll say so ([README](README.md)).

## 1. One request

```
POST (the address the user entered)
Content-Type: application/json; charset=utf-8
User-Agent: PickyRelay
Idempotency-Key: 01JF8N5H0V2C4E6G8J0M2P4R6V
X-PickyRelay-Timestamp: 1793819649
X-PickyRelay-Signature: v1=e5ae45900544ece881380b249d5319d0cafda62c7685f2169036859f169c7c4c

{"schema":1,"eventId":"01JF8N5H0V2C4E6G8J0M2P4R6V","test":false, … }
```

| Header | Value | When |
|---|---|---|
| `Content-Type` | `application/json; charset=utf-8` | Always |
| `User-Agent` | `PickyRelay`, without the app's version or the phone's name | Always |
| `Idempotency-Key` | The same value as `eventId` in the body | Always |
| `X-PickyRelay-Timestamp` | When this request was sent: seconds since 1970, digits only | Always |
| `X-PickyRelay-Signature` | `v1=` and the signature (64 hex digits, lower case) | Only with a secret key |
| The user's own headers | The names and values entered under "Headers" in the app, unchanged | Only when there are any |

- The body is UTF-8 JSON without a BOM. Once in a while a text on a phone has **half a character** in it: one half of a UTF-16 pair whose other half is missing.
  UTF-8 can't write that, so it goes out as a question mark (`?`). Recipes read it the same way ([`recipe/reading.md`](recipe/reading.md) §1).
- **When the same alert is sent again**, `eventId` in the body stays the same. The time and the signature are new each time.
- What "Send a test" sends has `"test": true` in the body. Its headers and signature are made just like those of a real alert.
- **When one of the user's own headers has the same name as one above** (upper and lower case count as the same):
  the app's value is sent for names that begin with `X-PickyRelay-`, for `Idempotency-Key` and `Content-Type`, and for the headers the sending library sets itself
  (`Host`, `Content-Length`, `Transfer-Encoding`, `Connection`).
  For every other header **the user's value is sent**, and that includes `User-Agent` and `Authorization`.
- **When the address has a user name and a password in it** (`https://me:secret@example.com/hook`): they're sent in the standard way, as an `Authorization: Basic …` header (UTF-8),
  and taken out of the address. If the user also entered an `Authorization` header, that one is sent instead.

## 2. How the signature is made

The secret key is a text the user made in the app or pasted into it. Without a key there is no signature header.

1. **The key.** Take every space, tab and line break (CR, LF) out of the key, **wherever they are**, and turn the rest into UTF-8 bytes.
   The screen shows a key in groups of four, and this way a key that was typed with the gaps is still the same key. Nothing else is touched:
   a no-break space (U+00A0), for example, stays part of the key. The keys the app makes have only capital letters and digits.
2. **What is signed.** The value of `X-PickyRelay-Timestamp`, one period (`.`) and the bytes of the body, in that order.
   The body means **the bytes exactly as they were sent**. If you write the JSON again or tidy it up, you get another signature.
3. **The calculation.** HMAC-SHA256(key, what is signed), written in lower-case hex.
4. **The header.** `v1=` in front of that.

```
signature = "v1=" + hex( HMAC-SHA256( key, timestamp + "." + body ) )
```

`v1` is the name of this calculation. If it ever has to change, the old and the new one will come in the same header, **joined by a comma** (`v1=…,v2=…`).
So split the header at its commas and compare the part that begins with `v1=`. The examples below do that.

### Checking it on your server

1. Keep the body **as the bytes you received** until you've checked it. Don't parse the JSON first.
2. Do the same calculation, and compare it with the `v1=` part of `X-PickyRelay-Signature`. Use a comparison that always takes the same time.
3. Refuse the request if `X-PickyRelay-Timestamp` is more than 5 minutes away from now. That keeps anyone from sending an old request again.
4. When the signature fits, look at **`eventId` in the body**. If you've handled it before, don't handle it again, and answer with a 2xx status.

**Tell duplicates by `eventId` in the body.** The `Idempotency-Key` header is only there so that you can see the value early. It isn't part of what is signed.
If you trusted the header alone, someone who caught a request could change it and have you handle the same alert twice.

Node.js:

```js
const crypto = require("crypto");

function isFromMyPhone(key, timestamp, rawBody, signatureHeader) {
  if (!/^[0-9]+$/.test(timestamp || "")) return false;
  const expected = Buffer.from("v1=" + crypto.createHmac("sha256", key.replace(/[ \t\r\n]/g, ""))
    .update(timestamp + ".").update(rawBody).digest("hex"));
  const fresh = Math.abs(Date.now() / 1000 - Number(timestamp)) <= 300;
  return fresh && String(signatureHeader || "").split(",").some((part) => {
    const given = Buffer.from(part.trim());
    return given.length === expected.length && crypto.timingSafeEqual(given, expected);
  });
}
```

Python:

```python
import hashlib, hmac, re, time

def is_from_my_phone(key: str, timestamp: str, raw_body: bytes, signature_header: str) -> bool:
    if not re.fullmatch(r"[0-9]+", timestamp or ""):
        return False
    clean_key = re.sub(r"[ \t\r\n]", "", key).encode("utf-8")
    expected = b"v1=" + hmac.new(clean_key, timestamp.encode("ascii") + b"." + raw_body, hashlib.sha256).hexdigest().encode("ascii")
    fresh = abs(time.time() - int(timestamp)) <= 300
    parts = [part.strip().encode("utf-8") for part in (signature_header or "").split(",")]
    return fresh and any(hmac.compare_digest(part, expected) for part in parts)
```

### Test values

With the key `K7QF2M4X9RTD7Q2F`, the time `1793819649` and this body (one line, 315 bytes):

```
{"schema":1,"eventId":"01JF8N5H0V2C4E6G8J0M2P4R6V","test":false,"recipe":null,"raw":{"type":"raw.v1","source":"push","from":null,"app":"com.usbank.mobilebanking","title":"You received a Zelle® payment","text":"Jane Doe sent you $120.00. Memo: Order 1042","receivedAt":"2026-11-04T14:14:07-05:00","redacted":false}}
```

the signature is `v1=e5ae45900544ece881380b249d5319d0cafda62c7685f2169036859f169c7c4c`, the one shown in §1.
Written with gaps, as `K7QF 2M4X 9RTD 7Q2F`, the key gives the same value. Other bodies and other keys are in [`signing/vectors.json`](signing/vectors.json).
Every key on this page is made up.

## 3. Receiving in a Google Sheet

Apps Script, the code behind a Google Sheet, can't read headers. So if the address begins with `https://` and
**its host is exactly `script.google.com`**, the app also adds the time and the signature to the end of the address. The headers are sent as well.

```
https://script.google.com/macros/s/…/exec?pickyrelay_ts=1793819649&pickyrelay_sig=v1%3De5ae45…7c4c
```

- If the address already has a `?`, they're joined with `&`. If it has a `#`, they go in front of it. A value that is already there under the same name is replaced.
  Without a secret key nothing is added.
- The calculation and the steps to check it are the ones in §2. In a script, use `e.parameter.pickyrelay_ts`, `e.parameter.pickyrelay_sig` and
  `e.postData.contents`. **Check the 5 minutes and the `eventId` here, too.**
- The address may stay behind in places like Google's execution log. Nobody can work out the key from a signature, and with another body or after 5 minutes the signature is useless.
- **How the app knows it arrived.** A Google Sheet can't choose the status of its answer. The app reads the whole answer as JSON, and only when `ok` in the outermost object is `true`
  (`{"ok":true}`) does it count as received. An answer that isn't JSON, such as a sign-in page, is a failure.
- **A locked sheet.** Unless the deployment's access is "Anyone," Google doesn't run the script. It answers with **a 401 and a page of its own (HTML)**.
  That is what a real sheet did, both with "Only myself" and with "Anyone with Google account"; it didn't send us on to a sign-in page.
  A script can't choose its status, so a 401 or a 403 from a Google Sheet address is always Google's. The app tells it apart from a wrong key (`{"ok":false}`)
  and says that the sheet is locked.
- **The redirect.** Google answers a `POST` with a 302, and the result is at the address it points to. Only if that address begins with `https://` and its host is
  `script.googleusercontent.com` does the app follow it, **once, with a `GET` that has no body**.
  Neither the body, nor the signature, nor the user's own headers are sent there.

Apps Script. This is the signature check alone; the whole script to paste into a sheet is in [`receivers/google-sheets/`](../receivers/google-sheets/README.en.md).
That script is tested with the values on this page, but against a stand-in for Google Sheets. On a real sheet we've seen it receive, answer with a redirect, skip duplicates and turn requests away while locked.
**A sheet with a key, which is what the check below is for, hasn't been tried on a real sheet yet.**

```js
function isFromMyPhone(e, key) {
  var ts = String(e.parameter.pickyrelay_ts || ""), given = String(e.parameter.pickyrelay_sig || "");
  if (!/^[0-9]+$/.test(ts)) return false;
  var bytes = Utilities.computeHmacSha256Signature(ts + "." + e.postData.contents,
      key.replace(/[ \t\r\n]/g, ""), Utilities.Charset.UTF_8);
  var expected = "v1=" + bytes.map(function (b) { return ("0" + (b & 255).toString(16)).slice(-2); }).join("");
  return Math.abs(Date.now() / 1000 - Number(ts)) <= 300 && given.split(",").indexOf(expected) >= 0;
}
```

## 4. What counts as received

- **Only an answer with a 2xx status.** With any other answer, or none at all, the alert stays in the list of things to send and is sent again later. It isn't thrown away.
- Redirects (301, 302 and so on) aren't followed. A Google Sheet is the one exception, as §3 says.

## 5. Why it is this way, and what is still open

| What we chose | Why |
|---|---|
| HMAC-SHA256 over the time and the body together | Every language has it, and a changed body or an old request sent again shows |
| The signature in hex, with `v1=` in front, several joined by commas | Easy to compare by eye, and a new calculation won't break older servers |
| Only spaces, tabs and line breaks are taken out of the key | A key copied by hand from the screen and a pasted one have to be the same. What counts as a blank differs between languages, so it's spelled out |
| Duplicates are told by `eventId` in the body | The signature protects only the time and the body |
| `User-Agent` has no version and no phone name | Only what the privacy policy names may leave the phone |
| Only a Google Sheet gets the signature in the address | It's the only place that can't read headers. Any other address stays as the user entered it |

Still open:

- How to tell someone on the screen that their phone's clock is off by more than 5 minutes.
