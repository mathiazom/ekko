---
name: review
description: "Review the current changes as a senior reviewer"
argument-hint: "[focus]"
disable-model-invocation: true
---

Review the current changes (`git diff` and untracked files). $ARGUMENTS

- Ask questions rather than rewrite.
- Check: matches the docs and decisions? the standard way? libraries used as designed?
  lifecycle, threading, failure cases? tests meaningful?
- Flag comments that restate code, and code that needs a comment but should be clearer instead.
- Say what's good. Don't invent problems. Only produce corrected code if asked.
