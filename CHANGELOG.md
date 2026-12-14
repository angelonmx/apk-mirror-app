# Changelog

## v1.2.0
- Explorar now really lists the number of recent apps you chose (25, 50, 100 or 200). Before, it always showed the 10 apps of the sidebar list and the count never changed.
- Every recent app shows its upload date again, read from the uploads list.
- Search results no longer stop at 50: "Load more" keeps adding pages for as long as you tap it. The "search result limit" setting is gone.
- An app's screen now lists every version the site has, from the newest to the oldest, not only the 10 the app page shows.
- Versions are shown in pages: Settings > General > "Versions per page" (10, 20, 30, 50; default 20). "Previous page" and "Next page" buttons, a horizontal swipe, and the screen reader's actions menu move between pages, and the screen says "page X of N".
- Changing the number of recent apps reloads the Explorar list with the new count.

## v1.1.1
- The three tabs (Explorar, Buscar, Favoritos) are now at the bottom of the screen.
- Explorar: title centered, Settings top-right and a "Actualizar lista de aplicaciones recientes" button below it. No search field there.
- Buscar: search field with the Search button beside it.
- App screen shows developer, latest version and its date, size, downloads, the description and what's new, each as separate text.
- Variant screen shows all the variant's details as separate text (version, type, build, date, architecture, minimum Android, density, plus package, size, targets and uploader read from the variant page).
- Settings: search result limit, recent apps in Explorar (25, 50, 100, 200) and language are single rows ("label: value") that open a dialog with the options.

## v1.1.0
- Update alert is now a dialog: version, publish date and changelog as separate text, with "No" (ignore this version), "Más tarde" and "Actualizar ahora".
- Three tabs on the main screen: Inicio/Explorar (the site's Latest Uploads home list), Buscar and Favoritos.
- Favorites: save apps and open them later from the Favoritos tab; add or remove from the app's screen.
- App screen: back top-left, name centered, "Opciones" menu top-right (copy link, share link, add/remove favorite).
- Settings with categories: General, Apariencia (theme, accent, light/dark, high contrast), Opciones de descarga (choose the download folder), Actualizaciones and Acerca de.
- Downloads can be copied to a folder you choose (SAF picker).
- Every inner screen has Back top-left and the title centered.

## v1.0.2
- No page caching: every page is fetched fresh; an empty page is never reused.
- Setting to turn the automatic update check on or off.
- Update check now sees pre-releases, and can download the new APK in the app (user taps, Android installs).

## v1.0.1
- One entry per app in search, result limit setting, copy-link action; pages are checked for content before use (fixes the variants list sometimes coming up empty).

## v1.0.0
- First release.
