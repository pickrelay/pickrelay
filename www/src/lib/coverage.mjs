// Turns a recipe of this repository into the rows of the coverage table: for each bank, the numbers and the apps
// the recipe reads, and whether an alert goes out sorted into fields ("parsed") or as the original text ("raw").
// The table is made from the recipe file itself, so it cannot say more than the app does.

export const isSorted = (source) => source.readiness === 'parsed'

// A Korean service number the way people write it: 15882100 → 1588-2100. Other numbers stay as the recipe has them.
export const dashed = (from) => from.replace(/^(\d{4})(\d{4})$/, '$1-$2')

const all = (recipe) => [...(recipe.sources.sms ?? []), ...(recipe.sources.push ?? [])]

// The banks of the recipe that have at least one number or app whose alerts are sorted into fields.
export function sortedIds(recipe) {
  return new Set(all(recipe).filter(isSorted).map((source) => source.institution))
}

export function sortedBanks(recipe) {
  const ready = sortedIds(recipe)
  return recipe.institutions.filter((bank) => ready.has(bank.id)).length
}

// Numbers that are read the same way share a line; every app has its own.
function joined(sources) {
  const lines = []
  for (const one of sources) {
    const last = lines.at(-1)
    if (last && last.sorted === one.sorted) last.name += ` · ${one.name}`
    else lines.push({ ...one })
  }
  return lines
}

export function bankTable(recipe, lang) {
  const of = (list, id) => (list ?? []).filter((source) => source.institution === id)
  return recipe.institutions.map((bank) => ({
    name: bank.name[lang] ?? bank.name.en,
    texts: joined(of(recipe.sources.sms, bank.id).map((source) => ({ name: dashed(source.from), sorted: isSorted(source) }))),
    apps: of(recipe.sources.push, bank.id).map((source) => ({ name: source.label, sorted: isSorted(source) })),
  }))
}
