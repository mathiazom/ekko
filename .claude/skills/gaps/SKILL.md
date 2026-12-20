---
name: gaps
description: "Build the skeleton with TODO(human) gaps for the agreed design"
argument-hint: "[notes]"
disable-model-invocation: true
---

Build the skeleton for the agreed design. $ARGUMENTS

- Write wiring, boilerplate and UI fully. Write tests first for any domain rules.
- Leave `TODO(human)` gaps only where code touches a library or encodes a rule (3–30 lines),
  each with a hint naming the concept or library type and a link to official docs. No answers.
- The code must compile, or fail with one obvious error at a gap.
- Finish with a short list of the gaps in a sensible order, then stop and wait.
