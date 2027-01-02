# How decisions are made

**English** · [한국어](GOVERNANCE.ko.md)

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
- The license doesn't fit.
- It makes another message read wrongly.
- It reads more senders or apps than it needs to.
- The votes look like one person using several accounts.

Once the reason is fixed, the proposal can be made again.

**After it is accepted.** The maintainer merges it and puts it in the next recipe list that is released.

Some things do not change this way either. A recipe can't name where to send, and when a recipe starts to read more senders or apps, nothing is turned on until the user allows each one on the phone ([recipes/README.md](recipes/README.md)).

## Everything else

The maintainer decides about the app's code, its screens and words, its permissions, what leaves the phone, the contracts ([contracts/](contracts/README.md)), the license, and releases.
Proposals come in as issues, and those with more votes are looked at first. They are not decided by the number of votes.
What this app has decided not to do is in [Contributing](CONTRIBUTING.md#what-we-dont-accept).

## Where decisions are written down

Decisions and the reasons for them are written, with their dates, in [the design notes](docs/구상.md) (in Korean). Decisions that are still open are there too (§11).

## Your own app (a fork)

The code is under Apache-2.0, so anyone can build their own app from it. Whoever makes that app decides about it: these rules reach this repository only.
When a fork takes in new code from this repository, the fork's owner resolves the conflicts.
In return, this repository writes down what a fork relies on as [contracts](contracts/README.md) and numbers their versions. They are at version 0 for now and may change. When they do, the change is written down and announced.

## Changing these rules

The maintainer decides. A change stays in the history of this file.
