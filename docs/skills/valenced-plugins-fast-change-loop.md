# valenced-plugins-fast-change-loop

Use this skill for every change in this repository. Adapted from Clone Keeper's project skills.

## Steps

1. Pick skills with `valenced-plugins-repo-map`. Use `valenced-plugins-token-light-work` for short reads and output.
2. Check `git status` and `git log -3 --oneline`. Keep existing changes.
3. Make all edits for the request in one batch. Group small related fixes so the user tests once.
4. Run the smallest local check that covers the change:
   - JS/TS: `bun run lint` and `bun run lint:types`. If `node_modules` is missing, run `bun install` first. Format changed files with `./node_modules/.bin/biome check --write <files>`.
   - Kotlin/native: compile locally only if JDK 25, `kotlinc`, Android 36 `android.jar`, `xposed.jar`, `coroutines.jar` and Valenced API stubs are available. Otherwise push and read the Release plugins build log. Say which check ran.
   - Build scripts or dependencies: `bun run build:dev` after `bun install`.
   - Docs, `AGENTS.md`, skills or `README.md` only: run no build or lint.
   Do not repeat a check that passed unless code changed. Never hide a failure; fix the cause or report it.
5. For plugin code changes, raise `version` in that plugin's `manifest.json` (for example `1.0.2` to `1.0.3`). Never change a published plugin `id`. For a new plugin, add a row under **Original** in `README.md`.
6. Commit once with per-command identity:
   `git -c user.name="Freebuff" -c user.email="noreply@freebuff.com" commit -m "Short message that says what changed"`
7. Push the commit to `main`:
   - Freebuff: `cloud_git` with `operation: push`, `branch: main`.
   - Other agents: `git push origin main` (or `git push origin HEAD:main` if on a chat branch).
   Do not leave the work only on a chat branch. If the push is rejected, fetch and merge or rebase, then push again. Do not force-push.
8. After a push, follow `valenced-plugins-ci-wait-check` when a new plugin version starts a build. A docs-only push skips the build steps; do not wait for a build.
9. Report as `valenced-plugins-work-updates` says. Include the commit SHA, check results, CI result, and what was not tested on a phone.

## Pitfalls

- Do not commit `build/` folders, temp files or stubs.
- Do not run `./gradlew packageAllPlugins` on Termux.
- Do not bump the version for docs-only changes.
- Do not push only a chat branch and stop.
