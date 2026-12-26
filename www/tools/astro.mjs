// Runs Astro for this site the same way on every computer (macOS, Linux, Windows): usage reports to Astro off,
// and one extra command, `test-build`, that builds the pages into dist-test/ at the address the tests expect.
//
//   node tools/astro.mjs dev | build | preview | test-build
import { spawnSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('..', import.meta.url))
// Astro's own command, wherever this version of Astro keeps it
const packageFile = new URL('../node_modules/astro/package.json', import.meta.url)
const astro = fileURLToPath(new URL(JSON.parse(readFileSync(packageFile, 'utf8')).bin.astro, packageFile))
const [command, ...rest] = process.argv.slice(2)
const env = { ...process.env, ASTRO_TELEMETRY_DISABLED: '1' }

let args = [command, ...rest]
if (command === 'test-build') {
  // an address that can never be a real site (.test is kept for testing), so a test build is never taken for one
  env.PICKYRELAY_SITE_URL = 'https://pickyrelay.test'
  args = ['build', '--outDir', 'dist-test', ...rest]
}

const done = spawnSync(process.execPath, [astro, ...args], { cwd: root, env, stdio: 'inherit' })
process.exit(done.status ?? 1)
