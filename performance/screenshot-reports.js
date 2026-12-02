// Screenshots of the JMeter HTML reports with headless Google Chrome (puppeteer-core).
//   node screenshot-reports.js <puppeteer-core dir> baseline load stress
// Writes PNGs to performance/screenshots/.
const path = require("path");
const fs = require("fs");
const puppeteer = require(require.resolve("puppeteer-core", { paths: [process.argv[2]] }));

const CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome";
const OUT = path.join(__dirname, "screenshots");
fs.mkdirSync(OUT, { recursive: true });

// Find the bootstrap panel that holds an element, and screenshot it.
async function panel(page, selector, file) {
  await page.waitForSelector(selector, { timeout: 15000 });
  const handle = await page.evaluateHandle((sel) => {
    const el = document.querySelector(sel);
    return el.closest(".panel") || el;
  }, selector);
  await handle.evaluate((el) => el.scrollIntoView());
  await handle.screenshot({ path: path.join(OUT, file) });
  console.log("  ", file);
}

// One image from the top of the first selector's panel to the bottom of the last one.
async function span(page, first, last, file) {
  const box = await page.evaluate((a, b) => {
    const pa = document.querySelector(a).closest(".panel");
    const pb = document.querySelector(b).closest(".panel");
    const ra = pa.getBoundingClientRect(), rb = pb.getBoundingClientRect();
    const left = Math.min(ra.left, rb.left);
    return { x: left + window.scrollX, y: ra.top + window.scrollY, width: Math.max(ra.right, rb.right) - left, height: rb.bottom - ra.top };
  }, first, last);
  await page.screenshot({ path: path.join(OUT, file), clip: box, captureBeyondViewport: true });
  console.log("  ", file);
}

(async () => {
  const browser = await puppeteer.launch({ executablePath: CHROME, headless: true, args: ["--allow-file-access-from-files"] });
  const page = await browser.newPage();
  await page.setViewport({ width: 1500, height: 1000, deviceScaleFactor: 2 });
  for (const s of process.argv.slice(3)) {
    const base = "file://" + path.join(__dirname, `report-${s}`);
    console.log(s);
    await page.goto(`${base}/index.html`, { waitUntil: "load" });
    await new Promise((r) => setTimeout(r, 1500)); // let the tables and pie chart render
    await span(page, "#apdexTable", "#statisticsTable", `${s}-1-dashboard-summary.png`);
    await page.goto(`${base}/content/pages/OverTime.html`, { waitUntil: "load" });
    await new Promise((r) => setTimeout(r, 1500));
    await panel(page, "#flotResponseTimesOverTime", `${s}-2-response-times-over-time.png`);
    await panel(page, "#flotActiveThreadsOverTime", `${s}-4-active-threads-over-time.png`);
    await page.goto(`${base}/content/pages/Throughput.html`, { waitUntil: "load" });
    await new Promise((r) => setTimeout(r, 1500));
    await panel(page, "#flotTransactionsPerSecond", `${s}-3-transactions-per-second.png`);
  }
  await browser.close();
})().catch((e) => { console.error(e); process.exit(1); });
