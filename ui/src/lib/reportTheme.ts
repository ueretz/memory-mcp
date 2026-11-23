/**
 * Reports and boards follow the Artifacts convention of a `data-theme="dark"/"light"` attribute on
 * the root <html> overriding prefers-color-scheme. Stamping it from the dashboard's own theme means
 * there's exactly one theme control in the whole interface. Has no visible effect on a page that
 * never implements the convention.
 *
 * Scoped to the <html ...> tag's own attribute list, not a blind whole-document string search -
 * a naive `/data-theme=/.test(html)` matches the page's own CSS (`:root[data-theme="dark"]`
 * selectors are common in these templates), so a bare `.replace()` would silently rewrite the
 * CSS selector instead of the tag, leaving <html> without the attribute.
 */
export function withTheme(html: string, dark: boolean): string {
  const theme = dark ? 'dark' : 'light'
  const stamped = html.replace(/<html([^>]*)>/i, (_fullMatch, attrs: string) =>
    /data-theme="[^"]*"/.test(attrs)
      ? `<html${attrs.replace(/data-theme="[^"]*"/, `data-theme="${theme}"`)}>`
      : `<html${attrs} data-theme="${theme}">`,
  )
  return forceColorScheme(stamped, theme)
}

/** Always true / always false media features, standing in for a resolved prefers-color-scheme. */
const MEDIA_TRUE = '(min-width: 0px)'
const MEDIA_FALSE = '(max-width: 0px) and (min-width: 1px)'

/**
 * A page inside the iframe sees the OS theme through `prefers-color-scheme`, not the dashboard's
 * toggle, and many pages (the Lumo board among them) theme only through that media query. Resolve
 * every `(prefers-color-scheme: dark|light)` - in CSS and in `matchMedia(...)` strings alike - to
 * an always-true or always-false feature for the dashboard's current theme, and pin the root
 * `color-scheme` so form controls and scrollbars follow too. Pages that use `data-theme` are
 * unaffected beyond that.
 */
function forceColorScheme(html: string, theme: 'dark' | 'light'): string {
  const resolved = html.replace(/\(\s*prefers-color-scheme\s*:\s*(dark|light)\s*\)/gi, (_match, scheme: string) =>
    scheme.toLowerCase() === theme ? MEDIA_TRUE : MEDIA_FALSE,
  )
  const pin = `<style>:root{color-scheme:${theme} !important}</style>`
  return /<\/head>/i.test(resolved) ? resolved.replace(/<\/head>/i, `${pin}</head>`) : pin + resolved
}

/**
 * Sandbox for a project board: scripts for its charts, and links the board's author marked
 * `target="_top"`/`_blank` (to its stage pages) may navigate on a user click. No same-origin, so
 * the board can't reach the dashboard's API or storage.
 */
export const BOARD_SANDBOX = 'allow-scripts allow-popups allow-popups-to-escape-sandbox allow-top-navigation-by-user-activation'
