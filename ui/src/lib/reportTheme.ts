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
  return html.replace(/<html([^>]*)>/i, (_fullMatch, attrs: string) =>
    /data-theme="[^"]*"/.test(attrs)
      ? `<html${attrs.replace(/data-theme="[^"]*"/, `data-theme="${theme}"`)}>`
      : `<html${attrs} data-theme="${theme}">`,
  )
}

/**
 * Sandbox for a project board: scripts for its charts, and links the board's author marked
 * `target="_top"`/`_blank` (to its stage pages) may navigate on a user click. No same-origin, so
 * the board can't reach the dashboard's API or storage.
 */
export const BOARD_SANDBOX = 'allow-scripts allow-popups allow-popups-to-escape-sandbox allow-top-navigation-by-user-activation'
