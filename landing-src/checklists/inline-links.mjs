// Safe inline markup for guide text: `[text](/checklists/...)` becomes an internal
// link. Only relative gallery paths made of [A-Za-z0-9_-/] are accepted; anything
// else (external URL, other path, "..", query, raw HTML) stays escaped plain text.

const escHtml = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");

const LINK = /\[([^\[\]]+)\]\((\/checklists\/(?:[A-Za-z0-9_-]+\/)*[A-Za-z0-9_-]*)\)/g;

export function renderInlineLinks(text, onLink = () => {}) {
  const src = String(text);
  let out = "";
  let last = 0;
  for (const m of src.matchAll(LINK)) {
    const [whole, label, href] = m;
    onLink(href);
    out += escHtml(src.slice(last, m.index));
    out += `<a href="${href}" class="text-primary hover:underline">${escHtml(label)}</a>`;
    last = m.index + whole.length;
  }
  return out + escHtml(src.slice(last));
}
