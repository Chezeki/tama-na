<img src="brand/tama-na-icon.png" width="96" alt="Tama Na icon">

# Tama Na

"Tama na" is Filipino for "that's enough." It stops the endless feeds on Instagram, TikTok, YouTube Shorts, Facebook and X (X on Android only for now), and leaves your messages, stories and normal long videos alone. Free, no ads, no account.

**It's early.** The rules pass their tests on simulated screens, and testing on real phones has only just started.

## Get it

- **Android 8 or newer:** the `.apk` in [Releases](../../releases/latest). To be told about updates, add this page's address to [Obtainium](https://github.com/ImranR98/Obtainium).
- **Chrome, Edge or Brave on a computer:** `TamaNa-PC` in the same place, with instructions inside.

## What it can see

Android will warn you that Tama Na can read your screen. That is true: it is how it recognises a feed. It has no internet permission, so it cannot send anything anywhere. In phone browsers it reads the web address, only to see if it is one of the five sites. Everything it does is in this repository.

Play Protect may block the install, because scam apps ask for the same access. Please don't leave Play Protect switched off for this app.

## When something slips through

In the app, tap **Capture a screen**, open the screen that got through, tap the yellow button and share the report. It lists positions and button names, not your messages or captions.

The fix usually goes in `android/src/ph/tamana/app/Rules.java`, with a matching screen in `android/test/RulesTest.java`. For computers, look at `pc/rules.js` and `pc/hide.css`.

## Releasing

Raise `versionCode` and `versionName` in `android/AndroidManifest.xml`, raise `version` in `pc/manifest.json`, add a section to `CHANGELOG.md`, and push to `main`. GitHub tests, signs and publishes it.

The font is Bricolage Grotesque, under the SIL Open Font License (`brand/FONT-LICENSE.txt`).
