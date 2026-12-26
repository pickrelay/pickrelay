// The two pieces of code on a page, written out as HTML: the request the app sends for the example, and the few
// lines a server needs to read an alert that no recipe sorts. Values the reader should look at are in <b>…</b>,
// comments in <i>…</i>; the styles make them blue and grey.

const esc = (text) => String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const strong = (text) => `<b>${esc(text)}</b>`
const quiet = (text) => `<i>${esc(text)}</i>`

// The first lines of the request: where it goes and the headers the app adds (contracts/signing.md).
// The signature is only there when a secret key is set, and its value is long: the page shows where it goes.
export function requestHead(example) {
  return [
    `POST ${example.address}`,
    'Content-Type: application/json',
    `Idempotency-Key: ${example.eventId}`,
    `X-PickyRelay-Timestamp: ${example.timestamp}`,
    'X-PickyRelay-Signature: v1=…',
  ]
    .map(esc)
    .join('\n')
}

const inline = (value) => {
  if (value === null || typeof value !== 'object') return JSON.stringify(value)
  const fields = Object.entries(value).map(([name, one]) => `${JSON.stringify(name)}: ${inline(one)}`)
  return fields.length ? `{ ${fields.join(', ')} }` : '{}'
}

// The body of the request as JSON, laid out for reading: the part that carries the alert (`parsed` when a recipe
// read it, `raw` when it goes out as it arrived) one field to a line, and the fields named in `picked` strong.
export function requestBody(body, picked) {
  const lines = ['{']
  const names = Object.keys(body)
  const open = 'parsed' in body ? 'parsed' : 'raw'
  names.forEach((name, index) => {
    const comma = index === names.length - 1 ? '' : ','
    if (name !== open) {
      lines.push(`  ${esc(JSON.stringify(name))}: ${esc(inline(body[name]))}${comma}`)
      return
    }
    lines.push(`  ${esc(JSON.stringify(name))}: {`)
    const fields = Object.entries(body[name])
    fields.forEach(([field, value], at) => {
      const shown = picked.includes(field) ? strong(inline(value)) : esc(inline(value))
      lines.push(`    ${esc(JSON.stringify(field))}: ${shown}${at === fields.length - 1 ? '' : ','}`)
    })
    lines.push(`  }${comma}`)
  })
  lines.push('}')
  return lines.join('\n')
}

// the longest line of code that fits the block on a wide screen
const WIDTH = 64

// A server that reads the alert itself: one regular expression and what it finds. `names` are the names the code
// gives to what the expression finds, in order. `alert` is the text it reads, shown as a comment; a page whose
// example is already on screen leaves it out.
export function snippet({ alertLabel, alert, pattern, found, names = ['amount', 'name'] }) {
  const lines = []
  if (alert) lines.push(quiet(`// ${alertLabel}`), quiet(`// ${JSON.stringify(alert)}`))
  const call = `    markAsPaid(${names.join(', ')})`
  const values = `// ${found.map((value) => JSON.stringify(value)).join(', ')}`
  // what was found is said beside the call; when that line would run out of the block, above it
  const beside = `${call}   ${values}`.length <= WIDTH
  lines.push(
    esc("app.post('/hook', (req, res) => {"),
    '  const { raw } = req.body',
    '  const hit = raw.text.match(',
    `    ${strong(pattern)}`,
    '  )',
    '  if (hit) {',
    `    const [, ${esc(names.join(', '))}] = hit`,
    ...(beside ? [`${esc(call)}   ${quiet(values)}`] : [`    ${quiet(values)}`, esc(call)]),
    '  }',
    '  res.sendStatus(200)',
    '})',
  )
  return lines.join('\n')
}
