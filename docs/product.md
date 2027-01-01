# Product

How ekko behaves and why. UI layout and visuals are in the prototype
(`docs/design/prototype.html`) and in `ux.md`.

## What it is

A player for relistening to one podcast that has run since 2006, split across two feeds:
the **RR era** (Radioresepsjonen) and the **Papaya era** (current, still publishing). Shown
as one merged timeline. One user. The core use is "play from wherever I was", sometimes
moving away when an episode feels too familiar or doesn't fit the mood. Play and forget.

Episodes have **no titles**: they're identified by date, plus a short extra for specials
(e.g. "live med publikum"). They have descriptions.

### No titles shown; the running number is display only
The UI shows date and `#number`. The number runs across both eras.
- **Why:** that's how the developer thinks about the show.
- **Assumes:** feeds keep their episode order; identity uses a stable ID, never the number
  (see `architecture.md#stable-episode-id`).

## Listening

### A listen counts when the episode is finished
Finished within a few seconds of the end. Each completed listen is an **event**; counts are
derived.
- **Why:** an event keeps when each listen happened; a counter doesn't.
- **Rejected:** a percentage threshold — the outros are short, so "finished" is clear.

### Listening time is recorded from the start
Each unbroken stretch of actual playback is kept as a session: the episode, when it happened and
which part of the episode it covered. It grows while it plays and is never changed afterward.
Total listening time is derived from the sessions. No statistics screen yet.
- **Why:** neither time heard nor which parts were heard can be reconstructed later, from positions
  or from listen events.

### Seeded history
Every episode numbered below the first unheard one starts at 1 listen with no date, the rest
at 0.
- **Why:** enough for the lanes to work, from a single point in the show. They care whether and when an
  episode was heard, not how often. No date, because nobody knows it.
- **Rejected:** a count per era — puts one person's habits in the code.

### First launch asks for two dates
Where Kronologisk starts, and from when nothing has been heard. Each stands for the first episode
aired on or after it. It is asked once; there is no way to redo it in the app
(`server.md#fixing-a-wrong-marker`).
- **Why:** a date is easier to remember than an episode number.

### Positions expire after two weeks
Each episode keeps its position, except positions older than two weeks are dropped. The
current episode's position never expires, and that holds for every lane's current episode.
- **Why:** a half-heard episode from a month ago is effectively unheard; resuming deep in
  it is confusing. Positions "fade away as they're forgotten".

### Rewind on resume, graded by age
Resuming rewinds a little after a short pause and more after days.
- **Why:** restores context without making you hunt for it.

The app says how far it went back and offers to undo, for a few seconds after resuming. The
notification and lock screen just jump.
- **Why:** an unexplained jump looks like a fault, and a long one after a sleep timer is wrong if
  you never fell asleep.

### Continue only with a sleep timer
Without a timer, when an episode ends the next one is queued **paused**. With a timer,
playback continues until the timer ends.
- **Why:** prevents hours of unattended playback; the timer is the explicit "keep going".

## Lanes

Three ways to play; not independent features. The active lane decides what plays next.

### Kronologisk — the main pass
Plays all episodes in order. Its position, the **chronological marker**, is the main
bookmark.
- **Why:** sequential play suits a show that references earlier episodes, and one pass
  through everything is the simplest way to avoid repeats and maximize variety.

### The episode you are on is never swapped out
Only picking a lane changes it; anything the app does on its own leaves it alone.
- **Why:** having what you are listening to replaced is never wanted.

### Uhørt — catch-up
Plays never-heard episodes in order. Shows how many are left. New episodes only change the
count; no notification or hint.
- **Why:** catching up is an occasional choice, not something to be nagged about.

### Avstikker — "Prøv lykken"
A detour: a weighted random start, then **sequential** play from there until you switch
lane. A die rerolls the start.
- Skips unheard episodes, which belong to Uhørt, and those heard in the last **6 months**, both
  at the start and along the way. May go back or forward in time.
- **Why:** sequential after a random start keeps context; sessions are rarely more than two
  ~1-hour episodes.
- **Rejected:** shuffling every episode — breaks the references between episodes.

### The detour start favors what was heard longest ago (tentative)
An episode's chance is proportional to the time since it was last heard. A listen with no date
is from before ekko: it weighs as much as the longest ago.
- **Why:** the simplest weighting that moves away from the familiar.
- **Rejected:** picking the best of several random candidates — one more number to tune.
- **Revisit if:** detours keep landing in the same years, or feel too familiar.

### No "Neste" button
There's no skip-to-next-episode control.
- **Why:** skipping in Kronologisk silently moves the main marker; repeated skipping is
  really "find an episode", which the list does.
- **Revisit if:** skipping is genuinely missed. Then: marker commits only after ~1 minute of
  listening, skips recorded separately from listens, and an undo toast.

### Playing from the list (tentative)
Tapping an episode plays it. If a lane is on it, that lane takes over. Otherwise an unheard
episode plays in Uhørt, and any other starts an Avstikker there. Never moves the marker. A detour
that was left does not count as being on its episode. Compilations are not listed. The rule is in
`LaneRulesTest`.
- **Why:** the list is for finding an episode, so it should not need a choice of lane as well. A
  left detour has no downloads to go back to, and no lane has a place for a compilation.

## Sleep timer

Options: off, 20/40/60 min, a custom 1–240 minutes, end of this episode.
The custom value is remembered.

### A minute timer is a time of day
It keeps running while playback is paused; if the time passes then, it is simply off.
- **Why:** pausing during a timer is rare.
- **Rejected:** freezing it while paused — more state for that rare case.

### Play soon after it ran out starts it again
Resuming within a few minutes restarts the same timer; later, it stays off.
- **Why:** that soon, you are still awake and still going to sleep. Pocket Casts does the same.

### A longer timer rewinds further
Resuming long after a minute timer stopped playback rewinds by a share of the timer's length.
Resuming right away goes back only over the fade.
- **Why:** a late resume means you probably fell asleep somewhere during the timer. Right away,
  you are awake, but what faded out was hard to hear.

### Only minute timers fade out
- **Why:** an episode ends by itself, and a fade would swallow its ending.

### No "end of the next episode"
The only timer counted in episodes is the end of this one.
- **Why:** a longer one would not be used.

## Media controls

Notification and lock-screen controls via the platform media session. Title is the date,
subtitle `#number · lane`. **Previous/next skip −30/+30 seconds**, including from headphones.
The notification shows skip-30 buttons for the same actions. No special headphone gestures.
- **Why:** with sequential lanes, "next episode" from a headphone press would move the
  marker by accident (see *No "Neste" button*).

## Downloads

### Keep N ready per lane
Each lane keeps the episode it is on and the 3 after it downloaded, on wifi only. A metered
wifi, such as a phone hotspot, does not count.

### A detour is kept only while you are on it
Switching away from Avstikker removes its downloads.
- **Why:** switching back rolls a new start, so they would not be played.
- **Assumes:** nothing takes up a detour that was left. The episode list starts a new one instead
  (see *Playing from the list*).

A newly rolled detour therefore needs network until it has downloaded.

### Extra episodes for trips
The download center adds +5/+10/+20 from the **current lane** (tentative). An extra is kept until
it has been heard since it was asked for, or until the extras are removed, also after a switch of
lane. The rules are in `DownloadRulesTest`.
- **Why:** they were asked for. "Heard since" because a detour's episodes are all heard already.

### When downloads need attention
- Waiting for wifi with enough ahead: no hint on the main screen.
- **Few left** (tentative rule: downloads waiting for wifi, and under ~2 hours ready to play
  in the current lane): amber warning, with an offer to download over mobile data.
- Mobile data is allowed until the download queue is empty, including what is added
  meanwhile. Then it is wifi only again.
- **A failed download:** red. The only red state.
- **Why:** no wifi is normal and harmless until you're about to run out. Losing the network
  leaves downloads waiting rather than failed, so failures are not sorted by cause.

## Backup status

Shown only once backups have not succeeded for days, with how long (`BackupRulesTest`). A server
that is away for a night is normal, and nothing is lost in the meantime.

## Open questions

- Playback speed: not in v1 unless missed.
- Which settings are user-visible (cooldown, episodes ready per lane, wifi-only, storage limit).
  The prototype's stepper and wifi switch on the download page are not built.
- Different artwork per era.
- Accessibility: large text, TalkBack labels.
