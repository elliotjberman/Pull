# Session launcher contract

Session actions and feedback live in the reloadable `SessionView`, using the shared interaction
lifecycle. Shell Session/Workspace views retain only neutral hardware and bank setup.
The installed windows are 8×8 and 8×4, with at most 64 slot and eight scene launch presses.

Core sends one `ClipEffect` per change to a slot and one `SceneEffect` per change to a scene. A
`ClipLocation` is the track's permanent channel ID, the absolute scene position and the number of
scenes at that time. Bitwig gives scenes no ID, and adding or removing one moves the scenes after it,
so a position with another scene count names nothing. Dragging a scene to another place keeps the
count and cannot be noticed. The shell looks the slot or scene up in the visible window when it
applies the change and does nothing if it is not there. Selection does not matter.

A new clip below the last scene can add scenes, so a pad waiting for its own clip compares
only track and position, then launches with the current count. Core forgets a copied clip when it
leaves the window, when the scene count changes and when the project changes.

Core owns modifiers, select-on-launch, armed-empty-pad preferences, copy-source lifetime, create/record
sequencing, birds-eye/page navigation, Stop chords, scene variants and colors/blink rates. Only an
actual launch acquires a release; the shell remembers whether it was the main or the alternative one. Modifier-only actions
have no orphan release. A normal quick tap retains create/record intent until later host read-back;
then it submits launch and matching release in order. Pending continuations fence core replacement;
view or target loss cancels them. Paging selects only after the requested window is observed aligned. A workspace change that alters
native note translation waits for physical pads to become idle before admitting its bank/layout.

The shell exposes primitive slot/scene operations and absolute bank positions. One shared host
wrapper installs the bounded press ledger's structural-mutation guard. Actual track, scene and
bank proxy methods enter it before Bitwig submission, so core and frozen callers inherit the same
cleanup. Opaque application edits, history and project navigation conservatively end outstanding
holds before submission, even when the eventual edit affects something else. Ordinary selection,
arming and parameter writes preserve holds. Handlers do not call Session cleanup. The ledger also
releases on core replacement, fault or exit. A scene added or removed in Bitwig
leaves a held launch without a release: it is given up with a diagnostic and never sent to another clip.

API 25 `launchRelease()` / `launchReleaseAlt()` are void submissions. Configured release can leave
playback unchanged. This contract preserves correctly targeted release submission; it does not
promise completion, arbitrary offscreen retention or guaranteed restoration after external edits.
Timers and `flush()` do not provide that stronger acknowledgement.

Offline routed behavior and host-boundary tests cover both shapes, modifier variants, delayed host
read-back, target changes, cleanup ordering and blinking output.
