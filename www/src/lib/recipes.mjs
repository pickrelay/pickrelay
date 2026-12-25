// The recipes of this repository that the pages show. They are read from the files the app itself is built from,
// so a name, a bank or a number on a page is the one in the app.
import bank from '../../../recipes/kr/bank/recipe.json' with { type: 'json' }
import card from '../../../recipes/kr/card/recipe.json' with { type: 'json' }
import messenger from '../../../recipes/global/messenger/recipe.json' with { type: 'json' }

export { bank, card, messenger }

// What the first screen of the app suggests in South Korea, in the app's order.
export const suggested = [bank, card, messenger]
