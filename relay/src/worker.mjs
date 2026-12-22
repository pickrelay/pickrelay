// Cloudflare Workers runs this file. Everything the relay does is in relay.mjs, which knows nothing of Cloudflare.
import { handle } from './relay.mjs'

export default {
  fetch(request, env) {
    return handle(request, env)
  },
}
