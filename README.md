# Day and cash

A to-do planner with timers and alarms, and a money in and out tracker with monthly reports.

- `docs/` is the live site. GitHub Pages serves it from the `main` branch.
- `index.html` is the app. `web/` adds storage, sign-in, offline use and the build.
- To rebuild `docs/`: `cd web && npm install && npm run build`

Data is saved on the device unless `web/config.js` holds a Firebase web config, which turns on sign-in and sync. The matching database rules are in `web/firestore.rules`. No personal data is kept in this repository.
