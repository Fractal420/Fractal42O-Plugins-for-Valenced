# valenced-plugins-token-light-work

Use this skill to keep token use low. Adapted from Clone Keeper's project skills.

1. Read `valenced-plugins-repo-map`, then only the skills the task needs. Do not read every skill.
2. Find symbols with file search and glob tools. Read 1-3 short ranges with the file read tool. Read a whole plugin only when a review needs it.
3. Batch independent searches, reads and edits in one response. Do not repeat a search, read or passed check.
4. Keep command output short: send long output to `tail`, and keep the command's own exit status (for example `${PIPESTATUS[0]}`). Print counts, names or pass/fail, not full logs, JSON blobs or binary data.
5. Do not read large files such as `repo.config.json` (base64 icon), lockfiles or build output.
6. Reuse temp folders under `/tmp` for native stubs or test files. Remove temp files from the repo before commit.
7. Check only the workflow run for the pushed commit SHA. Follow `valenced-plugins-ci-wait-check`.
8. Finish with the short report from `valenced-plugins-work-updates`.
