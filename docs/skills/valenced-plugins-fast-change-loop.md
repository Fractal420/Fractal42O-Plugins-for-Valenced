# valenced-plugins-fast-change-loop

Use this skill for each code change in this repository.

1. Read `valenced-plugins-repo-map` and only the skill that fits the task. Use `valenced-plugins-token-light-work` for short reads and output.
2. Plan all edits for one request and apply them in one batch. Group small related fixes so the user tests once.
3. Run the smallest local check for what changed:
   - JS/TS: `bun run lint` and `bun run lint:types`.
   - Kotlin/native: compile with JDK 25, `kotlinc`, Android 36 `android.jar`, `xposed.jar`, `coroutines.jar` and Valenced API stubs when that local setup exists. Otherwise push and read the Release plugins build log. Say which check ran.
   - Build scripts or dependencies: `bun run build:dev` after `bun install`.
   - Docs, `AGENTS.md`, skills or `README.md` only: no build or lint check.
   Do not repeat a check that already passed unless code changed.
4. For a plugin code change, raise `version` in that plugin's `manifest.json`. Do not change a published plugin `id`. Add a new plugin to the README **Original** table.
5. Commit as `Freebuff <noreply@freebuff.com>` with a message that says what changed. Always land the work on `main`: commit locally and push with `cloud_git` (`operation: push`, `branch: main`). Do not leave work only on a chat branch.
6. After a push, follow `valenced-plugins-ci-wait-check` when a new plugin version starts a build. A push with no new version skips the build steps; do not wait.
7. Report: what changed, local checks, CI run ID and result, warnings found, what was not tested on a device, and how the user can test in Valenced (refresh repository, update plugin, then use the feature).
