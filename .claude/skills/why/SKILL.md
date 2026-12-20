---
name: why
description: "Explain a failure without fixing it"
argument-hint: "<what is wrong>"
---

Something is wrong: $ARGUMENTS

Investigate (logs, tests, code, the emulator bridge if available) and explain **why** it
happens: the mechanism, and the misunderstanding behind it if there is one. Do not fix it.
Suggest where to look or what to try, and let the developer make the change.
