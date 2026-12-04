# KidsWorld — Adult Mode Fork

A family TV launcher with a restricted children's home and a PIN-protected adult home.

This is **RemyLebeau's independent fork** of [KidsWorld by Dariusquack1989](https://github.com/Dariusquack1989/kidsworld). It adds adult viewing and home customisation while retaining KidsWorld's children's worlds, app allowances, tasks and screen-time tools. It is not an official upstream release.

**Current preview:** [1.1.0-adult.7 — download APK](https://github.com/RemyLebeau/kidsworld/releases/tag/v1.1.0-adult.7) · **Default branch:** `adult-mode`

[Usage guide](docs/ADULT_MODE.md) · [Build/signing](docs/BUILD_FORK.md) · [Changelog](CHANGELOG.md) · [Release notes and known limits](docs/releases/v1.1.0-adult.7.md)

## What this fork adds

| Area | Current behaviour |
|---|---|
| **Adult home** | Dark, remote-friendly app grid with recent-use ordering, app visibility choices, Inputs and system Settings. Adult viewing is separate from children's screen-time accounts. |
| **Favourite shows** | A manually configured artwork carousel. Browse with Left/Right; press OK to open the show's link in its streaming app. Add, edit, reorder or remove shows from the TV or web remote. |
| **Parent tools** | A grouped overview for Watch as adult, Children, Approvals, Settings and Connect your phone. Child app policy uses explicit controls, with confirmation before deleting a profile or removing paired phones. |
| **Numeric PIN entry** | Select an entire row with Up/Down, then use Left/OK/Right to enter its first/middle/last digit. Only masked progress dots change; the chosen digit is not highlighted. Existing PINs still work. |
| **Web remote** | Responsive TV, Children, Favourites and Settings sections, including adult-mode switching, favourite-show editing and the existing child-management tools. |
| **Relocking** | Return to children ends adult access. The launcher also clears adult access on standby and reboot; hardware behaviour depends on the TV receiving the relevant events. |

The five initial favourite examples are Elementary, LEGO Masters, Spicks and Specks, Stuff the British Stole, and Portrait Artist of the Year Australia. They can all be changed or removed. **Favourites are shortcuts, not a Continue watching feed:** the launcher does not read streaming accounts or watch history, and an app may show its profile chooser before opening a show.

## Current web interface

These are previews of this fork's web interface using **local example data**, captured at desktop and phone widths. They are not screenshots of the native TV home or the phone wrapper's toolbar. The inherited upstream parent/PIN screenshots are intentionally not used to illustrate the redesigned fork.

![Current favourites management in the desktop web remote](media/fork/web-remote-desktop.jpg)

<details>
<summary>Phone layout and show editor</summary>

<img src="media/fork/web-remote-phone.jpg" alt="Current phone-width favourites list with example shows" width="320">
<img src="media/fork/show-editor-phone.jpg" alt="Current phone-width show editor with an app selector and named artwork choices" width="320">

</details>

## Everyday use

1. On the children's home, hold OK for five seconds to open the parent PIN screen. A red colour button is an alternative on remotes that send Android `KEYCODE_PROG_RED`.
2. Enter the numeric PIN using the row keypad, then choose **Watch as adult**.
3. Use **Customise** on adult home to choose apps, edit favourite shows or open TV settings. Adult tile visibility does not change children's permissions.
4. Choose **Return to children** when finished.

For phone control, open `http://<TV-IP>:8686/` on the same trusted home network. Sign in with the parent PIN; a new phone also needs the one-time pairing code displayed on the TV. A browser or an existing WebView wrapper can display this page. No separate phone app is required, and the personal Blowes TV wrapper is not part of this repository's release assets.

The parent overview has **Connect your phone** instructions. PIN row mappings, child management, session behaviour and rollback are documented in the [usage guide](docs/ADULT_MODE.md).

## Requirements and installation

- Android TV / Google TV, minimum Android 8.0 (API 26); compatibility is device-dependent.
- ADB access for sideloading and initial launcher/guard setup.
- TV and phone on the same trusted network for web management.
- For source builds: JDK 17 and Android SDK platform/build-tools 34, using the included Gradle wrapper.

Download the APK and checksum from the [preview release](https://github.com/RemyLebeau/kidsworld/releases/tag/v1.1.0-adult.7). Before replacing an existing launcher, read the [setup and rollback guidance](docs/ADULT_MODE.md#deployment-and-rollback) and [signing notes](docs/BUILD_FORK.md#signing-and-versioning). The fork uses the existing KidsWorld package ID; updating without data loss requires a matching signing key. Uninstalling or clearing data erases the PIN, profiles, tasks and usage.

To build:

```sh
./gradlew assembleRelease
```

On Windows, use `gradlew.bat`. Output: `app/build/outputs/apk/release/app-release.apk`. The private key used for the published personal APK is not committed; a fresh local build is not automatically signed with that same key.

## Validation and limits

This is a **personal preview**, not a broadly certified TV launcher.

- Adult.7 was built and installed on the owner's TCL G08 Smart TV Pro running Android 14. Release assembly/lint, the installed version and guard binding were checked.
- Earlier adult-mode versions received manual checks of Home routing, PIN persistence and restart relocking. These are historical checks, not a complete adult.7 regression pass.
- The current web layout was visually inspected with local fixture data at desktop and 390 × 844. Automated tests were not run for adult.7; the row keypad and redesigned native navigation still need owner/device acceptance testing.
- Red-key mapping, Inputs, external-app deep links and standby behaviour depend on TV/app firmware. The web remote may be unreachable during standby even when ADB remains reachable.
- New fork labels are primarily English; complete German localisation remains follow-up work. Upstream device/emulator testing should not be read as validation of this fork's additions.

## Data and security

The launcher adds no advertising, telemetry or analytics. Preferences and usage records are stored locally and exposed to authenticated parents through the local web remote. Bundled artwork works offline; configuring a custom HTTPS image causes the TV to contact that image host and cache the image. Streaming apps have their own account/network behaviour.

KidsGuard is an Android accessibility service that observes foreground app changes and filters remote keys; it does not read app screen contents. Child restrictions are a practical household barrier, not an operating-system security boundary. These launcher child profiles are separate from Android/Google TV's own user profiles. The web remote uses plain HTTP: use a trusted LAN and do not expose port 8686 to the internet. See [SECURITY.md](SECURITY.md).

## Credits and project layout

- Original children's launcher: [KidsWorld — Dariusquack1989](https://github.com/Dariusquack1989/kidsworld).
- Base launcher: [Clean Your TV — Gathin23](https://github.com/Gathin23/cleanyourtv).
- Code licence: [MIT](LICENSE). Font licences: [Outfit](FONT-LICENSE-OFL.txt) and [Baloo 2](theme/FONT-LICENSE-Baloo2-OFL.txt).
- Show images belong to their respective broadcasters/rightsholders; the code's MIT licence does not grant rights to them. See [artwork credits](docs/FAVOURITE_ARTWORK.md).

`app/` contains launcher code, `theme/` the children's interface/assets, `kidsmode/` parent controls/guard/web remote, and `docs/` usage and development documentation. Older upstream screenshots remain in `media/` for history; the `media/fork/` previews above describe this fork.
