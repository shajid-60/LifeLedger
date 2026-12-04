// Navigation shared by the views; app.js registers the renderer.
let rerender = () => {};

export function setRenderer(fn) {
  rerender = fn;
}

/** Goes to a "#/..." address; re-renders when it is already the current one. */
export function navigate(to) {
  if (location.hash === to) rerender();
  else location.hash = to;
}

/** Re-renders the current page, e.g. after a change. */
export function reload() {
  rerender();
}
