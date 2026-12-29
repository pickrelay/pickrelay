// Facts every page shares. Addresses outside this site are written once, here.

export const NAME = 'PickyRelay'

export const REPO_URL = 'https://github.com/pickyrelay/pickyrelay'

// The status table of the project site: made every day from the recipes and the open contributions (site/README.md).
export const STATUS_URL = 'https://pickyrelay.github.io/pickyrelay/status/'

// The app on Google Play. It is not open in every country: a page leads here only when its country says so
// (`onPlay` in countries/). That edition reads app notifications only; the one that reads texts too is not out yet.
export const PLAY_URL = 'https://play.google.com/store/apps/details?id=io.github.pickyrelay.play'

export const LINKS = {
  contracts: `${REPO_URL}/tree/main/contracts`,
  contribution: `${REPO_URL}/blob/main/contracts/contribution.md`,
  recipes: `${REPO_URL}/tree/main/recipes`,
  www: `${REPO_URL}/tree/main/www`,
}

// The oldest Android the app runs on (minSdk 26 in app/build.gradle.kts).
export const MIN_ANDROID = '8.0'
