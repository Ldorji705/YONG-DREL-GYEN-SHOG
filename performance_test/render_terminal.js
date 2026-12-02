// Renders real, unedited command output (a text file) as a terminal-window PNG with headless Chrome.
// Used where macOS blocks screen capture. Lines starting with "$ " are shown as the typed command.
//   node render_terminal.js <puppeteer-core dir> <input.txt> <output.png> [title]
const fs = require("fs");
const puppeteer = require(require.resolve("puppeteer-core", { paths: [process.argv[2]] }));
const [, , , input, output, title = "zsh — performance_test"] = process.argv;
const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;");
const body = fs.readFileSync(input, "utf8").replace(/\x1b\[[0-9;]*m/g, "").split("\n")
  .map((l) => (l.startsWith("$ ") ? `<span class="c">${esc(l)}</span>` : esc(l))).join("\n");
const html = `<!doctype html><meta charset="utf-8"><style>
body{margin:0;background:#1e1e1e}.w{margin:16px;border-radius:10px;overflow:hidden;width:max-content;box-shadow:0 8px 30px #0008}
.b{background:#3a3a3a;padding:9px 12px;font:13px -apple-system,sans-serif;color:#ccc}.b i{display:inline-block;width:12px;height:12px;border-radius:50%;margin-right:7px;vertical-align:middle}
pre{margin:0;padding:14px 16px;background:#111;color:#e6e6e6;font:13px/1.45 Menlo,monospace}.c{color:#7ee787;font-weight:bold}</style>
<div class="w"><div class="b"><i style="background:#ff5f57"></i><i style="background:#febc2e"></i><i style="background:#28c840"></i>&nbsp; ${esc(title)}</div><pre>${body}</pre></div>`;
(async () => {
  const b = await puppeteer.launch({ executablePath: "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", headless: true });
  const pg = await b.newPage();
  await pg.setViewport({ width: 1400, height: 800, deviceScaleFactor: 2 });
  await pg.setContent(html);
  await (await pg.$(".w")).screenshot({ path: output });
  await b.close();
  console.log("wrote", output);
})();
