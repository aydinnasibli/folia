// Talking to the reader screen. The native screen calls window.__folia(message)
// (evaluateJavaScript / evaluateJavascript); the page answers through the
// message handler each platform installs: webkit.messageHandlers.folia on iOS,
// the FoliaHost JavaScript interface on Android.

import type { FromPage, ToPage } from './protocol';

type Poster = { postMessage(data: string): void };
type Host = { webkit?: { messageHandlers?: { folia?: Poster } }; FoliaHost?: Poster; __folia?: (m: ToPage) => void };

export function send(m: FromPage) {
  const host = window as unknown as Host;
  const data = JSON.stringify(m);
  if (host.webkit?.messageHandlers?.folia) host.webkit.messageHandlers.folia.postMessage(data);
  else host.FoliaHost?.postMessage(data);
}

export function listen(handle: (m: ToPage) => void) {
  (window as unknown as Host).__folia = (m) => {
    try {
      handle(m);
    } catch (e) {
      send({ t: 'error', message: e instanceof Error ? `${e.message}\n${e.stack ?? ''}` : String(e) });
    }
  };
  window.addEventListener('error', (e) => send({ t: 'error', message: `${e.message} (${e.filename}:${e.lineno})` }));
  window.addEventListener('unhandledrejection', (e) => send({ t: 'error', message: String((e as PromiseRejectionEvent).reason) }));
}
