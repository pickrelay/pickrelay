// The licence of the font, published next to the pages that use it. The text is the one this repository keeps for
// the app's font (third_party/ibm-plex/LICENSE.txt), under a note that says how the web copy differs.
import licence from '../../../../third_party/ibm-plex/LICENSE.txt?raw'

const note = `Relay Sans and Relay Sans KR, the fonts of this site, are parts of IBM Plex Sans KR
(Copyright © 2017 IBM Corp.): cut down to the letters the pages use, and renamed, as the
licence below asks of modified versions. They are offered under the same licence.

--------------------------------------------------------------------------------

`

export function GET() {
  return new Response(note + licence, { headers: { 'Content-Type': 'text/plain; charset=utf-8' } })
}
