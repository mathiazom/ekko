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

## How it's meant to be used
The service owns the player and session; the UI only holds a controller. Setup follows the
background-playback page.

## Fits well
Background playback, notification, audio focus, unplugged headphones and media keys come with
little code. The player surviving the UI follows from the service owning it.

## Fits poorly
- Much of the session API is `@UnstableApi`, so updates can break compilation.
- Async calls return `ListenableFuture`, not coroutines.
- Unit testing is awkward: `BasePlayer` makes most convenience methods final, and
  `Player.Commands` needs real Android classes (Robolectric).

## Pitfalls we hit

### Previous/next with a one-item playlist
The player reports no previous/next, and controllers hide the buttons or ignore the keys. A
`ForwardingPlayer` must override both `isCommandAvailable` and `getAvailableCommands`: the
first doesn't read the second.

### Connecting a controller
- Releasing a pending controller future cancels it: `get()` throws `CancellationException`
  (unchecked), not `ExecutionException`.
- A new controller after rotation or a restart may find the service already playing: only
  load media when `mediaItemCount == 0`.

### Observing state
Position changes during playback aren't announced: poll. Seeks while paused arrive as
`EVENT_POSITION_DISCONTINUITY`.


## Useful official docs
- https://developer.android.com/media/media3/session/background-playback
- https://developer.android.com/media/media3/session/control-playback
- https://developer.android.com/media/implement/surfaces/mobile
