# Coverage

Two figures, two harnesses, and neither is a total to compare across changes.

## The JVM gate

`tools/coverage-gate.py` over the JaCoCo report requires 100% of instructions, branches,
functions and lines, with no exclusions. The Android suite is the gate; `ci/record-coverage.sh`
records every run's point in `coverage-history.json`.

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

Current figure: **app.js 46/47, data.js 3/3, sw.js 20/20** (ranges covered/total).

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

### The one arm that stays at zero, and why

`app.js` line 138, the `: 'guide'` arm of `tab = data.days.length ? data.days[0].id : 'guide';`,
reads zero while both states are driven: the normal data (which takes the first day) and a deploy
whose data has no days at all (which takes `'guide'`, draws the Guide alone and is asserted).

It is a V8 block-coverage artefact, and the same one the old `renderDay` guard hit before the tabs
were drawn from the data:

- In a compilation where the arm is **skipped**, V8 reports it as a separate range with count 0.
- In a compilation where the arm is **taken**, V8 does not report that range at all: it merges the
  arm into the enclosing statement's range, which reads 1.

Merging compilations by range therefore keeps the zero from the run that skipped the arm and never
gets a one from the run that took it. Measured on the guard that used to be here: driven with a
`data.js` that lost Day 2, a breakpoint on the line was hit, and the function reported
`2925-3551:2 3085-3750:1` - no separate range for the guard's body at all - while a run where the
guard was skipped reported that body as its own range at 0.

**This is why the browser figure cannot be gated at "every range covered" while the harness merges
several page states into one report.** Any state-dependent arm has this shape: covered in the run
that takes it, reported at zero in the run that skips it. Options, for whoever picks this up: gate
one page state per run and report the states separately, or teach the merge that an arm reported at
zero in one compilation and absent from a compilation that ran the same function is not evidence
of an uncovered line. Both are changes to the figure's meaning, so neither is made here.

The harness runs in CI: `.github/workflows/browser-coverage.yml`.
