# 결정 규칙 · How decisions are made

PickyRelay에서 무엇을 받아들이고 무엇을 받아들이지 않을지, 누가 어떻게 정하는지 적은 글입니다.

## 누가 정하나

**관리자가 정합니다.** 관리자는 지금 한 사람입니다. 저장소에 합치는 일, 레시피 목록에 서명하는 일, 앱에 서명해서 내놓는 일은 관리자만 할 수 있습니다.

**레시피는 추천을 많이 받은 쪽으로도 정해집니다.** 아래 조건을 채운 제안은, 관리자가 까닭을 적어 반대하지 않는 한 받아들입니다.
관리자가 바쁠 때에도 여러 사람이 원하는 것이 묻히지 않게 하려는 규칙입니다.

## 레시피 제안이 받아들여지는 두 길

레시피 제안은 `recipes/` 폴더를 고치는 PR입니다 — 새 은행 · 카드 · 앱의 규칙을 더하거나, 있는 규칙을 고치는 것입니다.

1. **관리자가 받아들인다.** 검사를 통과한 제안은 추천을 기다리지 않고 받아들일 수 있습니다.
2. **추천으로 받아들여진다.** 아래 셋을 모두 채운 날부터 **14일** 동안 관리자가 까닭을 적어 반대하지 않으면 받아들입니다.
   - 자동 검사를 통과했다.
   - 제안한 사람이 아닌 다른 한 사람이, 자기가 받은 글도 그 규칙으로 맞게 읽힌다고 그 제안에 답글로 확인했다.
     다른 사람이 같은 모양을 따로 기부했고 규칙이 그 모양을 읽으면, 그것도 확인으로 봅니다.
   - 추천이 **5개** 이상이다.

**추천 세는 법** — 제안의 첫 글에 달린 👍 하나가 추천 하나입니다. 한 사람에 하나이고, 제안한 사람의 것은 세지 않습니다.
PR이 어떤 이슈를 풀려고 낸 것이면 그 이슈의 👍도 봅니다 — 둘 가운데 많은 쪽을 셉니다.

**반대** — 관리자가 그 제안에 까닭을 적습니다. 이런 것이 까닭이 됩니다.

- 실제로 받은 글이 들어 있다.
- 라이선스가 맞지 않는다.
- 다른 글을 틀리게 읽게 된다.
- 까닭 없이 더 많은 번호나 앱을 읽게 된다.
- 한 사람이 여러 계정으로 누른 추천으로 보인다.

까닭을 고치면 다시 제안할 수 있습니다.

**받아들인 뒤** — 관리자가 저장소에 합치고, 다음에 내놓는 레시피 목록에 넣습니다.

이 길로도 바뀌지 않는 것이 있습니다. 레시피는 보낼 곳을 정할 수 없고, 레시피가 더 많은 번호나 앱을 읽게 되어도 폰에서는 이용자가 하나씩 허락해야 켜집니다([recipes/README.md](recipes/README.md)).

## 그 밖의 것

앱의 코드 · 화면과 글 · 권한 · 무엇이 폰 밖으로 나가는지 · 약속([contracts/](contracts/README.md)) · 라이선스 · 앱을 내놓는 일은 관리자가 정합니다.
제안은 이슈로 받고, 추천이 많은 것을 먼저 봅니다. 다만 추천 수로 정해지지는 않습니다.
이 앱이 하지 않기로 한 것은 [기여 안내](CONTRIBUTING.md#받지-않는-것)에 있습니다.

## 정한 것을 적어 두는 곳

정한 것과 그 까닭은 날짜와 함께 [docs/구상.md](docs/구상.md)에 적습니다. 아직 열려 있는 결정도 거기에 있습니다(§11).

## 전용 앱(포크)

코드는 Apache-2.0이라 누구나 이 코드로 자기 앱을 만들 수 있습니다. 그 앱의 일은 그 앱을 만든 사람이 정합니다 — 이 규칙은 이 저장소에만 닿습니다.
전용 앱이 이 저장소의 새 코드를 받아 합칠 때 나는 충돌은 그 앱을 만든 사람이 풉니다.
대신 이 저장소는 전용 앱이 기대는 것을 [약속](contracts/README.md)으로 적어 두고 판 번호를 붙입니다. 지금은 0판이라 바뀔 수 있고, 바꿀 때는 바뀐 점을 적어 알립니다.

## 이 규칙을 바꾸는 일

관리자가 정합니다. 바꾸면 이 파일의 기록에 남습니다.

---

This page says who decides what PickyRelay takes in and what it doesn't, and how.

## Who decides

**The maintainer decides.** There is one maintainer for now. Only the maintainer can merge into the repository, sign the recipe list, and sign and release the app.

**Recipes can also be decided by votes.** A proposal that meets the conditions below is accepted unless the maintainer objects and says why.
The rule is there so that what many people want is not left waiting when the maintainer is busy.

## Two ways a recipe proposal is accepted

A recipe proposal is a pull request that changes the `recipes/` folder: it adds rules for a new bank, card or app, or fixes rules that are there.

1. **The maintainer accepts it.** A proposal that passes the checks can be accepted without waiting for votes.
2. **It is accepted by votes.** It is accepted if the maintainer does not object, with a reason, for **14 days** from the day all three of these are true.
   - It passes the automatic checks.
   - Someone other than the proposer has confirmed, in a reply on the proposal, that the rule also reads a message they received correctly.
     If someone else has contributed the same format separately and the rule reads it, that counts as a confirmation too.
   - It has **5** or more votes.

**Counting votes.** One 👍 on the first post of the proposal is one vote. One for each person, and the proposer's own does not count.
If the pull request was made to settle an issue, the 👍 on that issue are looked at too: the larger of the two numbers counts.

**Objecting.** The maintainer writes the reason on the proposal. These are reasons:

- It contains a message that was really received.
- The licence doesn't fit.
- It makes another message read wrongly.
- It reads more senders or apps than it needs to.
- The votes look like one person using several accounts.

Once the reason is fixed, the proposal can be made again.

**After it is accepted.** The maintainer merges it and puts it in the next recipe list that is released.

Some things do not change this way either. A recipe can't name where to send, and when a recipe starts to read more senders or apps, nothing is turned on until the user allows each one on the phone ([recipes/README.md](recipes/README.md), in Korean).

## Everything else

The maintainer decides about the app's code, its screens and words, its permissions, what leaves the phone, the contracts ([contracts/](contracts/README.md)), the licence, and releases.
Proposals come in as issues, and those with more votes are looked at first. They are not decided by the number of votes.
What this app has decided not to do is in [Contributing](CONTRIBUTING.md#what-we-dont-accept).

## Where decisions are written down

Decisions and the reasons for them are written, with their dates, in [docs/구상.md](docs/구상.md) (in Korean). Decisions that are still open are there too (§11).

## Your own app (a fork)

The code is under Apache-2.0, so anyone can build their own app from it. Whoever makes that app decides about it: these rules reach this repository only.
When a fork takes in new code from this repository, the fork's owner resolves the conflicts.
In return, this repository writes down what a fork relies on as [contracts](contracts/README.md) and numbers their versions. They are at version 0 for now and may change. When they do, the change is written down and announced.

## Changing these rules

The maintainer decides. A change stays in the history of this file.
