// Real-browser coverage for the simak page and its service worker.
//
// A service worker cannot be registered in Node and jsdom has no
// ServiceWorkerContainer, so the worker's install, activate and fetch paths and
// the page code that talks to it are invisible to the Node tests. This runs the
// page over HTTP on localhost (a worker needs a secure origin, and localhost
// counts), waits for the worker to activate, and takes V8 coverage from the
// page target and from the worker target.
//
// The page is plain scripts under docs/, so a script's URL is its source file:
// no bundle and no source map between the browser and the figure.
//
// The drive follows a person through the page (star a session, open its note,
// type in it, switch tabs) and then follows a deploy: a new worker replacing an
// old one, a deploy missing a precached asset, and a deploy with no worker
// script at all. Those last two are the worker's and the page's failure
// guards, and without a broken deploy to serve they never run.
//
// One line has no route from the UI at all: app.js's `if (!day) return`, which
// needs a tab whose id names no day, and the tabs are fixed in index.html.
//
// Usage: node tools/browser-coverage.cjs [--out coverage-browser.json]
'use strict';

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const { collect } = require('./v8-coverage.cjs');

const ROOT = path.join(__dirname, '..');
const DOCS = path.join(ROOT, 'docs');
const TYPES = {
  '.js': 'text/javascript',
  '.css': 'text/css',
  '.html': 'text/html',
  '.json': 'application/json',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.webmanifest': 'application/manifest+json',
};

// A broken deploy, set by the drive for the next pass and cleared again: an asset the
// precache cannot fetch, or no worker script at all.
const faults = { failPrecache: null, failWorkerScript: false };

function serve(dir) {
  const server = http.createServer((req, res) => {
    const url = decodeURIComponent(req.url.split('?')[0]);
    if (faults.failWorkerScript && url === '/sw.js') {
      res.statusCode = 404;
      return res.end('not found');
    }
    if (faults.failPrecache && url === faults.failPrecache) {
      res.statusCode = 404;
      return res.end('not found');
    }
    let file = path.join(dir, url === '/' ? 'index.html' : url);
    if (!file.startsWith(dir)) {
      res.statusCode = 403;
      return res.end('no');
    }
    if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) {
      res.statusCode = 404;
      return res.end('not found');
    }
    res.setHeader('content-type', TYPES[path.extname(file)] || 'application/octet-stream');
    res.end(fs.readFileSync(file));
  });
  return new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve(server)));
}

async function drive({ cdp, sessionId, sleep }) {
  const evaluate = (expression) =>
    cdp
      .send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true }, sessionId)
      .then((r) => r.result.value);
  const reload = async (ms) => {
    await cdp.send('Page.reload', {}, sessionId).catch(() => {});
    await sleep(ms);
  };
  const unregister = () =>
    evaluate(`(async () => {
      const reg = await navigator.serviceWorker.getRegistration();
      if (reg) await reg.unregister();
      return true;
    })()`);

  await sleep(2000);
  // The worker the page registers has to reach "activated" before anything below asks it for a
  // response.
  const workerState = await evaluate(`(async () => {
    if (!navigator.serviceWorker) return 'no service worker support';
    const reg = await navigator.serviceWorker.ready;
    return reg.active ? 'active' : 'no active worker';
  })()`);
  if (workerState !== 'active') throw new Error(`simak coverage: no active worker (${workerState})`);
  await sleep(500);

  // The worker's fetch handler, while the page is controlled: a precached asset is answered from
  // the cache, a same-origin GET that was never precached falls through to the network and is put
  // in the cache (sw.js itself is not in ASSETS), and a non-GET returns without responding.
  await evaluate(`Promise.all([
    fetch('/style.css').then((r) => r.status),
    fetch('/sw.js').then((r) => r.status),
    fetch('/', { method: 'POST' }).then((r) => r.status).catch(() => 'rejected'),
  ])`);
  await sleep(1000);

  // Everything below reloads the page, and a reload throws away what the page's own scripts did
  // before it: V8 keeps one coverage entry per script URL and it carries the last compilation's
  // counts. So the deploy passes run first and the page's own controls run last, on the final
  // load.

  // A deploy: the old worker is gone and its cache is still on the device. The new worker
  // installs, its activate deletes the cache it did not make, and claiming the page fires
  // controllerchange, which reloads once.
  await unregister();
  await evaluate(`caches.open('simak-v0.3.1').then(() => true)`);
  await reload(4000);

  // A deploy missing a precached asset: the precache fetch fails, install throws, and the worker
  // never activates.
  await unregister();
  faults.failPrecache = '/style.css';
  await reload(4000);
  faults.failPrecache = null;

  // And a deploy with no worker script at all: registration rejects, and the page carries on
  // without an offline cache.
  faults.failWorkerScript = true;
  await reload(3000);
  faults.failWorkerScript = false;

  // The last load is a normal one, so the page's own controls are what the final compilation
  // records: star a session, open its note, type in it, then switch tabs. The star is saved
  // before the last Day 1 render, so that render draws the starred state.
  await reload(4000);
  const driven = await evaluate(`(() => {
    const first = document.querySelector('#content .session');
    if (!first) return 'no sessions on day 1';
    first.querySelector('button.toggle').click();
    first.click();
    const area = first.querySelector('textarea');
    area.click();
    area.value = 'A note that stays on this device';
    area.dispatchEvent(new Event('input', { bubbles: true }));
    const tab = (name) => document.querySelector('#tabs button[data-tab="' + name + '"]').click();
    tab('day2');
    tab('guide');
    tab('day1');
    return document.querySelectorAll('#content .session').length;
  })()`);
  if (driven === 'no sessions on day 1') throw new Error('simak coverage: day 1 rendered no sessions');
  await sleep(500);

  // A legacy card is drawn only while it still carries saved state, so give it the star the app
  // itself would have written, then render that day again.
  await evaluate(`(() => {
    localStorage.setItem('simak:star:d2-1430', '1');
    document.querySelector('#tabs button[data-tab="day2"]').click();
    return document.querySelectorAll('#content .session').length;
  })()`);
  await sleep(500);
}

async function main() {
  const outIndex = process.argv.indexOf('--out');
  const outFile = outIndex > -1 ? process.argv[outIndex + 1] : path.join(ROOT, 'coverage-browser.json');
  const server = await serve(DOCS);
  const origin = `http://127.0.0.1:${server.address().port}`;
  try {
    const result = await collect({
      url: `${origin}/`,
      origin,
      settleMs: 2000,
      setup: drive,
      workerCoverage: true,
    });

    // The drive reloads the page (an update reloads it by itself), and V8 keeps one entry per
    // compilation of a script, so merge by file and by range: a range counts once, and it is
    // covered if any compilation ran it.
    const byFile = new Map();
    for (const script of result.scripts) {
      const parsed = new URL(script.url);
      if (parsed.origin !== origin) continue;
      const file = path.join(DOCS, parsed.pathname);
      if (!fs.existsSync(file)) continue;
      const ranges = byFile.get(file) || new Map();
      for (const fn of script.functions) {
        // A function's own range and a nested function's range can cover the same offsets, so
        // the function has to be part of the key or two ranges collapse into one.
        const owner = `${fn.functionName}@${fn.ranges[0].startOffset}`;
        for (const range of fn.ranges) {
          const key = `${owner}:${range.startOffset}:${range.endOffset}`;
          ranges.set(key, (ranges.get(key) || 0) + range.count);
        }
      }
      byFile.set(file, ranges);
    }
    const files = [];
    for (const [file, ranges] of byFile) {
      let covered = 0;
      for (const count of ranges.values()) if (count > 0) covered += 1;
      files.push({ file: path.relative(ROOT, file), covered, total: ranges.size });
    }
    files.sort((a, b) => a.file.localeCompare(b.file));
    const covered = files.reduce((n, f) => n + f.covered, 0);
    const total = files.reduce((n, f) => n + f.total, 0);

    fs.writeFileSync(outFile, JSON.stringify({ scripts: result.scripts, files }, null, 1));
    console.log(`browser coverage: ${files.length} files (page and worker), ranges ${covered}/${total}`);
    for (const f of files) console.log(`  ${f.file} ${f.covered}/${f.total}`);
    if (result.consoleErrors.length) {
      console.log(`  page errors: ${result.consoleErrors.slice(0, 3).join(' | ')}`);
    }
    if (result.workerErrors && result.workerErrors.length) {
      console.log(`  worker errors: ${result.workerErrors.join(' | ')}`);
    }
    console.log(`  written to ${outFile}`);
    return 0;
  } finally {
    server.close();
  }
}

main().then(
  (code) => {
    process.exitCode = code;
  },
  (err) => {
    console.error(`browser coverage failed: ${err.stack || err.message}`);
    process.exitCode = 1;
  }
);
