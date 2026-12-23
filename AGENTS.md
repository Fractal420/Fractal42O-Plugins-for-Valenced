# Agent Instructions

Repository: `Fractal420/Fractal42O-Plugins-for-Valenced` (Valenced plugins by Fractal420).

These instructions are for every AI agent and every new chat. The repo files are the source of truth. Do not rely on chat memory or account-only skills.

## Start every task

1. Read this file, then list `docs/skills/`.
2. Read `valenced-plugins-repo-map`. Then read only the skills that match the task. Do not read every skill.
3. Run `git status` and `git log -3 --oneline` to see the current state. Keep existing changes and work with them.
4. Do the task following the skills. Finish with one commit and push to `main`.
5. Routine tasks covered by a project skill need no web search. For a new API detail, read the Valenced docs or source. For a repeatable task with no good skill, or a useful external skill, search the web, adapt it into a short project skill in `docs/skills/`, name the source and why it helps, save it on the account (Freebuff only), and commit it. Do not paste a large external skill unchanged. Do not ask first.

## Skill routing

| Task | Read |
|:--|:--|
| Find files, plugins, commands; choose skills | `valenced-plugins-repo-map` |
| Any edit or code change | `valenced-plugins-fast-change-loop` |
| Small output, large repo, token limits | `valenced-plugins-token-light-work` |
| Progress updates and final report | `valenced-plugins-work-updates` |
| Wait for GitHub Actions | `valenced-plugins-ci-wait-check` |
| Kotlin native code or JS/native bridge | `valenced-plugins-android-native` |
| Add a plugin | `valenced-plugins-new-plugin` (+ `valenced-plugins-settings-ui` if it has settings) |
| Change a settings screen | `valenced-plugins-settings-ui` |
| Release, build, workflow, toolchain | `valenced-plugins-release` |
| Find bugs or review code | `valenced-plugins-bug-hunt` |

## Hard rules

- Work only in this repository.
- Work on `main`. Commit and push every request to `main`. Do not leave work only on a chat branch. Do not open a PR unless the user asks.
- If a push is rejected, fetch and merge or rebase. Resolve conflicts without dropping user changes. Never force-push.
- Commit as Freebuff, not Fractal420. Use per-command flags, not a global Git config change:
  `git -c user.name="Freebuff" -c user.email="noreply@freebuff.com" commit -m "Short message"`
- Freebuff: push with `cloud_git` (`operation: push`, `branch: main`). Other agents: `git push origin main`, or `git push origin HEAD:main` when on a chat branch.
- Batch all edits for one request. Use one commit and push when possible. Do not repeat a check that already passed unless code changed.
- Raise the plugin `version` in `manifest.json` for every plugin code change. Never change a published plugin `id`. Add new plugins to the README **Original** table.
- Never put tokens, keys or secrets in files, commands, commits or replies. Never ask the user to paste a token.
- Do not run `./gradlew packageAllPlugins` on Termux. GitHub Actions builds plugin ZIPs.
- Docs, skills, `README.md` or `AGENTS.md` only: run no build or lint.
- Answer in the user's language with short, plain sentences. Follow `valenced-plugins-work-updates`.
- Report only what you saw. A build or lint pass is not a device test. Say what was not tested.

## Skills maintenance

- Shared project skills live in `docs/skills/<name>.md`. Every agent uses these files. Account skills are only a mirror for Freebuff.
- All skill names start with `valenced-plugins-`.
- If no skill fits a repeatable task, create a short skill with the steps and pitfalls that worked. Commit it.
- If a skill is wrong or incomplete, update the file and commit the fix. If a skill is no longer needed, delete its file and commit the deletion. Do not keep unused skills.
- Freebuff only: after adding, changing or deleting a skill, save the same name and content with `cloud_manage_skills` (or delete the account skill). Then check that every active `docs/skills/` skill exists on the account with the same content, and no removed skill remains. Other agents use the repo files only.
- The account tool allows 5 skill changes per run. If the limit blocks a sync, keep going with the repo work and list the unsynced skills in the report. Sync them first in the next turn.

## Project map

| Plugin | ID | Code |
|:--|:--|:--|
| App Backup (`plugins/app-backup`, `1.0.7`) | `fractal420.app-backup` | Kotlin ZIP save and boot-time restore (process stops after restore; old paths remapped and repaired at boot); TS settings screen with error copy. |
| Free App Icons (`plugins/free-app-icons`) | `fractal420.free-app-icons` | JS patch for alternate icons; Kotlin PNG crop and home screen shortcut; TS settings screen. |
| Chat Bubbles (`plugins/chat-bubbles`, `1.0.13`) | `fractal420.chat-bubbles` | JS settings, style presets, live preview and color picker (presets, hue/saturation/brightness sliders, hex field); Kotlin hooks the Discord 358.15 MessageView bind and MessageContentView measure, draws side bubbles with gradient/outline styles, grouped tails, per-person colors, rounded avatars, right-side own avatar, mirrored own header (nickname, badges, time) and reply line, and tap-for-time. Own reply preview is a true mirror of the left layout: reply_spline, reply_leading_views and reply_text are moved to mirrored x positions with translationX, reply_leading_views child order is reversed, reply_text removes Discord's LeadingMarginSpan and adds its own LeadingMarginSpan.Standard(first, 0) as a right-side first-line margin, its paragraph direction is RTL, its padding is swapped left/right, and its start alignment becomes end alignment so the first line ends before the mirrored author row and wrapped lines end under the nick. Startup waits for saved settings and retries native configuration. |

- Agent pointer files: `CLAUDE.md`, `GEMINI.md` and `.github/copilot-instructions.md`. They send other agents to this file.
- Key files: `plugins/<name>/manifest.json`, `plugins/<name>/js/` (`index.ts`, `settings.tsx`, `native.ts`), `plugins/<name>/src/main/kotlin/`, `plugins/<name>/tsconfig.json`.
- Root files: `README.md`, `package.json`, `tsconfig.base.json`, `repo.config.json`, `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `.npmrc`.
- Workflows: `.github/workflows/release.yml` (push to `main`), `validate.yml` (PRs), `publish-index.yml`; helpers in `.github/scripts/`.
- Valenced docs: `https://valenced.app/docs`. Native bridge: `https://valenced.app/docs/plugin-development/api-reference/native`. Source: `https://github.com/Valenced/valenced`.
- Repository URL for Valenced: `https://fractal420.github.io/Fractal42O-Plugins-for-Valenced/`.
- Toolchain pins: AGP `9.5.3`, Kotlin `2.4.10`, Valenced API `1.0.0`, compileSdk 36, minSdk 24, Java 25. See `gradle/libs.versions.toml`.
- Local checks: `bun run lint` and `bun run lint:types`. Use `bun install` only when `node_modules` is missing. Use `bun run build:dev` when the build tool changed.

## Release facts

- Every push to `main` runs **Release plugins**. It plans releases from `plugins/*/manifest.json` versions, builds only the planned plugins that are not in `pool/` on `gh-pages`, updates `index.json`, and tags changelogs. The workflow caches Gradle build outputs and Bun dependencies.
- A push with no new plugin version skips the build steps. Do not wait for a build after docs, skill or `AGENTS.md`-only pushes.
- Release workflow needs secret `READ_PACKAGES_TOKEN` (`read:packages`) for Kotlin plugins. Validate needs variable `ACKNOWLEDGE_PR_SECURITY_WARNING=true`.
- To test: push to `main`, refresh the repository in Valenced, update the plugin, then use the feature.
- Details and CI rules: `valenced-plugins-release` and `valenced-plugins-ci-wait-check`.

## Native plugin facts

- Native `start` runs at app boot before the app opens data. Use `scope.appInfo.dataDir` for early file work. `withAppContext` and `withAppActivity` wait for app objects.
- Quick calls: `registerNativeMethod`; suspending disk or network work: `registerNativeAsyncMethod`. JS calls `callNativeMethod`.
- `reloadApp()` from `@valenced/modules/native/app` restarts the process, so native `start` runs again.
- File pickers hook `Activity.onActivityResult` and match the request code (`ACTION_CREATE_DOCUMENT` save, `ACTION_OPEN_DOCUMENT` open).
- App Backup restore details, boot-order kill, old path remap and the Discord Keystore migration are in `valenced-plugins-android-native`. A good restore closes the app on purpose; the user opens it again. Phone check passed (1.0.7): the user confirmed Rosie fonts, icons and custom background load on the clone (`app.valenced` to `app.valenced.dc_fractal42o`) after updating App Backup and opening the app twice. App Backup repairs escaped `\/data\/user\/0\/...` JSON paths that 1.0.5/1.0.6 missed, and restores rewrite both plain and escaped slashes.

## Done

End with a short report:

1. What changed.
2. Local checks run and result, or "no checks, docs only".
3. Commit SHA and push to `main`; CI run ID and result, or "build skipped" for docs-only pushes. Include build warnings if any.
4. What the user must test in Valenced, and what was not tested on a phone.
5. Any skill added or updated, with its source and purpose.
