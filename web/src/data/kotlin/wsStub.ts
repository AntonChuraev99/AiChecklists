// Stand-in for the Node `ws` package. Ktor's JS client only reaches `import('ws')` on Node, where
// `WebSocket` is not a global; in the browser that branch never runs. Aliased in vite.config.ts so
// the bundler does not try to resolve a Node-only package.
export default class NodeWebSocketUnavailable {
  constructor() {
    throw new Error('The `ws` package is Node-only; the browser uses the global WebSocket.');
  }
}
