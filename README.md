# Day and cash

A to-do planner with timers and alarms, and a money in and out tracker with monthly reports.

- `docs/` is the live site. GitHub Pages serves it from the `main` branch.
- `index.html` is the app. `web/` adds storage, sign-in, offline use and the build.
- To rebuild `docs/`: `cd web && npm install && npm run build`

Data is saved on the device unless `web/config.js` holds a Firebase web config, which turns on sign-in and sync. The matching database rules are in `web/firestore.rules`. No personal data is kept in this repository.

## Android app

`android/` is a small app that shows the live site and sets real phone alarms from its tasks. Each push that changes it is built and tested on virtual phones by `.github/workflows/android.yml`; the unsigned app and screenshots land on the `build-output` branch. The signed app is `web/day-and-cash.apk`, which the site serves for download. The signing key is not in this repository: updates must be signed with the same key, or the phone refuses them.
