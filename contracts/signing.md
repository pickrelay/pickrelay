# 보낼 때 붙는 것 — 헤더와 서명 (0판)

앱이 문자나 앱 알림 한 건을 서버로 보낼 때 무엇을 어떻게 붙이는지 적었다.
받는 서버를 만드는 사람이 이 글만 보고 **"내 폰이 보낸 것이 맞는지"** 확인할 수 있어야 한다.

- 본문(JSON)의 모양은 [`event/`](event/)에 있다.
- 여기의 시험 값은 [`signing/vectors.json`](signing/vectors.json)에 있고, 저장소의 시험이 매번 다시 계산해 본다.
- 0판이다. 1.0으로 굳히기 전까지는 바뀔 수 있고, 바꿀 때 알린다([README](README.md)).

## 1. 한 건은 이렇게 간다

```
POST (이용자가 넣은 주소)
Content-Type: application/json; charset=utf-8
User-Agent: PickyRelay
Idempotency-Key: 01JF8M2Q7T3W9K4C6X5B0N1R2D
X-PickyRelay-Timestamp: 1797639247
X-PickyRelay-Signature: v1=9ff6f6390b604f3731787b3cea2ff281d2d47c07759e98c41cd954ea14b4d72a

{"schema":1,"eventId":"01JF8M2Q7T3W9K4C6X5B0N1R2D","test":false, … }
```

| 헤더 | 값 | 언제 붙나 |
|---|---|---|
| `Content-Type` | `application/json; charset=utf-8` | 늘 |
| `User-Agent` | `PickyRelay` — 앱 버전이나 폰 이름은 넣지 않는다 | 늘 |
| `Idempotency-Key` | 본문의 `eventId`와 같은 값 | 늘 |
| `X-PickyRelay-Timestamp` | 이번에 보내는 시각. 1970년부터 센 초(숫자만) | 늘 |
| `X-PickyRelay-Signature` | `v1=` + 서명(소문자 16진수 64글자) | 비밀 열쇠를 넣었을 때만 |
| 이용자가 넣은 헤더 | 화면 3의 '헤더'에 넣은 이름과 값 그대로 | 넣었을 때만 |

- 본문은 UTF-8 JSON이다. 앞에 BOM을 붙이지 않는다. 폰의 글에 드물게 있는 **반쪽 글자**(한 쌍이어야 할 UTF-16 조각의 한쪽)는
  UTF-8로 적을 수 없어 물음표(`?`)로 나간다 — 레시피도 그렇게 읽는다([`recipe/reading.md`](recipe/reading.md) §1).
- **같은 알림을 다시 보낼 때** 본문의 `eventId`는 그대로이고, 시각과 서명은 그때마다 새로 만든다.
- 시험 보내기로 보낸 것은 본문에 `"test": true`가 있다. 헤더와 서명은 진짜와 똑같이 붙는다.
- **이용자가 넣은 헤더와 이름이 겹칠 때**(제안 — 3단계에서 화면과 함께 확인): 이름은 대소문자를 가리지 않고 견준다.
  `X-PickyRelay-`로 시작하는 것 · `Idempotency-Key` · `Content-Type`과, 보내는 도구가 스스로 정하는
  `Host` · `Content-Length` · `Transfer-Encoding` · `Connection`은 앱의 값이 나간다.
  그 밖의 헤더는 **이용자가 넣은 값이 나간다** — `User-Agent`와 `Authorization`도 그렇다.
- **주소에 사용자 이름과 비밀번호가 있을 때**(`https://me:secret@example.com/hook`): 표준대로 `Authorization: Basic …`(UTF-8) 헤더로 보내고, 보내는 주소에서는 뺀다. 이용자가 `Authorization` 헤더를 따로 넣었으면 그 헤더가 나간다.

## 2. 서명 계산법

비밀 열쇠는 이용자가 앱에서 만들거나 붙여 넣은 글자다(화면 3 · 44). 열쇠가 없으면 서명 헤더도 없다.

1. **열쇠** — 열쇠 글자에서 스페이스 · 탭 · 줄바꿈(CR, LF)을 **어디에 있든 모두** 뺀 뒤 UTF-8 바이트로 바꾼다.
   화면이 네 글자씩 띄어 보여 주는 대로 옮겨 적어도 같은 열쇠가 되게 하려는 것이다. 그 밖의 글자는 하나도 건드리지 않는다
   (줄 바꿈 없는 빈칸 U+00A0 같은 것도 그대로 열쇠의 일부다). 앱이 만드는 열쇠는 영어 대문자와 숫자뿐이다.
2. **서명할 글** — `X-PickyRelay-Timestamp`의 값, 마침표 한 개(`.`), 본문 바이트를 차례로 이어 붙인다.
   본문은 **보낸 바이트 그대로**다. JSON을 다시 만들거나 줄을 맞추면 값이 달라진다.
3. **계산** — HMAC-SHA256(열쇠, 서명할 글)을 구해 소문자 16진수로 적는다.
4. **헤더** — 그 앞에 `v1=`을 붙인다.

```
signature = "v1=" + hex( HMAC-SHA256( key, timestamp + "." + body ) )
```

`v1`은 계산법의 이름이다. 계산법을 바꾸게 되면 한 헤더에 **쉼표로 이어** 함께 보낸다(`v1=…,v2=…`).
그래서 받는 쪽은 헤더를 쉼표로 나눠 `v1=`으로 시작하는 조각을 찾아 견줘야 한다 — 아래 예시가 그렇게 한다.

### 받는 쪽에서 확인하기

1. 받은 본문을 **고치지 않은 바이트 그대로** 둔다(JSON으로 바꾸기 전에).
2. 같은 계산을 해서 `X-PickyRelay-Signature`의 `v1=` 조각과 견준다. 걸리는 시간이 늘 같은 비교를 쓴다.
3. `X-PickyRelay-Timestamp`가 지금과 5분 넘게 차이 나면 받지 않는다(남이 예전 것을 다시 보내는 일을 막는다).
4. 서명이 맞은 뒤에, **본문의 `eventId`**가 이미 처리한 값이면 다시 처리하지 않고 200번대로 답한다.

**중복은 본문의 `eventId`로 가린다.** `Idempotency-Key` 헤더는 그 값을 미리 볼 수 있게 붙인 것일 뿐 서명에 들어가지 않는다.
헤더만 믿으면 남이 가로챈 요청의 헤더를 바꿔 같은 것을 두 번 처리하게 만들 수 있다.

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

### 시험 값

열쇠 `K7QF2M4X9RTD7Q2F`, 시각 `1797639247`, 본문이 아래 한 줄(231바이트)일 때:

```
{"schema":1,"eventId":"01JF8M300000000000000TEST1","test":true,"recipe":null,"raw":{"type":"raw.v1","source":"sms","from":"15882100","app":null,"title":null,"text":"hello","receivedAt":"2026-12-19T09:14:07+09:00","redacted":false}}
```

서명은 `v1=a8b0a42d885b3c257e0e5dc0250feef708399ccbe35c8e5277a908c2c9d865a5`이다.
열쇠를 `K7QF 2M4X 9RTD 7Q2F`처럼 띄어 적어도 같은 값이 나온다. 1의 예시에 적힌 서명은 같은 열쇠와 시각으로
한글이 든 본문을 서명한 값이다. 그 본문과 다른 열쇠의 값은 [`signing/vectors.json`](signing/vectors.json)에 있다.
이 글의 열쇠는 모두 지어낸 것이다.

## 3. 구글 시트로 받을 때

구글 시트의 Apps Script는 헤더를 읽지 못한다(화면-설계 §7). 그래서 주소가 `https://`로 시작하고
**호스트가 정확히 `script.google.com`일 때만** 시각과 서명을 주소 뒤에도 붙인다. 헤더도 그대로 붙는다.

```
https://script.google.com/macros/s/…/exec?pickyrelay_ts=1797639247&pickyrelay_sig=v1%3Da8b0a4…65a5
```

- 주소에 이미 `?`가 있으면 `&`로 잇고, `#`이 있으면 그 앞에 넣는다. 같은 이름의 값이 이미 있으면 앱의 값으로 바꾼다.
  비밀 열쇠가 없으면 붙이지 않는다.
- 계산법과 확인하는 차례는 2와 같다. 스크립트에서는 `e.parameter.pickyrelay_ts` · `e.parameter.pickyrelay_sig` ·
  `e.postData.contents`를 쓴다. **5분 확인과 `eventId` 중복 확인도 똑같이 한다.**
- 주소는 구글의 실행 기록 같은 곳에 남을 수 있다. 서명만으로는 열쇠를 알아낼 수 없고, 본문이 다르거나 5분이 지나면 쓸모가 없다.
- **받았다는 표시** — 구글 시트는 상태 번호를 정할 수 없다. 답 전체를 JSON으로 읽어 맨 위 객체의 `ok`가 `true`일 때만
  받은 것으로 친다(`{"ok":true}`). JSON이 아닌 답(로그인 화면 등)은 실패다.
- **잠긴 시트** — 배포의 액세스가 '모든 사용자'가 아니면 구글은 스크립트를 돌리지 않고 **401번과 구글의 쪽(HTML)**으로 답한다
  (2026-12-28에 실제 시트에서 보았다 — '나만' · 'Google 계정이 있는 모든 사용자' 둘 다. 로그인 화면으로 넘기지 않았다).
  스크립트는 답의 번호를 정하지 못하므로 구글 시트 주소에서 온 401 · 403은 구글의 답이다 — 앱은 이 둘을 열쇠가 틀린 것(`{"ok":false}`)과 가려서
  '시트가 잠겨 있다'로 알린다.
- **넘기는 답** — 구글은 `POST`에 302로 답하고, 결과는 넘겨받은 주소에 있다. 그 주소가 `https://`이고 호스트가
  `script.googleusercontent.com`일 때만 **본문 없이 `GET`으로 한 번** 따라간다.
  그 주소로는 본문도, 서명도, 이용자가 넣은 헤더도 보내지 않는다.

Apps Script — 서명 확인만 떼어 적은 것이다. 시트에 붙여 넣어 쓰는 전체 코드는 [`receivers/google-sheets/`](../receivers/google-sheets/)에 있다.
그 코드는 이 글의 시험 값으로 확인하지만 구글 시트를 흉내 낸 대역 위에서다. 실제 시트에서는 2026-12-28에 돌려 보았다 — 받기 · 넘기는 답 · 중복 · 잠긴 시트까지이고,
**열쇠를 넣은 시트(아래의 서명 확인)는 실제 시트에서 아직 돌려 보지 않았다**(그 폴더의 '실제 시트에서 확인한 것'):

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

## 4. 받았다고 치는 때

- **200번대로 답했을 때만** 받은 것이다. 그 밖의 답이나 답이 없을 때는 보낼 목록에 두고 다시 보낸다(버리지 않는다).
- 다른 주소로 넘기는 답(301 · 302 등)은 따라가지 않는다 — 구글 시트만 3에 적은 대로 따라간다.

## 5. 정한 까닭과 다시 볼 것

| 정한 것 | 까닭 |
|---|---|
| HMAC-SHA256, 시각과 본문을 함께 서명 | 어느 언어에나 있는 계산이고, 본문이 바뀌거나 예전 것을 다시 보내면 드러난다 |
| 서명은 16진수, 앞에 `v1=`, 여러 개면 쉼표로 | 눈으로 견주기 쉽고, 계산법을 바꿀 때 옛 서버를 깨지 않는다 |
| 열쇠에서 스페이스 · 탭 · 줄바꿈만 뺀다 | 화면에서 보고 옮겨 적은 열쇠와 붙여 넣은 열쇠가 같아야 하고, 언어마다 '빈칸'의 뜻이 달라 정확히 적어 둔다 |
| 중복은 본문의 `eventId`로 | 서명이 지키는 것은 시각과 본문뿐이다 |
| `User-Agent`에 버전 · 폰 이름을 넣지 않음 | 처리방침(화면 51)에 적은 것만 폰 밖으로 나가야 한다 |
| 구글 시트에만 주소 뒤에 서명을 붙임 | 헤더를 못 읽는 곳이 거기뿐이고, 다른 서버의 주소는 이용자가 넣은 그대로 두려는 것 |

다시 볼 것(관리자 · 3단계):

- **구글 시트에 주소 뒤로 서명을 붙이는 것**과 **넘기는 답을 따라가는 법**은 이번에 새로 정한 것이다
  (화면-설계 §7의 '만들 때 확인할 것'). 이용자가 넣은 주소 뒤에 값 두 개가 더 붙는다.
- 이용자가 넣은 헤더의 이름이 앱의 헤더와 겹칠 때의 규칙(위 1의 마지막 줄).
- 시각이 어긋난 폰(시계가 5분 넘게 틀린 폰)을 화면에서 어떻게 알릴지.
- 처리방침(화면 51)의 '폰 밖으로 나가는 것'에는 고른 문자와 알림만 적혀 있다. 함께 가는 것 — 레시피 이름과 판 번호,
  받은 시각과 보내는 시각, 보낸 번호나 앱 이름 — 을 한 줄 더 적을지는 처리방침 초안을 다듬을 때 정한다.
- `dedupeKey`를 만드는 정확한 계산법 — 규칙 엔진을 만들 때(4단계) 정해서 [`event/`](event/)에 적는다.
