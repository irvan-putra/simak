# simak

**simak** (Indonesian for "listen closely") is the offline companion for
**IDSW 2026** (Indonesia Software Developer Conference, 21-22 November 2026,
Usmar Ismail Hall, Jakarta Selatan): the full two-day agenda, a guide to the
topics, stars for the sessions you care about, your own notes, and optional
reminders. The event has passed; simak keeps working fully offline as its
archive.

It comes in two shapes from one source of truth (`schedule.json`):

- **Android app** (`app/`, package `com.vanipy.simak`) - fully offline. The
  agenda is built in; there are no accounts and no network code. Reminders
  use exact alarms ten minutes before a session and nothing else: no
  polling, no background services, no wake locks. A "speakers you may know"
  check compares speaker names with your contacts **on the phone only**;
  contact names never leave the device, and a name match is a hint, never
  proof of identity.
- **Web companion** (`docs/`, live at
  [vanipy.com/simak](https://vanipy.com/simak/)) - day switching, stars and
  notes (kept in the browser's local storage), the same guide, and a service
  worker so it keeps working offline once opened.

AGPL-3.0. Direct APK download is on the
[releases page](https://github.com/irvan-putra/simak/releases); each release
is signed with the simak key and ships its SHA-256 next to the APK.

The roadmap is the [Roadmap (not built)](#roadmap-not-built): one line per item, each pointing at its issue.

## Honest limits

- The agenda is copied from [idsw.dev](https://idsw.dev) as checked on
  2026-11-21 morning WIB; the event stated the schedule was subject to
  change. Late schedule changes need a data update (`schedule.json`), not
  just an app refresh.
- The Guide tab's themes and priorities are our interpretation for a
  developer who builds AI-assisted personal software - suggestions, not the
  organizers' descriptions. Indonesian talk titles are quoted as published,
  with our English glosses marked as ours.
- Reminders depend on the system alarm service. Where exact alarms are not
  granted, simak schedules an approximate alarm and tells you.
- Battery behavior is designed to be idle (no background work), but actual
  power use on a given phone has not been measured.
- The contacts check reads display names only, after you grant the
  permission; denying it keeps everything else working.
- The event site publishes no abstracts for most sessions, so nothing beyond
  the published titles and speaker affiliations is claimed here. Sponsor
  sessions are labeled as the site labels them. No speaker or organizer was
  contacted.

## Data flow

`schedule.json` at the repo root is the single source of truth.
`tools/make_data.py` generates both consumers from it:

- `app/src/main/java/com/vanipy/simak/ScheduleData.java` (Java literals, no
  runtime parsing)
- `docs/data.js` (the web companion's data)

Both are committed; CI fails if either drifts from `schedule.json`.

## Releases and checks

- Version: three numbers (major.minor.revision), badge strip on the launcher
  icon, APK named `simak-v<version>.apk`.
- `tools/badge_icon.py` generates the launcher icons deterministically
  (pinned Pillow + vendored font); `--check` proves committed icons match.
- `.github/workflows/release.yml` (manual): patuh source gate, generated-data
  and icon checks, unit tests, signed release build, signature/package/
  permission verification, pre-release publish, post-publish verification.
- `.github/workflows/patuh-gate.yml`: family consistency gate on every push
  to main.
- `ci/check_permissions.sh` fails the release if the APK requests anything
  beyond the five declared permissions.

## Roadmap (not built)

- **Running-agenda pill (idea).** Even though IDSW 2026 is over, simak could show the session running now as a status-bar pill (an Android 16 Live Update, degrading to a normal notification below Android 16) for other events, paired with a demo mode that loads a past or fictional agenda so the companion can be shown any time. From the [Continue Reading pill](https://vanipy.com/kaji/continue-reading-pill/) note. Nothing built. Tracked as issue #1.

- [#1 Running-agenda pill](https://github.com/irvan-putra/simak/issues/1)
- [#5 Mutation testing: the gate, the weekly run and the first measurement](https://github.com/irvan-putra/simak/issues/5)
- [#6 Mutation testing: PIT on the JVM unit tests, the gate and the first measurement](https://github.com/irvan-putra/simak/issues/6)
- [#10 a failing unit test leaves no report](https://github.com/irvan-putra/simak/issues/10)

## Design rules

- Everything the app needs is on the phone; nothing is uploaded.
- Stars, notes and reminder toggles survive restarts; finished reminders do
  not come back after firing.
- No tracker, no analytics, no ads.

---

Built with AI assistance (Instinct and others). Not everything has been reviewed by Irvan.
