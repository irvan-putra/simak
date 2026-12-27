# Coverage

Two figures, two harnesses, and neither is a total to compare across changes.

## The JVM gate

`tools/coverage-gate.py` over the JaCoCo report requires 100% of instructions, branches,
functions and lines, with no exclusions. The Android suite is the gate; `ci/record-coverage.sh`
records every run's point in `coverage-history.json`.

## The per-function table is a hint

The gate reads the total. A per-function table from this harness is a hint, not proof: a zero can
mean the line never ran, or that the compilation which ran it was not kept by the collector. In
sahut, one of five zeros checked by hand was the second kind - the drive asserted the sentence the
line produces, and the report still read zero. Read a zero as a question to answer, never as a gap
to fill, and compare per function between two runs rather than two totals.

## Browser coverage

`tools/browser-coverage.cjs` measures the page and its service worker in headless Chrome. Node
cannot register a worker and jsdom has no `ServiceWorkerContainer`, so the worker's install,
activate and fetch paths and the page code that talks to it have no fake to stand in for them.
`tools/v8-coverage.cjs` is the CDP collector; it launches Chrome itself and needs no puppeteer or
playwright.

```sh
node tools/browser-coverage.cjs          # writes coverage-browser.json
node tools/v8-coverage.test.cjs          # proves the collector against a real browser
```

Read the figure per file. The total is not comparable across changes: V8 records coverage only for
the functions a page entered, so a drive that reaches one more path moves every denominator in the
run.

Current figure: **app.js 47/47, data.js 3/3, sw.js 20/20 - 70/70** (ranges covered/total), and the
CI job gates it: `tools/browser-coverage-gate.py` fails unless every range the report names is
covered, and a missing report is a failure rather than "not measured yet".

### What it drives

The page's own controls: star a session, unstar it, open its note, close it, type in it, Day 2,
Guide, back to Day 1, and a legacy card that still carries saved state. The worker's fetch handler
on a cache hit, on a cache miss that is then cached, and on a non-GET. Then four deploys: a new
worker replacing one whose cache is still on the device (which reloads the page once through
`controllerchange`), a deploy missing a precached asset, a deploy with no worker script at all
(registration rejects and the page carries on), and a deploy whose `data.js` lost a day the tabs
still offer (the guard in `renderDay` returns and the page shows nothing rather than throwing).

### Two traps this harness had to get past

**A reload throws away the compilation that ran before it.** V8 reports one entry per script and,
once the context that ran it is gone, nothing. So a page that reloads itself has to be measured in
pieces: the drive takes a coverage snapshot between phases and the collector merges them by range,
so a range counts if any compilation ran it. Taking one figure at the end of a drive that reloads
five times reports only the last load, which read 39/45 while the code was in fact at 68/70.

**The page reloads itself on a controllerchange, and that reload takes the handler with it.** A
breakpoint on the `location.reload()` line pauses the page there: the handler has run, the page has
not gone, and the collector snapshots and resumes so the reload still happens for real.

**A worker's cache outlives its registration.** A pass that changes what the server serves starts
by unregistering the worker and deleting its caches, or the page answers from the old copy and the
pass measures nothing.

The deploy that loses a day runs as its own browser (`driveMissingDay`): a worker that claims the
page reloads it, and the reload would take the guard's run with it, so that run is served no
worker script at all and the page stays still long enough to be measured.

The reload itself is a listener that takes itself off before reloading:

```js
function reloadOnce() {
  navigator.serviceWorker.removeEventListener('controllerchange', reloadOnce);
  location.reload();
}
```

It used to carry a `swReloaded` flag with a `return` branch. A second `controllerchange` in one
page lifetime is unreachable in a browser (the first one reloads the page), so the branch could
never be covered; removing the listener gives the same protection with nothing left to measure.

### The merge rule, and why the figure is gateable at all

V8 reports a skipped arm as its own range at zero, and when the same arm is taken in another load it
folds the arm into the enclosing statement's range and reports no separate range. Merging by
"highest count per range" therefore left an arm that was taken in one page state permanently at
zero, because the run that skipped it was the only one that ever named it.

The collector now credits one thing on top of that: a range reported at zero in one compilation and
**absent from another compilation in which the same function ran**. Nothing else is credited - an
arm skipped by every compilation that ran its function stays uncovered, and an arm whose function
never ran stays uncovered. `tools/v8-coverage.test.cjs` proves all three cases on entries, and its
real-browser test proves the collector still reports a function that never ran at zero.

Before the rule: 69/70, app.js 46/47, with `tab = data.days.length ? data.days[0].id : 'guide'`'s
`'guide'` arm at zero. After it: 70/70, app.js 47/47.

The harness runs in CI: `.github/workflows/browser-coverage.yml`.
