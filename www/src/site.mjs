// Facts every page shares. Addresses outside this site are written once, here.

export const NAME = 'PickyRelay'

export const REPO_URL = 'https://github.com/pickyrelay/pickyrelay'

// The status table of the project site: made every day from the recipes and the open contributions (site/README.md).
export const STATUS_URL = 'https://pickyrelay.github.io/pickyrelay/status/'

// The app on Google Play. It is not open in every country: a page leads here only when its country says so
// (`onPlay` in countries/). That edition reads app notifications only; the one that reads texts too is not out yet.
export const PLAY_APP = 'io.github.pickyrelay.play'
export const PLAY_URL = `https://play.google.com/store/apps/details?id=${PLAY_APP}`

// The fingerprints (SHA-256) of the app that comes from Google Play: Google signs it, with keys of its own. A phone with
// Android 17 or later looks at two keys and an older one at another, so all three are written on the page: with one of
// them left out, the real app would look like a fake one on some phones. They were read from the installed app; the
// table is in docs/내놓기.md §9, and a test holds these against it and against README.md.
export const PLAY_FINGERPRINTS = {
  until16: ['CF:D9:76:97:EF:5A:02:FD:D2:51:02:F5:16:55:3F:73:63:A0:4D:DA:85:8C:F0:5C:0B:69:71:CB:BE:DE:3B:D7'],
  since17: [
    'F3:D6:9F:75:44:48:1D:84:A3:50:35:D8:A1:2E:61:C4:DC:63:EF:9A:80:D8:B9:23:27:00:0B:F2:4D:1C:AA:88',
    '5E:75:77:C6:7C:55:8F:72:BB:E3:42:F1:9A:45:CB:20:E1:B0:4F:CC:9B:AC:11:09:60:AD:57:C9:25:17:40:34',
  ],
}

export const LINKS = {
  contracts: `${REPO_URL}/tree/main/contracts`,
  contribution: `${REPO_URL}/blob/main/contracts/contribution.md`,
  recipes: `${REPO_URL}/tree/main/recipes`,
  www: `${REPO_URL}/tree/main/www`,
  readme: `${REPO_URL}#readme`,
  // the app that shows the fingerprint of any app on the phone; it is not on Google Play
  appVerifier: 'https://github.com/soupslurpr/AppVerifier',
}

// The oldest Android the app runs on (minSdk 26 in app/build.gradle.kts).
export const MIN_ANDROID = '8.0'
