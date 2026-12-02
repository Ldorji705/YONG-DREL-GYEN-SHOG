// Renders the saved JMeter console output (console-<scenario>.txt, written by run-scenario.sh with tee)
// in a terminal-style page and screenshots it with headless Chrome. The text is the real output, unedited.
//   node screenshot-console.js <puppeteer-core dir> load
const path = require("path");
const fs = require("fs");
const puppeteer = require(require.resolve("puppeteer-core", { paths: [process.argv[2]] }));
const scenario = process.argv[3] || "load";
const text = fs.readFileSync(path.join(__dirname, `console-${scenario}.txt`), "utf8");
const esc = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;");
const cmd = `$ ./run-scenario.sh ${scenario}    # jmeter -n -t lottery-test-plan.jmx -l results-${scenario}.jtl -e -o report-${scenario}/`;
const html = `<!doctype html><meta charset="utf-8"><style>
body{margin:0;background:#1e1e1e}
.win{margin:16px;border-radius:10px;overflow:hidden;box-shadow:0 8px 30px #0008;width:max-content}
.bar{background:#3a3a3a;padding:9px 12px;font:13px -apple-system,sans-serif;color:#ccc}
.bar i{display:inline-block;width:12px;height:12px;border-radius:50%;margin-right:7px;vertical-align:middle}
pre{margin:0;padding:14px 16px;background:#111;color:#e6e6e6;font:13px/1.45 Menlo,monospace}
.p{color:#7ee787}</style>
<div class="win"><div class="bar"><i style="background:#ff5f57"></i><i style="background:#febc2e"></i><i style="background:#28c840"></i>
&nbsp; performance — zsh</div><pre><span class="p">${esc(cmd)}</span>\n${esc(text)}</pre></div>`;
(async () => {
  const browser = await puppeteer.launch({ executablePath: "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", headless: true });
  const page = await browser.newPage();
  await page.setViewport({ width: 1400, height: 800, deviceScaleFactor: 2 });
  await page.setContent(html);
  const el = await page.$(".win");
  const out = path.join(__dirname, "screenshots", `${scenario}-5-terminal-summary.png`);
  await el.screenshot({ path: out });
  await browser.close();
  console.log("wrote", out);
})();
