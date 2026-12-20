---
name: diff
description: "Walk through the diff and propose a commit"
argument-hint: "[notes]"
disable-model-invocation: true
---

Prepare a commit. $ARGUMENTS

1. Run the format/lint/test checks; fix only formatting.
2. Walk through the diff: reading order, what changed, and anything non-obvious — especially in
   code Claude wrote.
3. Propose a commit message: imperative summary; body with what and **why**.
4. Ask whether the developer understands the change and wants to commit. Only after a clear yes,
   stage and commit with that message (the permission prompt is the final confirmation).
   Never push.
