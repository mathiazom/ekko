# Media3 (ExoPlayer, session)

## What it's for
Playing media, keeping it alive in the background, and exposing it to the system
(notification, lock screen, headphones) through a media session.

## The core interface
- `ExoPlayer` behind `Player`.
- `MediaSessionService` with `MediaSession`: the service owns the player.
- `MediaController` with `SessionToken`: the UI's remote control, built async.
- `ForwardingPlayer`: changes behaviour for every controller.
- `CommandButton`: buttons in the system controls.
- `Player.Listener`: how to follow what the player does.
- `MediaSession.Callback`: how the session asks the app for decisions, such as what to resume.
- `MediaButtonReceiver`: lets a media button start the service when the app isn't running.

## How it's meant to be used
The service owns the player and session; the UI only holds a controller. Setup follows the
background-playback page.

Anything that must happen whenever something plays (saving, statistics) is a `Player.Listener`
in the service. Each callback answers a different question:

| Callback | Says |
|---|---|
| `onPlayWhenReadyChanged` | playback is wanted, or not (the user's intent) |
| `onIsPlayingChanged` | audio is coming out, or not (false while buffering or in a call) |
| `onPlaybackStateChanged` | idle, buffering, ready or ended |
| `onPositionDiscontinuity` | the position jumped, from where to where, and why |
| `onMediaItemTransition` | another item is now the current one |

Resumption takes two things: the receiver in the manifest, and `onPlaybackResumption` returning
the items and start position.

## Fits well
Background playback, notification, audio focus, unplugged headphones and media keys come with
little code. The player surviving the UI follows from the service owning it.

## Fits poorly
- Much of the session API is `@UnstableApi`, so updates can break compilation.
- Async calls return `ListenableFuture`, not coroutines.
- Unit testing is awkward: `BasePlayer` makes most convenience methods final, and
  `Player.Commands` needs real Android classes (Robolectric). `SimpleBasePlayer` is the way to a
  fake player that sends real callbacks.
- The system's resume card needs a `MediaLibraryService`, even with a single thing to resume.

## Pitfalls we hit

### Previous/next with a one-item playlist
The player reports no previous/next, and controllers hide the buttons or ignore the keys. A
`ForwardingPlayer` must override both `isCommandAvailable` and `getAvailableCommands`: the
first doesn't read the second.

### Connecting a controller
- Releasing a pending controller future cancels it: `get()` throws `CancellationException`
  (unchecked), not `ExecutionException`.
- A new controller after rotation or a restart may find the service already playing: don't
  load the item it already holds, and never swap items while it plays.

### Observing state
Position changes during playback aren't announced: poll. Seeks while paused arrive as
`EVENT_POSITION_DISCONTINUITY`.

### After a jump, the player is already at the new place
In `onPositionDiscontinuity`, `currentPosition` is the new position; where it came from is only in
`oldPosition`. Swapping the item is a jump too (`DISCONTINUITY_REASON_REMOVE`), and it arrives
before `onMediaItemTransition`, so anything about the old item must be finished there.
`PositionInfo.positionMs` is stable API; `PositionInfo.mediaItem` is not.

### Resumption
- `onPlaybackResumption` returns a Guava `ListenableFuture`. Use
  `kotlinx.coroutines.guava.future`; `kotlinx.coroutines.future.future` has the same name and
  makes a `CompletableFuture`.
- The variant with `isForPlayback` is `@UnstableApi`.
- Fail the future when there is nothing to resume.

## Useful official docs
- https://developer.android.com/media/media3/session/background-playback
- https://developer.android.com/media/media3/session/control-playback
- https://developer.android.com/media/media3/exoplayer/listening-to-player-events
- https://developer.android.com/media/implement/surfaces/mobile
