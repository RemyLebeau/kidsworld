# Changelog

## 1.1.0-adult.7 — 2026-12-04

Personal fork release, based on upstream 1.1.0. Cumulative changes since adult.4:

- Row-based numeric PIN entry: Up/Down chooses a complete row; Left/OK/Right enters a digit without moving focus to it. Masked progress dots, Delete/Clear, repeat suppression and existing PIN validation remain.
- Favourite-show carousel with five example shows, bundled artwork, custom HTTPS artwork, saved selection and show deep links. Favourites are manual shortcuts, not a watch-history or resume feed.
- Favourites editing from both the TV and authenticated parent web remote, with shared validation and concurrent-edit revision checks.
- Unified dark adult-facing surfaces, foreground carousel focus outline, larger labels and calm-motion support.
- Compact adult Home utilities, recent-use app grid, app visibility control, unified content scrolling and package-based focus restoration on app return.
- Grouped parent overview/settings and explicit child app policy dialogs; confirmation before deleting profiles or removing paired phones.
- Four-section responsive web navigation, descriptive favourite rows/artwork choices, inline save feedback, draft retention and focus handling.
- Bounded artwork cache eviction and lifecycle-owned parent app loading.

The previously implemented adult mode, Home routing, standby/boot relock, authenticated remote adult switching and red-key parent access are included. Version code remains 3 for same-key APK rollback without data clearing; see release notes for limitations and validation status.

## 1.1.0-adult.1–adult.4 — 2026-12-03/04

- PIN-gated unrestricted adult session, separate from child allowances and usage.
- Adult Home routing, Inputs and Settings; relock on standby and reboot.
- Authenticated web remote adult switching and optional red-colour-key parent entry.
- Configurable five-column adult app page and recent-app ordering.

## 1.1.0

- Task catalogue with 40 templates, own tasks for several children, categories, age groups and repeat options.
- Week plan per child: base time, TV start and end, extra time and screen-free days.
- Copy a day to other days, or a week to another child.
- Paired devices are listed and can be renamed or removed one by one.
- The phone page can be added to the phone's home screen.
- The device list shows each phone's last IP address.
- FAQ for common problems.

## 1.0.0

First version as a project of its own.

- Four animated worlds with a mascot.
- Child profiles with allowed apps, favourites and free apps.
- Tasks that earn screen time, with parent confirmation.
- Parent PIN, daily time and bedtime.
- Guard through Android's accessibility service.
- Phone page on the home network, with pairing.
- English and German.
