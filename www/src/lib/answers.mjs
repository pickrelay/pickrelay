// What an answer says in plain words, for the data search engines read: everything a reader sees when the question is
// open. Most answers are one text; the one about the app's fingerprint shows the codes and two links as well.
import { PLAY_APP, PLAY_FINGERPRINTS } from '../site.mjs'

const codes = ({ of, until16, since17, two }) =>
  [
    `${of}(${PLAY_APP})`,
    `${until16}: ${PLAY_FINGERPRINTS.until16.join(' ')}`,
    `${since17}(${two}): ${PLAY_FINGERPRINTS.since17.join(' ')}`,
  ].join(' · ')

export const answerOf = ({ a, fingerprints, moreHtml }) =>
  [a, fingerprints && codes(fingerprints), moreHtml && moreHtml.replace(/<[^>]+>/g, '')].filter(Boolean).join(' ')
