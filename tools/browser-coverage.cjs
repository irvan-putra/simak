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

function serve(dir) {
  const server = http.createServer((req, res) => {
    const url = decodeURIComponent(req.url.split('?')[0]);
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
    cdp.send('Runtime.evaluate', { expression, awaitPromise: true }, sessionId);
  await sleep(2000);
  // Wait for the worker the page registers to reach "activated", then ask it
  // for a cached response so its fetch handler runs at least once.
  await evaluate(`(async () => {
    if (!navigator.serviceWorker) return 'no service worker support';
    const reg = await navigator.serviceWorker.ready;
    return reg.active ? 'active' : 'no active worker';
  })()`);
  await sleep(1500);
  await evaluate(`fetch(location.href, { cache: 'reload' }).then(() => true).catch(() => false)`);
  await sleep(1500);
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

    const files = [];
    for (const script of result.scripts) {
      const parsed = new URL(script.url);
      if (parsed.origin !== origin) continue;
      const file = path.join(DOCS, parsed.pathname);
      if (!fs.existsSync(file)) continue;
      let covered = 0;
      let total = 0;
      for (const fn of script.functions) {
        for (const range of fn.ranges) {
          total += 1;
          if (range.count > 0) covered += 1;
        }
      }
      files.push({ file: path.relative(ROOT, file), covered, total });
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
