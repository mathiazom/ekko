# UX

The prototype (`docs/design/prototype.html`) is the reference for layout, sizes, colors and
motion. Open it in a phone browser; tap the logo for the test menu. This file only records
UI choices whose reason isn't visible in the prototype.

The public copy has no host photos. The full version is a private claude.ai artifact.

## Language and tone
Norwegian bokmål. Weekdays and months lowercase. The app name "ekko" is not shown in the UI;
the ring logo is.

## Dark only, with our own colors
The app has the prototype's palette whatever the phone is set to, and no dynamic color.
- **Why:** the look is part of the design: warm dark, for listening in bed.
- **Rejected:** a light theme — a second palette to design that would not be used. Material You
  dynamic color — replaces the palette with one from the wallpaper.
- **Revisit if:** the app is hard to read in daylight.

## The main screen never scrolls
The artwork takes the leftover height; the date shrinks to fit one line.
- **Why:** a scrolling main screen made the controls feel unstable and the layout look like
  it hid more content.

## A low window has two panes
In landscape the artwork sits beside the rest, the summary drops the description and the play
button is smaller. The episode list puts its filters and month navigation beside the list.
- **Why:** stacked, the controls alone nearly fill the height.
- **Rejected:** locking to portrait — Android's guidance discourages it, and large screens ignore
  the lock.

## The playback panel has the page's background
- **Why:** a separate surface with a top border read as a bottom sheet hiding more below.

## The screens behind the main one have a player bar
A slim bar under the episode list and the download center, not in the prototype. It is flat, with
the progress line as its top edge, and tapping it goes to the main screen.
- **Why:** pausing, or seeing what is playing, shouldn't mean going back. Rounded corners or a
  shadow would make it read as a sheet to pull up.
- **Rejected:** ±30 s, lane control or sleep timer in it; a bar that drags up into the main screen.

## Screen transitions follow Google, not the prototype
Forward and back use Material 3's horizontal shared axis. The back gesture previews the same
slide in reverse, with the fade through from Android's predictive back design guidance.
- **Why:** the platform's standard motion, and a screen should leave the way it came.
- **Rejected:** the guidance's shrinking preview — unrelated to how the screen arrived;
  Navigation 3 1.2.2's defaults — a slow crossfade and a much deeper shrink; the prototype's
  full-width slide.
- **Revisit if:** a stable Navigation 3 ships defaults that match; then drop ours.

## "Les mer" sits under the description
- **Rejected:** inline after the truncated text — felt off.
- Closing must be obvious: ✕ in the compact header, thumbnail tap, "Vis mindre" and the back
  gesture all close it.
- Switching uses a short crossfade, not separate grow/shrink animations, which felt
  disjointed.

## A downloaded episode is marked with a check on a line
The same icon in the episode list and the download center, not the ringed check of the prototype.
- **Why:** the ringed icon looked like a button, and a bare check reads as "heard".
- **Rejected:** a download arrow — looks like "tap to download".

## The lane control shows a label only for the active lane
Other lanes are icon-only, except Uhørt, which keeps its count.
- **Why:** the active lane is shown most of the time; a loud active state was tiring.
  A badge on Uhørt read as a chore.

## Listening history is plain text
- **Why:** as a pill it looked like a button.

## Status hints
Nothing in the header in the normal state. Download problems: amber icon with a warning
badge when few are left; red with "!" only for real failures. Backup problems: an amber pill
with the number of days, because it's rarer and needs to be noticed.

## Backing up now is a cloud icon in the episode list
Beside the download icon, not in the prototype. It opens the same sheet as the overdue pill.
- **Why:** it is asked for rarely, for example before switching phones, so it is kept off the main
  screen.

## Artwork has no overlays
Tapping it cycles through the photo catalog; no dots or indicators.

## Jumping to the marker in the list
Near: smooth scroll. Far: quick fade, jump close, glide the last part.
- **Why:** a full scroll through years of episodes felt intense.

## The custom sleep time is a wheel with free momentum
Snaps to whole minutes only after it stops.
- **Why:** snapping during the flick killed its speed.
