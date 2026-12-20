---
name: revisit
description: "Reconsider a recorded decision"
argument-hint: "<decision or topic>"
disable-model-invocation: true
---

Revisit the decision about: $ARGUMENTS

1. Find the entry. State its reason and assumptions.
2. What has changed since? What did we learn?
3. Options now (including keeping it), each with its trade-off in a line.
4. Recommend one, then wait. If it changes, rewrite the entry in place (current state, why,
   rejected alternatives, revisit-if) and update affected code or plan. No history in the doc;
   the reason goes in the commit message.
