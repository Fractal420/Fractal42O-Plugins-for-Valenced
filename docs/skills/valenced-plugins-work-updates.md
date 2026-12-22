# valenced-plugins-work-updates

Use this skill for user updates during work in this repository. Adapted from Clone Keeper's project skills.

## Progress updates

1. Start with one short sentence: the plan and the first step.
2. Write one or two short sentences at each main step:
   - you found the cause or a key fact;
   - you start a change or a batch of edits;
   - a check or build passes or fails (name the check and result);
   - CI starts (run ID) and ends (pass or fail);
   - you are blocked or need a decision.
3. Write no update for tiny routine steps such as reading a file, committing or pushing.
4. During a CI wait, do not write an update for every poll. Write when the wait starts and when it ends.
5. Do not repeat "Working on it". Each update must state something new and true: what is true now and what comes next.
6. Never say a thing is done before you saw it pass.

## Final report

1. What changed (files and behavior).
2. Local checks run and result, or "no checks, docs only".
3. Commit SHA, push to `main`, CI run ID and result, and build warnings if any.
4. What the user must test in Valenced (refresh repository, update plugin, use the feature) and what was not tested on a phone.
5. Any skill added or updated, with its source and purpose.

## Style

- Use the user's language. Write short sentences and common words.
- Explain a tool or term the user did not use.
- Keep it short: the user reads on a phone. Do not open with a long plan.
