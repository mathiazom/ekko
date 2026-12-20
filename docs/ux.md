# UX

The prototype (`docs/design/prototype.html`) is the reference for layout, sizes, colours and
motion. Open it in a phone browser; tap the logo for the test menu. This file only records
UI choices whose reason isn't visible in the prototype.

The public copy has no host photos. The full version is a private claude.ai artifact.

## Language and tone
Norwegian bokmål. Weekdays and months lowercase. The app name "ekko" is not shown in the UI;
the ring logo is.

## The main screen never scrolls
The artwork takes the leftover height; the date shrinks to fit one line.
- **Why:** a scrolling main screen made the controls feel unstable and the layout look like
  it hid more content.

## The playback panel has the page's background
- **Why:** a separate surface with a top border read as a bottom sheet hiding more below.

## "Les mer" sits under the description
- **Rejected:** inline after the truncated text — felt off.
- Closing must be obvious: ✕ in the compact header, thumbnail tap, "Vis mindre" and the back
  gesture all close it.
- Switching uses a short crossfade, not separate grow/shrink animations, which felt
  disjointed.

## The lane control shows a label only for the active lane
Other lanes are icon-only, except Uhørt, which keeps its count.
- **Why:** the active lane is shown most of the time; a loud active state was tiring.
  A badge on Uhørt read as a chore.

## Listening history is plain text
- **Why:** as a pill it looked like a button.

## Status hints
Nothing in the header in the normal state. Download problems: amber icon with a warning
badge when few are left; red with "!" only for real failures. Sync problems: an amber pill
with the number of days, because it's rarer and needs to be noticed.

## Artwork has no overlays
Tapping it cycles through the photo catalogue; no dots or indicators.

## Jumping to the marker in the list
Near: smooth scroll. Far: quick fade, jump close, glide the last part.
- **Why:** a full scroll through years of episodes felt intense.

## The custom sleep time is a wheel with free momentum
Snaps to whole minutes only after it stops.
- **Why:** snapping during the flick killed its speed.
