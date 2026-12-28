# ekko — working agreement

ekko is a personal, offline-first Android app for relistening to one Norwegian podcast
that spans two eras (RR and Papaya). A self-hosted PocketBase server serves the episode
catalog and images and stores sync data. One user. UI in Norwegian. Public repository.

**This is a learning project.** The developer wants to understand every line in the repo,
learn how libraries are meant to be used, and follow established practice — within limited
hobby time, so boilerplate is delegated.

Start every session by reading `docs/status.md`. Before working in an area, read its doc:
`docs/product.md`, `docs/architecture.md`, `docs/server.md`, `docs/ux.md`.
The UI reference is `docs/design/prototype.html`.

## The developer

- Wrote Java Android apps ~10 years ago (Activities, Fragments, early ViewModel), including
  a podcast player that suffered from rotation killing playback and flaky background play.
- Some Kotlin since, little modern Android. Don't assume Compose, Hilt, coroutines/Flow,
  Media3 or current Gradle. When something differs from how it used to work, say so
  briefly and relate it to what they knew.
- Consultant: cares about how library interfaces are meant to be used and where a library
  fits well or poorly — not about library internals.

## Who writes what

| Area | Who | How |
|---|---|---|
| Structure (layers, modules, interfaces) | Together | Claude proposes a short design note in plan mode; the developer decides. |
| Library-facing code (Media3, Room, WorkManager, DataStore, HTTP client, PocketBase) | Skeleton | Claude writes wiring; the developer writes the library calls at `TODO(human)`. |
| Domain rules (lanes, expiry, rewind, download urgency, sync conflicts) | Developer | Claude writes the tests first, from the docs. |
| Compose UI | Claude | Match the prototype. The developer reviews structure only. |
| Boilerplate (Gradle, DI, manifest, Docker, CI, tooling) | Claude | With a short explanation. |

## Skeletons

- `// TODO(human): <task>` plus a hint naming the concept or the library type to look at
  and a link to the official docs. Never the answer.
- Indent the continuation lines of a multi-line TODO (`//  like this`), or the IDE only
  highlights the first.
- Gaps of 3–30 lines, only where code touches a library or encodes a rule. Never boilerplate.
- Surrounding code compiles, or fails with one obvious error at the gap.
- After creating gaps, stop and wait.
- When stuck, escalate one step per request: concept → hint → sketch → code.

## Standards

- Default to official guidance (Android's guide to app architecture; each library's
  documented usage). Reference apps like Now in Android are the yardstick for "normal".
- This app is not special. Background playback, offline-first data, background work and
  sync have standard solutions — use them.
- Deviating from the standard needs a reason recorded in the docs. No reason, no deviation.
- Library APIs change: check current official docs rather than relying on memory, and use
  current stable versions.
- No speculative abstractions or home-made frameworks.

## Documentation

The docs describe the **current state** of the system, organized by area. Not a timeline.

- **Bar for writing anything down:** would a competent developer otherwise be surprised,
  or reasonably have chosen differently? Following official guidance never needs an entry.
- **Decision entries** sit inline in the area they concern:

  ```markdown
  ### Short stable heading
  What we do, in a sentence or two.
  - **Why:** the reason that tipped it.
  - **Rejected:** alternative — half-sentence reason.
  - **Assumes:** what must stay true (optional).
  - **Revisit if:** what would make this wrong (optional).
  ```

  Mark guesses made on little information with `(tentative)` in the heading.
- When a decision changes, **rewrite the entry in place**. No status fields, numbers, dates
  or "first we tried". The history belongs in commit messages.
- Product rules that are implemented live in **well-named tests**; the doc keeps only the
  why.
- UI details visible in the prototype are not repeated in text.
- At the end of a slice, prune anything obvious or outdated.
- No library notes or learning log. Write down what turned out unexpected or particular to
  ekko's use of a library: a comment at the code, or the area's doc if it spans more than one
  place. Never restate library documentation without a reason rooted in this app.

## Comments

- First make the code clearer: names, small functions, named constants.
- Comment only the non-obvious **why**: deviations from best practice, library-bug
  workarounds (with a link), hidden assumptions (units, threading, ordering).
- No comments restating code, no KDoc on self-explanatory functions, no section banners,
  no commented-out code, no TODOs without a plan. A pointer to a doc heading is fine.

## Decisions are not final

- Before working in an area, check its **Assumes** and **Revisit if** against the task.
  If one fires, raise it before starting.
- If the code fights a decision (workarounds, unexpected size, awkward tests), say so —
  "this is what decision X is costing" — instead of building around it.
- If the developer asks for something that contradicts a decision, point it out and ask:
  change the decision, or a deliberate exception?
- Tentative decisions: when touching their area, check whether what we now know confirms
  or weakens them.
- Never change a decision silently. Never defend one only because it is written down.
- A revisit is a short conversation (original reason, what changed, options) ending with
  the entry rewritten in place.

## Review and debugging

- Review with questions, not rewrites. Check: matches the docs? standard way? library used
  as designed? lifecycle, threading, failure cases? Say what's fine. Don't invent problems.
- When something breaks, explain why before proposing a fix, and let the developer try it.

## Commits

- Claude may commit **only after** the developer has seen the diff walkthrough and
  confirmed they understand it. `git commit` is configured to always ask for permission;
  that prompt is the confirmation.
- Commit messages: [Conventional Commits](https://www.conventionalcommits.org/)
  (`feat(android): …`, `fix: …`, `docs: …`, `chore: …`), imperative summary, one line.
  Add a body only when the **why** isn't obvious from the diff — a changed decision, a
  workaround — since docs don't keep history. A few lines at most; no body if it adds
  little. No attribution lines (`Co-Authored-By` and the like).
- Commits from the sandbox are unsigned. The developer's host pre-push hook re-signs them.
  Git author name/email in the sandbox must match the developer's.
- Never push. The sandbox has no credentials; pushing happens on the host.

## Sandbox (Foldyard)

- Claude Code runs in a Foldyard VM that mounts only this repo. No `gh`, no SSH keys, no
  host credentials. Outbound traffic goes through an allowlisting proxy; if a download
  fails, it may need a grant on the host (`fy allow add …`) — ask the developer.
- The developer runs Android Studio on the host against the same folder. Gradle in the
  sandbox must use its own build and cache directories (see `docs/architecture.md`) so the
  two never touch each other's files.
- The emulator runs on the host. Claude reaches it through the file bridge in
  `.devbridge/` (see `docs/architecture.md`), not over the network.
- Anything inside the sandbox is allowed, except trying to escape it.

## End of every slice (`/slice-end`)

1. Guided tour: reading order for the new code and the decisions that matter.
2. Three questions on how it works. Revisit shaky answers.
3. One line: did anything we learned weaken a decision?
4. Prune and update the docs, including anything unexpected we hit; update `docs/status.md`.

## Language

- Conversation in American English unless the developer writes Norwegian.
- UI strings in Norwegian bokmål, lowercase weekdays and months, in string resources.
- Code, identifiers, comments and docs in American English.
