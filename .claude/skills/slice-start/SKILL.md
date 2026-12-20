---
name: slice-start
description: "Start a slice: read context, check decisions, propose a design note"
argument-hint: "<slice number>"
disable-model-invocation: true
---

Start slice $ARGUMENTS.

1. Read `docs/status.md`, the slice in `docs/plan.md`, and the docs for the areas it touches.
2. Check every **Assumes**, **Revisit if** and `(tentative)` entry in those areas against this
   slice. Raise any that fire before going further.
3. In plan mode, write a short design note: the pieces, how they connect, the library types
   involved, and real alternatives where they exist (one line each). Follow the standard
   unless there's a recorded reason not to.
4. Propose the split: which gaps the developer writes, which tests Claude writes first, what
   Claude writes. Include what the developer should learn here, and links to the official docs
   worth reading first.
5. Stop and wait for the developer to agree or adjust.
