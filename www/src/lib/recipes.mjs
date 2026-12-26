// The recipes of this repository that the pages show. They are read from the files the app itself is built from,
// so a name, a bank or a number on a page is the one in the app.
import list from '../../../recipes/list.json' with { type: 'json' }
import bank from '../../../recipes/kr/bank/recipe.json' with { type: 'json' }
import card from '../../../recipes/kr/card/recipe.json' with { type: 'json' }
import messenger from '../../../recipes/global/messenger/recipe.json' with { type: 'json' }

export { bank, card, messenger }

// Every recipe of the list, in the order of the list (recipes/list.json).
const files = { 'kr/bank': bank, 'kr/card': card, 'global/messenger': messenger }

export const all = list.recipes.map((path) => {
  if (!files[path]) throw new Error(`recipes/${path} is in the list and is not read here: add it to src/lib/recipes.mjs`)
  return files[path]
})

// What the app's first screen suggests on a phone of a country: the recipes of that country first, then the ones
// for every country (SampleRecipes.of in the app). A country without recipes of its own gets only the second kind.
export const suggestedIn = (code) => [
  ...all.filter((recipe) => recipe.country.includes(code)),
  ...all.filter((recipe) => recipe.country.length === 0),
]
