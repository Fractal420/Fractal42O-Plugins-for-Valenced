# valenced-plugins-ci-wait-check

Use this skill when waiting for the Release plugins, Validate or publish-index workflow. Adapted from Clone Keeper's project skills.

1. Use the pushed commit SHA. Get it with `git rev-parse HEAD`. Do not check an older run.
2. Find the run for that SHA with the GitHub tool or `gh`:
   `gh run list --branch main --commit <SHA> --limit 5`
   If no run exists or it is already complete, read its result once and stop.
3. Know what the run will do:
   - **Release plugins** runs on every push to `main`.
   - A push with no new `manifest.json` version (docs, skills, `AGENTS.md`, `README.md` only) has plan count 0. Build and publish steps skip. Do not wait for a build. Check the conclusion once if needed.
   - A new plugin version runs one `./gradlew --no-daemon package<PluginName>` task per planned plugin in CI.
4. If the run is `queued` or `in_progress`, set the first wait from the last completed run of the same workflow. Get its time (`completed_at` minus `run_started_at`) and wait that time minus 20 seconds. Do not use a fixed wait. Example: a 95 second run means wait about 75 seconds. If there is no past run, wait 30 seconds.
5. Poll the run and its job: `gh run view <RUN_ID> --json status,conclusion,jobs` (or the GitHub tool). Read `status`, `conclusion` and any failed step. If still running, wait 15-20 seconds and check again. Stop as soon as it finishes.
6. On failure, read the failed log (`gh run view <RUN_ID> --log-failed`) and fix the cause.
7. On success, read the build log for warnings. Stop after that. Do not repeat a passed check unless code changed.

## Pitfalls

- Do not wait for a run that is not for the pushed SHA.
- Do not sleep without an active job to wait for.
- Do not use a long fixed wait instead of the last run time.
- Do not wait for a build when only docs or skills changed.
