# valenced-plugins-ci-wait-check

Use this skill when waiting for the Release plugins, Validate or publish-index workflow.

1. Confirm an active job exists. For GitHub Actions, list runs for the pushed commit SHA and check that a run exists with status `queued` or `in_progress`. Do not wait for an older commit's run.
2. Know what the workflow will do:
   - The Release plugins workflow runs on every push to `main`.
   - A push with no new `manifest.json` version (for example docs, skills, `AGENTS.md` or README only) has plan count 0, so the build and publish steps skip. Do not wait for a long build. Check the run conclusion once if needed.
   - A new plugin version starts the Gradle build with `./gradlew --no-daemon packageAllPlugins`.
3. If no active run exists, continue immediately. Do not sleep or guess.
4. Set the first wait from the last completed run of the same workflow. Get its run time: `completed_at` minus `run_started_at`. Wait that time minus 20 seconds first. Do not use a fixed wait. Example: if the last run took 95 seconds, wait 75 seconds first.
5. After the wait, check the job with its run ID. Read the job `status`, `conclusion` and any failed step.
6. If the job is still running, wait 15-20 seconds and check again. Stop as soon as it finishes.
7. On success, read the build log for warnings. Then stop. Do not repeat a check that already passed unless code changed.
