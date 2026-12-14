# APK Mirror (accessible)

Native Android app (Kotlin, Jetpack Compose) to search APKMirror, pick a version and variant, and download it. Designed first for screen readers (TalkBack, Jieshuo).

Created by angelonmx. This app is not official. Its functionality tries to simplify downloading an app from APKMirror. Not affiliated with APKMirror.

## What it does
- Three tabs at the bottom of the main screen: Explorar (the site's recent uploads, the number of apps set in Settings), Buscar (search) and Favoritos (your saved apps).
- Search, versions, variants (architecture, Android, DPI), and one-tap download. Download only starts when you tap. No crawling, no background fetching, no ad bypass.
- Search lists one entry per app (name, developer, latest version seen in the results). Tap an app for its versions, then a version for its variants, then a variant for: Download, Copy download link, Open in browser.
- Search has no result limit: the first page loads on search and every tap on "Load more" adds the next page, one request each, for as long as you want.
- An app's screen lists every version the site has, newest first, in pages. Settings > General > "Versions per page" sets how many (10, 20, 30, 50). "Previous page" and "Next page" buttons, a horizontal swipe, and the actions menu of the screen reader all change page, and it says "page X of N".
- Languages: system default, Spanish, English, Chinese, Japanese, German, Italian, Portuguese (Settings).
- Update check: when a newer release exists on GitHub (angelonmx/apk-mirror-app), a dialog shows the version, publish date and changelog, with "No" (ignore this version), "Más tarde" and "Actualizar ahora". It never downloads or installs by itself.
- Themes and accent colors, light/dark, high contrast (Settings > Apariencia). Downloads can be copied to a folder you choose (Settings > Opciones de descarga).
- Open-in-site fallback when the site shows a verification page.

## Changelog
See [CHANGELOG.md](CHANGELOG.md).

## Privacy
The app collects nothing: no accounts, analytics or trackers. It only talks to apkmirror.com (and to GitHub for the update check). No code of its own in C/C++. The only native library is a small AndroidX one, and the APK includes it for arm32 (armeabi-v7a), arm64 (arm64-v8a), x86 and x86_64. CI checks that both ARM builds are present.

## Politeness and risk
3 second delay between requests (robots.txt Crawl-delay), one request at a time, honest User-Agent, caching, never requests download.php. Personal, non-commercial use. Check APKMirror's terms before distributing widely. APKMirror uses Cloudflare; a hidden WebView acts as a normal browser to load pages. Nothing is bypassed.

## Build
Requires JDK 17 and the Android SDK (platform 34).

    ./gradlew test
    ./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk

## License
GNU GPL-3.0, see LICENSE.

## CI and signed releases
`.github/workflows/build.yml` runs tests and builds a debug APK on every push.
If the secrets below exist, it also builds a signed release APK, and attaches it to a GitHub pre-release when you push a tag like `v1.0.0`.

Secrets (Settings > Secrets and variables > Actions): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Create a keystore (keep the file and passwords safe; losing them means you can't update the app):

    keytool -genkeypair -v -keystore release.jks -alias myalias -keyalg RSA -keysize 2048 -validity 10000
    base64 -w0 release.jks     # paste this output as KEYSTORE_BASE64

`KEY_ALIAS` is the alias you chose (`myalias` above). Never commit the keystore.

## Accessibility notes
Headings use `heading()`, status changes use a polite live region, rows use merged semantics with one contentDescription, touch targets are at least 56 dp. Test with TalkBack and Jieshuo.
