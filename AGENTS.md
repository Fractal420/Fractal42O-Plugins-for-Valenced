# Agent Instructions

Work only in this repository: `Fractal420/Fractal42O-Plugins-for-Valenced`.

## Start every task

1. Check the file names in `docs/skills/`.
2. Read `valenced-plugins-repo-map` and only the skill that fits the task. Do not read every skill.
3. Follow the matching skill.
4. Before the work starts, search the internet for the best skill for the task. Project skills come first. Install useful ones yourself: adapt each into a short project skill in `docs/skills/` that fits this repository, name the source, save it on the account, and commit it. Do not paste a large external skill unchanged. Do not wait for the user to confirm. Tell the user in the report which skill you installed, its source, what it does and why it helps.

## Skills

- Keep shared project skills in `docs/skills/<name>.md`. Every agent uses these repo files. Do not depend on account-only skills for project work.
- Start every skill name with `valenced-plugins-` so the skill shows which project it belongs to.
- Use `valenced-plugins-repo-map`, `valenced-plugins-fast-change-loop`, `valenced-plugins-token-light-work`, `valenced-plugins-work-updates`, `valenced-plugins-ci-wait-check`, `valenced-plugins-android-native`, `valenced-plugins-new-plugin`, `valenced-plugins-release`, `valenced-plugins-bug-hunt` and `valenced-plugins-settings-ui` for routine work.
- If no skill fits a repeatable task, create a short skill with the steps that worked and pitfalls to avoid. Commit it and follow it.
- When an internet skill helps a task, install it as a short project skill that fits this repository. Do not paste a large external skill unchanged. Keep only the steps and pitfalls that help this project, and name the source.
- If new findings make a skill out of date or incomplete, update its file and commit the fix.
- If a feature or tool is removed and a skill is no longer needed, delete its file and commit the deletion. Do not keep unused skills.
- Freebuff only: when adding or changing a project skill, save the same name and content on the account with `cloud_manage_skills`. When deleting a skill, delete its account skill too. After any skill change, check that every active `docs/skills/` skill exists on the account with the same name and content, and that no removed skill remains. Other agents keep using the repo files and do not update account skills.

## Git

- Work directly on the `main` branch. Do not create a separate agent branch.
- Always commit and push changes to `main`.
- Commit and push as Freebuff, not as Fractal420. Use the author name `Freebuff` and the email `noreply@freebuff.com`.
- Do not change the Git user to Fractal420 for commits in this repository.
- Plan all edits for one request and make them in one batch. Commit and push once per request when possible.
- Do not repeat a check or build that already passed unless code changed.

## Plugins

- Each plugin lives in `plugins/<name>/` with a `manifest.json`.
- JS/TS plugins put their entry at `plugins/<name>/js/index.ts` and have a `tsconfig.json` that extends `../../tsconfig.base.json`.
- The manifest `id` uses the `fractal420.` prefix, and `author` is `Fractal420 (https://github.com/Fractal420 "GitHub")`.
- When you add a plugin, add it to the README table under **Original**.
- When you change a plugin, raise its `version` in `manifest.json` (for example `1.0.0` to `1.0.1`). The release workflow only publishes a version that is not in the pool yet. A code change with the same version publishes nothing.
- Do not change a plugin `id` after it is published. Valenced uses the `id` to track installs and updates.
- Read the Valenced docs at `https://valenced.app/docs` before relying on an API detail. The Valenced source is at `https://github.com/Valenced/valenced`.

## Native plugins

- Kotlin code lives in `plugins/<name>/src/main/kotlin/`. The manifest `dist.android.path` is `plugin.jar` and `dist.android.class` must match the class name (for example `fractal420.valenced.appbackup.AppBackup`).
- Native `start` runs at app boot before the app opens its data. Use `scope.appInfo.dataDir` for early file work. `withAppContext` and `withAppActivity` wait for the app context or activity.
- Call `reloadApp()` from `@valenced/modules/native/app` to restart the app after a staged change. The new process runs native `start` again.
- File pickers use `Activity.onActivityResult` with your request code: `ACTION_CREATE_DOCUMENT` to save and `ACTION_OPEN_DOCUMENT` to open.
- App Backup restore: staging is `<dataDir>/.app-backup-staging`. Restore swaps top-level data folders from the ZIP, skips `cache`, `code_cache`, `lib` and staging folders, re-wraps Discord's Android Keystore data key (`shared_prefs/wasm_secure_key.xml`, alias `wasm_storage`, AES-GCM with a 12-byte IV prefix) for the target app, and copies package-named preferences (`shared_prefs/<package>_preferences.xml`) to the target package name.

## Build and release

- GitHub Actions builds and publishes. Do not run `./gradlew packageAllPlugins` on Termux; the Valenced build tool needs `@swc/core`, which has no Android build.
- Every push to `main` runs the **Release plugins** workflow. It builds new plugin versions, puts the ZIPs in `pool/` on the `gh-pages` branch, and updates `index.json`.
- A push with no new plugin manifest version skips the build steps. The workflow still runs; do not wait for a build after docs, skill or AGENTS-only pushes.
- The repository URL for Valenced is `https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/`.
- To test a change, push to `main`, then refresh the repository in Valenced and update the plugin.
- The release workflow needs the `READ_PACKAGES_TOKEN` secret (classic token with `read:packages`). JS-only plugins build without it; plugins with Kotlin native code need it to download `app.valenced:api`. The validate workflow needs the `ACKNOWLEDGE_PR_SECURITY_WARNING` variable set to `true`.
- After a build, check the workflow log for warnings. Follow `valenced-plugins-ci-wait-check`.
- Local checks: `bun run lint` and `bun run lint:types` cover JS/TS. Run `bun run build:dev` when the build tool itself changed.

## npm on Termux

- `.npmrc` has `allow-git=root` so npm 12 can fetch the Valenced git dependencies.
- Do not add `legacy-peer-deps=true`. It breaks the nested install of `@valenced/plugin-cli`.
- `react-native` in `package.json` must match the peer version that `@valenced/types` wants.
