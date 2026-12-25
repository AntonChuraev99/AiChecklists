// Run: node --test landing-src/checklists/inline-links.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { renderInlineLinks } from "./inline-links.mjs";

test("turns a gallery-relative link into an anchor and escapes the rest", () => {
  const seen = [];
  const html = renderInlineLinks("A <b> & [the <list>](/checklists/travel/x/) end", (h) => seen.push(h));
  assert.equal(
    html,
    'A &lt;b&gt; &amp; <a href="/checklists/travel/x/" class="text-primary hover:underline">the &lt;list&gt;</a> end'
  );
  assert.deepEqual(seen, ["/checklists/travel/x/"]);
});

test("leaves every other link form as plain text", () => {
  for (const s of [
    "[a](https://evil.example/checklists/)",
    "[a](//evil.example/checklists/)",
    "[a](javascript:alert(1))",
    "[a](/mcp/)",
    "[a](/checklists/../secret)",
    '[a](/checklists/x" onclick="y)',
  ]) {
    assert.ok(!renderInlineLinks(s).includes("<a "), s);
  }
});
