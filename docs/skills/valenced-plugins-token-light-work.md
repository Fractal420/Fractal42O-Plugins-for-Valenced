# valenced-plugins-token-light-work

Use this skill at the start of work in this repository to keep token use low.

1. Read `valenced-plugins-repo-map`, then only the skill that fits the task. Do not read every skill.
2. Find symbols with `code_search` (small `maxResults`) and `glob`, then read 1-3 short ranges with `read_files`. Do not read all files of a plugin unless the task needs it.
3. Batch independent searches, reads and edits in one response. Do not repeat a search or a check that already passed.
4. Keep command output short: pipe long output to `tail`, and keep `PIPESTATUS[0]` as the exit check. Print summaries (counts, names, pass/fail), not full logs, JSON or binary output.
5. Reuse existing local tooling and temp folders under `/tmp` for native stubs or test files. Remove temp files from the repo before commit.
6. Check only the workflow run for the pushed commit SHA. Follow `valenced-plugins-ci-wait-check`.
7. Finish with a short report: changes, checks, CI run and result, and what was not tested on a device.
