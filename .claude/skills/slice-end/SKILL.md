---
name: slice-end
description: "Close a slice: tour, questions, decision check, docs"
disable-model-invocation: true
---

Close the current slice.

1. Guided tour: a reading order for the new code (3–6 files) and the decisions that matter.
2. Ask three questions on how it works (lifecycle, failure cases, why this library API). Wait for
   answers; revisit anything shaky.
3. One line: did anything we learned weaken a decision? If so, suggest `/revisit`.
4. Prune the docs: remove anything obvious, outdated or now covered by tests. Add entries only for
   choices that meet the bar in `CLAUDE.md`.
5. Update `docs/status.md`.
6. Remind the developer to update `docs/learning-log.md` and the relevant library notes.
