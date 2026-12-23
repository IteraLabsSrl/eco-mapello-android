# Eco Calendario for Android

Eco Calendario shows household waste collections in **Acireale, Mapello, Mascali and Roncadelle**, Italy. In Roncadelle, check the street list and choose Zone 1 or 2. [Itera Labs Srl](https://iteralabs.io/) maintains this independent, unofficial app. It is unaffiliated with the municipalities or collection providers. Always check official notices for schedule changes.

The app works offline from the first launch, without Google Play services. Its interface is in Italian. It includes a collection calendar through **December 31, 2027**, a sorting guide, local reminders by material, personal corrections and iCalendar export. Compatible devices also support a home screen widget. On Android TV, use the remote to navigate.

This repository contains the standalone Android edition, package `io.iteralabs.ecocalendario.offline`. It has no watch module. Other editions keep their settings separately. If you have two editions installed, enable reminders in only one to avoid duplicate notifications.

Choose a town manually or use the optional approximate location button to sort by distance on supported phones and tablets. Your device calculates the distances without saving or uploading its coordinates. You still choose the town and zone. Save favourites and manage separate reminders for each calendar.

## Look up an item or read a packaging label

In Mapello’s guide, enter one component per line. For example, describe a bottle and its cap separately, even if they go in the same bag. The guide accepts codes such as `PET-01`, `PAP:22` and `GL–70`. Review the suggestions, then tap **Verifica i materiali** (Check materials). Only use this feature for empty packaging with no hazard symbols.

The optional rear camera can suggest a search term for an object. In the F-Droid edition, the built-in Java reader scans one packaging code at a time. Center the code in the guide, check the draft and repeat for each component. To enter several lines at once, use the keyboard. The reader cannot see warnings outside the frame. Check the entire label and follow local guidance.

## Build and test

The app runs on Android 8.0 (API 26) or later. To build it, install JDK 17, Android SDK Platform 36 and the Android SDK Build Tools. Set `ANDROID_HOME` to your SDK directory. The included Gradle wrapper needs a network connection on the first build to download Gradle, tools and test dependencies.

```sh
cd mobile/android
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

The unsigned release APK is at `app/build/outputs/apk/release/app-release-unsigned.apk` relative to `mobile/android`. To install a debug build on an emulator or development device, run `./gradlew :app:installDebug` from the same directory.

The tests cover the calendar, restoring corrections, reminder times, export, guide search and access to the privacy notice. To check offline persistence manually, follow these steps.

1. In Mapello, select the evening of January 7, 2027. The app should show **Sacco PLT** and **Vetro** for pickup on January 8.
2. Change that pickup to **Nessun ritiro** (No collection).
3. Close the app, switch to airplane mode and reopen it. The correction should remain visible until you restore the original entry.
4. Type `mapllo` in the town selector and check that Mapello appears. Deny location access and verify that manual selection still works.
5. In Mascali, check plastic and aluminium collection on January 7, 2027. Compare paper collection in Roncadelle Zone 1 on January 8 and Zone 2 on January 9.

### Rebuild the portable town pages

The Android project includes four readable, self-contained HTML pages in `output/acireale/`. Gradle packages them without requiring Node.js. The corresponding JavaScript, CSS, artwork and calendar data are included in `frontend/`, `cities/` and `mobile/shared/`. To regenerate the pages after a change, install Node.js 22.12 or later and ImageMagick 7. From the repository root run

```sh
npm ci --prefix frontend --ignore-scripts
npm run build --prefix frontend
```

The optional generator uses Vite and [Lucide](https://lucide.dev/license). Each page contains the notices for the bundled code. Build the Android release again after regenerating the pages. The four selector thumbnails live in `mobile/shared/town-icons/`.

## Privacy and support

The app has no Internet permission, advertising or usage tracking. Notifications are optional. The app listens for device startup to reschedule local reminders. It requests camera access only when you choose to use it. It processes frames in memory on the device and never saves or transmits them.

Links, email drafts and calendar files open in other apps at your request. **Segnala un errore** (Report an error) creates a draft without the label text or images. You decide whether to send it. Optional voice search uses the system speech service, which may process audio online.

[Privacy notice](https://eco.iteralabs.io/mobile/privacy.html) · [Support](https://eco.iteralabs.io/mobile/support.html) · [Email Itera Labs](mailto:eco@iteralabs.io)

## Data sources and credits

- [Acireale](https://www.comune.acireale.ct.it/it/garbage-calendar/11325) uses the single-zone domestic calendar published by the City of Acireale. Itera Labs Srl reformatted these data under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Set out waste between 02:00 and 09:00 on collection day.
- [Mascali](https://ecolandiasrl.it/comune-di-mascali/) follows Ecolandia’s weekly schedule. Check for holiday changes. Set out waste between 22:00 the evening before and 04:00 on collection day.
- [Roncadelle](https://www.apricaspa.it/it/roncadelle/servizi/raccolta-differenziata) uses Aprica’s two zones. Set out waste between 21:00 the evening before and 06:00 on collection day. Book eligible services with the provider.


- The [2025 municipal calendar](https://www.comune.mapello.bg.it/export/sites/default/.galleries/documenti/Notiziari/Ecocalendario-2025.pdf) and Silea’s [2026](https://www.sileaspa.it/wp-content/uploads/2025/12/Mapello-ecocalendario26_web.pdf) and [2027](https://www.sileaspa.it/wp-content/uploads/2026/12/Mapello-ecocalendario27_web.pdf) calendars supply the pickup dates in [mapello.json](mobile/shared/mapello.json). The app shows the previous evening in the Europe/Rome time zone. Adding a year to the bundled calendar requires an app update.
- The [sorting guide](mobile/shared/guide.json) includes local examples. Check the [municipal waste service](https://www.comune.mapello.bg.it/servizi/ambiente-e-territorio/servizio-gestione-e-raccolta-rifiuti/) and [Silea](https://www.sileaspa.it/raccolte-differenziate/calendario-raccolta-rifiuti/) for current instructions.
- The [calendar and leaf icon](mobile/shared/icon.svg) is original artwork. The [header illustration](frontend/public/img/mapello.webp) was generated with ImageGen. Store screenshots were captured on Android emulators.
- The [model guide](mobile/android/model/README.md) explains how to reproduce the weights. Google’s MobileNet V1 0.5/160 uses the [Apache 2.0 license](mobile/android/app/src/main/assets/MOBILENET_LICENSE.txt). The repository includes [object annotations](docs/vision/objects.csv) and the [TrashNet MIT license](docs/vision/TrashNet-LICENSE.txt). Training images are excluded.

## License

Itera Labs Srl distributes this edition under the [MIT License](LICENSE). The license file retains the original copyright notice. Third-party materials remain subject to their own terms, including the linked municipal and service documents. The [Gradle wrapper](https://github.com/gradle/gradle) is licensed under [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0).
