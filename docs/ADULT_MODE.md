# Adult mode

This fork adds an unrestricted adult home to Kids World's PIN-protected parent menu. Hold OK for five seconds on the children's home screen, enter the parent PIN, then select **Watch as adult**. The red colour key is an alternative entry point when the firmware maps it to Android `KEYCODE_PROG_RED`.

## Numeric PIN entry

Use Up/Down to select a whole row. Left, OK and Right enter that row's first, middle and last digit:

| Left | OK | Right |
|---|---|---|
| 1 | 2 | 3 |
| 4 | 5 | 6 |
| 7 | 8 | 9 |
| Delete | 0 | Clear |

The initial row is 4/5/6. Only masked progress dots change; an individual digit is never highlighted or animated. The fourth digit submits automatically. Holding a key does not repeat digits. Numeric remote buttons still work. Existing PINs do not change, and the same keypad is used for PIN creation and confirmation. This reduces visible digit-selection feedback; it is not a promise against an observer who can see the remote itself.

## Favourite shows and home customisation

The hero is a manually curated carousel: Left/Right browses and OK opens the selected show's link in its configured app. It is **not** a Continue watching feed and does not read streaming accounts or playback history. Actual deep-link landing behaviour depends on the streaming app and any profile-selection prompt it presents.

Use **Customise → Edit favourite shows** on the TV, or the authenticated web remote's **Favourites** section, to add/edit/reorder/remove entries. Both editors use the same validation and revision checks to avoid overwriting concurrent edits. The web editor offers named bundled artwork, a plain background or a custom HTTPS image URL. The five initial examples are Elementary, LEGO Masters, Spicks and Specks, Stuff the British Stole, and Portrait Artist of the Year Australia. They are personal fork defaults, not evidence of a user's viewing history.

**Customise → Choose apps** controls adult tile visibility. It does not grant or revoke children's app access. Visible apps are sorted by recent use; remaining apps retain alphabetical order. **Customise → TV settings** opens system settings. The parent overview groups Children, Approvals, Settings and Connect your phone separately from Watch as adult.

## Parent web remote

Open `http://<TV-IP>:8686/` on the same trusted home network, or reload an existing WebView/browser wrapper. Sign in with the parent PIN. A new phone additionally needs the one-time pairing code shown on the TV. The four primary sections are **TV**, **Children**, **Favourites** and **Settings**; child management includes approvals, tasks, screen time, usage and profiles.

TV mode and screen-time locking are separate controls: turning off the child's time lock does not itself enter adult mode. The server may be unreachable in standby even when ADB is reachable. See [SECURITY.md](../SECURITY.md) for the plain-HTTP/local-network boundary.

## Sessions and restrictions

The adult page lists enabled apps with TV or ordinary Android launcher entries. It includes Inputs, Settings and Return to children. The guard allows adult app launches and remote keys, and excludes adult viewing from children's time accounts. Android's existing permissions and the TV's hardware capabilities still apply.

Home returns to the adult page while the session is unlocked. Standby clears adult access and the temporary Settings pause, and waking returns to the children's home. App process restarts while the TV is awake keep the session unlocked. Return to children also clears the unlock and any temporary Settings pause before opening the children's home. Restarting the TV requires the parent PIN again. The session is tied to Android's boot count, so a device that cannot supply a boot count cannot unlock adult mode.

The existing phone control to lock the TV also ends adult access and returns to the locked children's home. Unlocking from the phone clears the child lock and does not start an adult session.

The TV tab of the authenticated web remote includes Open adult mode and Return to children. Blowes TV displays these controls after reloading its page. Opening adult mode through the web remote requires the TV to be awake, and settles the child's current usage interval before unlocking.

The red colour button (Android KEYCODE_PROG_RED) opens the PIN-protected parent menu from either mode or another app. Holding OK for five seconds remains available. The actual colour-key mapping depends on the TV remote firmware.

The adult home uses a dark five-column app grid, with content scrolling and a foreground focus outline. App visibility and favourite selection preferences are retained across standby and same-key app updates. Calm animations suppresses tile scaling and image fades while keeping static focus visible.

Visible apps are reordered when adult home resumes, with the most recently used apps first. The existing local recent-app store tracks the latest eight apps. Adult foreground activity changes also record usage, including apps opened through remote shortcut keys. Other visible apps retain alphabetical order.

The child profiles, allowed apps, tasks, rewards, schedules and phone management retain their existing stored rules. Child app access is edited through explicit Allowed/Favourite/Counts toward screen time choices. Profile deletion and paired-phone revocation require confirmation. The adult page uses the existing parent web service; optional custom artwork is fetched from the configured HTTPS host and cached. The existing ten-minute Settings pause remains available in parent Settings.

## Development checks

Use JDK 17 and Android SDK platform 34; see [build instructions](BUILD_FORK.md).

```sh
./gradlew assembleRelease
```

The repository also has Robolectric tests for the earlier adult-mode boundary/routing/accounting changes. They are not included in the APK. The adult.7 release passed assembly/release lint and was installed on the owner's TV; automated tests and a complete hardware regression pass were not run for adult.7. Do not infer coverage of the row keypad or redesign from older tests.

The adult activity is not exported. Its own startup check also refuses access without an unlocked parent session. Only the PIN-authenticated parent menu starts a new session. An unlimited child profile is not used for adult access.

On real hardware, check app playback, the physical Home/Settings/Input keys, Live TV, HDMI, volume hold/repeat, standby and restart. Then return to children and check blocked apps, time expiry, bedtime and the phone controls. A successful build alone does not establish these hardware behaviors.

## Deployment and rollback

Before changing a TV, capture a fresh baseline for every Android user and retain it privately outside the repository. Include active user, HOME resolution, package versions/install/enable states, component overrides, enabled accessibility services, firmware and debugging settings. Save the base/split APKs that an installation could replace, with hashes. Installation is separate from publishing a release.

For a TV currently using stock Google TV without KidsWorld installed, recovery consists of restoring the captured accessibility list and flag, restoring the exact previous package and component states for the stock launcher and setup wizard, restoring HOME, and removing this fork. Other Android users must keep their captured states. Use the exact recorded states, including apps that were already disabled. Check Home, profile switching and children's restrictions after a restart, then restore the debugging settings.

If KidsWorld already exists, stop before replacing it unless its original signing key, APKs and private app data have a verified recovery path. Ordinary non-root ADB does not provide a complete private-data backup. Uninstalling would erase its PIN, children, tasks and usage. A new export or a different deployment plan is required before claiming a complete rollback in that case.

The build keeps Kids World's application ID and version code 3 so this trial can be replaced by the previous adult-mode APK without uninstalling or erasing its data. Updates need the same signing key. Keep private signing keys, TV settings dumps, account information and network details out of GitHub.
