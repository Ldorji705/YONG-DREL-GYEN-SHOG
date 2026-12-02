// Screenshots of the four JMeter HTML reports with headless Google Chrome (puppeteer-core).
//   node screenshot_reports.js <puppeteer-core dir>
// 16-19: Statistics table per run. 20-27: Response Times Over Time + Transactions Per Second per run.
const path = require("path");
const puppeteer = require(require.resolve("puppeteer-core", { paths: [process.argv[2]] }));
const RUNS = ["baseline", "moderate", "higher", "stress"];
const OUT = path.join(__dirname, "screenshots");
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

async function shot(page, selector, file) {
  await page.waitForSelector(selector, { timeout: 15000 });
  const h = await page.evaluateHandle((s) => document.querySelector(s).closest(".panel") || document.querySelector(s), selector);
  await h.evaluate((e) => e.scrollIntoView());
  await h.screenshot({ path: path.join(OUT, file) });
  console.log(file);
}

(async () => {
  const b = await puppeteer.launch({ executablePath: "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", headless: true, args: ["--allow-file-access-from-files"] });
  const pg = await b.newPage();
  await pg.setViewport({ width: 1500, height: 1000, deviceScaleFactor: 2 });
  let n = 16;
  for (const r of RUNS) {
    await pg.goto("file://" + path.join(__dirname, "reports", r, "index.html"), { waitUntil: "load" }); await wait(1500);
    await shot(pg, "#statisticsTable", `${n++}-${r}-statistics.png`);
  }
  for (const r of RUNS) {
    const base = "file://" + path.join(__dirname, "reports", r, "content", "pages");
    await pg.goto(`${base}/OverTime.html`, { waitUntil: "load" }); await wait(1500);
    await shot(pg, "#flotResponseTimesOverTime", `${n++}-${r}-response-times-over-time.png`);
    await pg.goto(`${base}/Throughput.html`, { waitUntil: "load" }); await wait(1500);
    await shot(pg, "#flotTransactionsPerSecond", `${n++}-${r}-transactions-per-second.png`);
  }
  await b.close();
})().catch((e) => { console.error(e); process.exit(1); });
