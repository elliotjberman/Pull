# Pull architecture

Working source: Core API 78, checkpoint schema 6, Bitwig API 26. Migration is incomplete:
core owns ordinary Push display pages and migrated controls; the inventory below names the
remaining shell handlers. The optional Clip piano roll is deferred unchanged.

API 71 publishes whether each parameter has automation data and whether anything in the project
overrides its automation. Bitwig does not say which parameter is overridden, so a parameter counts as
overridden only after the Push changed it during playback and a later snapshot reports an override.
Overrides made elsewhere, and restoring a single parameter while others stay overridden, are not visible.
Devices have no lasting identity, so a device remote is recognised by its track and the devices beside it:
changing that chain forgets its override, and equally named chains on one track share theirs.

Bitwig reports only the level of the moment: `MeterPeaks` holds each recent peak for a second and
remembers clipping (0 dB and above) until playback starts again. It hears Master and the shown track bank on
every page, layers only on their own pages.

Drum Machines are read from fixed bank positions on the pads track: the instruments of the first
eight layers of its Instrument Layer or FX Layer, or else the first Drum Machine in its chain.
The pads track is the private selection-following track, or, while a group is selected, the child
core aims the pads at: its first child with a Drum Machine. Core combines populated notes across up
to eight machines and aligns their windows before enabling the native note map. The model withholds
drum devices while its pinnable cursor is not on the selected track. See the
[contract](docs/drum-machines.md) for bounds and coverage limits.

The shared [retained cursor pool](docs/track-cursor-pool/README.md) supplies named track mix/sends,
Crossfade, fill scanner/actuators, Device/Chains remotes, layer/drum-pad mix and exact note attributes.
Groove uses named project parameters. All these encoder actions, resets, gestures and parameter
feedback belong to core.

Selected-track clip scanning is an explicit core subscription. The active Drum fill view chooses
the aligned selected target and cycles its scene pages; other views request no scan. The shell
observes the requested eight-slot window and keeps the cursor pinned without reselecting an
already aligned track.

User selects the same Project Macros view as Shift+Session while retaining the current grid;
Shift+User is inert. Host acknowledgements, retained note-copy targets and held-edit cancellation
sit beneath unchanged legacy gestures: legacy navigation and note-editing policy still require
migration into core. [TESTING](TESTING.md#host-operation-acknowledgements) lists their completion
boundaries and the waits that were kept on purpose.

## Assembly

Debug transports are owned by one optional shell session. Native Diagnostics signals attach or
detach its hooks; the disabled session has no workers, recurring lifecycle callbacks or added
controller-tick gate. Disable acknowledges completion only after worker termination and later
router retirement of released synthetic input. The existing debug-null checks remain. Installing
this lifecycle capability requires one shell restart; toggles thereafter do not. See
[TESTING](TESTING.md) for commands, bounded shutdown and live-verification limits.

```text
Push / Bitwig -> shell callbacks and observed snapshots -> core behavior
                       ^                                      |
                       |       complete desired state         |
                       +------- and ordered effects <---------+
                       |
                       +-> validate targets, execute, transmit -> later read-back
```

| Module | Responsibility |
| --- | --- |
| `pull-core-api` | Parent-loaded immutable events, snapshots, desired state and effects. No Bitwig/framework objects. |
| `pull-core` | Child-loaded controller policy, UI and configuration; bounded controller callbacks. |
| `pull-shell` | Initialization-owned proxies, observers, hardware bindings, resources, validation and output transport; also the unmigrated handlers below. |
| `pull-core-bundle` | Embeds the core JAR as a resource without exposing its classes to shell. |
| `pull-core-publisher` | Publishes candidates and waits for exact activation through `tools/reload-core`. |

The shell creates finite proxy topology at startup. Core's complete subscriptions and named-bank
selection gate sampling; unsubscribed domains publish typed empty values. Each `CoreResult`
replaces desired routes, resources and output. Effects request changes; feedback and dependent
operations use later read-back. Mutable targets are checked at preparation and application. A shared host guard releases Session
holds and revokes captured locations at actual track/scene/window mutation methods, covering core and frozen callers alike.

The shell graphics layer retains the core scene interpreter, frame/overlay transport, the frozen
startup message and optional Clip piano roll. Unused parameter, mixer, list, graph and menu
renderers and their factories are removed; their active replacements live in `core.ui`.

Core may parse configuration, including YAML, and read bundled or external data. Keep potentially
blocking external I/O off the controller callback path. Streams, watchers and background tasks need
explicit ownership and cleanup; results from a retired core generation must not alter controller
state. Adding background work includes implementing its reload and failure lifecycle.

## Pages and input

| Owner | Responsibility |
| --- | --- |
| `PageId` / `Page` | Immutable page identity, fixed views, optional navigation and parameter indications. |
| `PageNavigation` | Current/previous page and one replaceable temporary owner with an exact return token. |
| `ControllerPages` / `ControllerPageCompositions` | Validated page declarations composed over actual Session/Drum/Note/VS view instances. |
| `ControllerView` / `CompiledWorkspace` | Fixed `SurfaceArea` claims, subscriptions, targets, effects and output; reject ownership conflicts. |
| `InputGestureRouter` | Capture migrated interactions, cancel changed bindings and suppress physical tails until a fresh gesture. |
| `core.ui` | Shared components/styles and pure page renderers over immutable presentations; no navigation, target lookup or host effects. |

Master replaces the parameter page while retaining its active grid and musical views. New core
pages project through one inert `CorePageMode`; they need no shell enum. Remaining legacy bodies
request navigation through a bounded 64-entry inbox. Its aliases and `STABLE_ADAPTER_*` facets
are migration debt, not extension points.

The [UI component library](docs/ui-component-library.md) supplies shared choices, lists, toggles,
meters, sliders, parameter values and pure page renderers with one offline component/view catalog.
Core owns Info, Setup, Ribbon and Scales settings-page interactions and feedback; held Shift on Scales
shows the pad layouts. Settings writes wait for read-back; page departure retires unsent intent. Physical
Ribbon behavior and Shift-strip entry remain partly in frozen handlers.

`CONTROLLER_PAGE_DISPLAY` samples only the active page's bounded raw Details, Crossfade, Option or
Editing state. `ControllerPageDisplaySnapshot` fences that state by observed mode; core owns formatting
and full-page assembly. Missing or mismatched observations clear the owned display. Browser
selection and note values come from host read-back; note observation is separate from the legacy
editor's optimistic working copy.

Track Details renders and controls the private selected track. Unavailable selection clears track
action lights and disarms track edits. The track Color picker owns the full grid, waits for native
note silence to be observed, preserves the active Session bank, and cancels when the selected track
changes. Its bounded palette uses the existing Bitwig colors. MIDI Edit Channel and the separate
cursor-pin control remain frozen.

See [views](docs/views-api-design.md) for authoring and [interaction lifecycle](docs/interaction-lifecycle.md)
for target/cleanup contracts. Native `NoteInput`, command arbitration and learned hardware actions
are separate paths. The shared lifecycle does not make unmigrated shell handlers core-owned.

## Current ownership

| Surface | Implementation |
| --- | --- |
| Project Macros (User), Track, Volume/Pan, eight Sends, Master/Cue | Core page controls, touches/reset, menus, display and lights. The physical Master encoder is separately listed below. |
| Transport/global pages | Core Play/Record, Mute/Solo, Tap, Undo/Redo, Track/Mix, Master/Frame, Accent/Info/Setup, Ribbon settings, Scales, Metronome/Automation and migrated arrows, including feedback. |
| Drum / selected Note | Core applicability, Note/Layout, playable-pad pressure/lights, rates/roll, fills, octave/native maps and raw strip policy within installed geometry. |
| Session | Core grid, scene keys, bank/page/octave navigation, Stop chords, modifiers, create/record/copy/browse and observed blinking lights. Within the Session navigation slice, legacy parameter pages retain horizontal parameter navigation. |
| Device list, parameter pages, Chains and the layer and drum-pad pages | Core page controls, touches/reset, menus, arrows, Device button, display and lights. |
| Crossfade, Note and Groove parameters | Core owns encoder actions, modifiers, reset and parameter feedback through named targets and the shared gesture/Snapback lifecycle. Distinct menu rows, navigation, feature toggles and their lights remain frozen. |
| Browser, Repeat, Fixed Length, Add Track, Layer Details, Clip/Quantize | Core components render ordinary displays from raw observations; remaining actions and hardware lights are frozen stable behavior. |
| Track Details | Core selected-track switches, lights, display and track Color. Cursor pin and MIDI Edit Channel retain their existing controller-setting bindings. |
| Clip Length | Core grid and scene keys: the loop range of the selected track's launcher clip, the range gesture, bar/beat/sixteenth pads and the pad now playing. Shift + pad loops that pad's part of a playing, looping clip until it is released. The shell view is inert. |
| Layer and Clip Color | Physical pad drawing, target selection and click/return remain frozen. |
| Optional Clip piano roll | Specialized rendering is deferred unchanged. |
| Clip/note editing gestures, Chords/Piano/Program Change, sequencers, Raindrops and alternate drum layouts | Remaining stable musical/editing controls and non-page feedback; core Note/Layout selection does not migrate the selected implementation. |
| Global knobs and standalone commands | Stable Tempo/Master/play-position variants and touch notifications; New, Duplicate, Delete, Double, Quantize, Convert and footswitch commands. Core handling of a modifier chord does not migrate its standalone command. |

Plain Session uses an 8×8 grid; VS composes upper Session with Project Macros, a track footer
and lower Drum controls. Views declare their fixed footprints and musical/output ownership.
Global Tempo/Master `DIRECT_INPUT` parameter bindings support parameter interaction; they do not
establish exclusive ownership of the complete knob gesture. Trace permanent commands and feedback
as well as core claims when auditing a migration.

Every track, wherever it was observed, is described by one `TrackSnapshot`, and every change to a
track is one `TrackEffect`: a permanent channel ID plus a switch, a color or an action. Any change
works on any track. The shell looks the track up when it applies the change, in the installed bank
windows, then at the track cursor, then in the private selected track, and does nothing when none
shows it. A new combination of button, change and track therefore needs only core code.
Core views flip switches through the shared `Toggles`. `DeviceEffect` works the same way for devices.

Every Session, VS, Drum and Note page that shows the track footer uses the same
`CurrentTrackFooterView`. Record + track toggles that track's arm and Shift + track toggles its
monitoring, both without selecting it; held Shift lights observed monitoring in green. Groups,
returns and Master have no monitor chord and keep their existing Shift behavior.

Button combinations work like hotkeys. A view lists each one in `shortcuts ()`: the held buttons, the
control that completes it and an action. `InputGestureRouter` checks the list in one place on every
press. On a match the action runs instead of the ordinary press, and no button involved also does its
own thing on release, whichever is released first. A new combination is one list entry; views never
mark buttons as used and need no claim for the held ones. Any button except a pad can be held.

- Select, Delete, Duplicate and Stop drop their own action as soon as any other button is pressed,
  listed or not. Every other button keeps its action unless a listed combination uses it.
- With several matches the button pressed last decides, then the larger combination.
- Shift only changes meanings, so pressing it cancels nothing and nothing cancels it.
- Frozen shell pages keep handling their own combinations until they migrate.

Selected-track Mute/Solo is page-independent. Stop normally targets the private selected track;
its supported chords target the exact Session bank/track and consume the plain release action.
Toggle lanes serialize dependent writes across host read-back. Migrated track-navigation arrows step one track;
Shift pages eight. Light refresh is a single end-of-flush pass, so observer bursts cannot multiply it.

## Stable capability bounds

| Capability | Capacity / identity |
| --- | --- |
| Session | 8×8 and 8×4. `ClipEffect` and `SceneEffect` are looked up when applied, by track ID, scene position and scene count. At most 72 acquired launch presses; cleanup precedes controller bank rebind and external loss fails closed. |
| Current-track banks | Two main windows and one effect bank, eight tracks each; one is published with its meters. Navigation compares bank and track identity; track changes need only the channel ID. |
| Named parameters | Named project/device remotes, selected/visible channel roles, layer/pad roles, Groove, Master/Cue and globals. Note exposes 17 attributes for at most 128 selected cells; only requested banks are sampled. |
| Selected device | The device the controller follows and the first 64 devices of its chain. Bitwig has no device IDs, so a `DeviceEffect` names the track, all device names in the chain and a place in it, and does nothing once any of them differs. Two chains with the same names on one track cannot be told apart. |
| Its layers or drum pads | One window of eight layers and one of sixteen pads, each with a channel ID, up to eight sends and a level, sampled only while a layer page is open. A `DeviceEffect` names a layer by its ID and does nothing once the window no longer shows it. |
| Retained track cursors | 64 slots: 52 mix, two device/page, one note editor, one eight-slot clip scanner, eight one-slot launch actuators. Private flat 64-track discovery; explicit overflow, project/UUID/assignment fences, later host readiness, exact retirement. Unrequested pool sampling is idle after its initial catalog. |
| Retained Device pages | Two pinned child devices, each with a named independent eight-remote page. Opaque child generations, later device equality, unfiltered page/slot addresses and coherent property observations, invalidation revisions; retiring cleanup keeps its own resource. |
| Retained note editor | One pooled track with a pinned 128-step × 128-key clip window; at most 128 selected cells. Project/clip/grid/selection revisions, independent readback, per-note Snapback values. API 25 has no grid ACK or stable note ID; observed deletion permanently retires the captured generation. |
| Selected-track clips | Shared pooled scanner and launch resources. Core requests target UUID and absolute scene page; no other-track catalog. Accepted pages accumulate clips in scene order for the current target only; selection/existence and scene-count changes invalidate catalog generation/IDs. Two coherent host samples precede page readiness; held actuators retain exact cleanup independent of scanning. |
| Selected launcher clip | The one clip Bitwig shows in the launcher for the private selected track, named by channel ID and scene index, with its color, loop, play range and playing state. Its track supplies progress in steps of 1/64 of the playing region and a loop count, readable without seeing the launch. Range writes check the clip again when applied. One temporary range at a time: the target keeps the clip's own range, which comes back on release, core replacement or fault and shutdown. Bitwig returns playback to the clip's own timeline on a beat. A pinned clip cursor on a second private track cursor keeps the clip within reach while the selection moves; a temporary range waits until it is there. A crash, or a scene added or removed above the clip meanwhile, leaves the temporary range. |
| Drum | Nine fixed positions on a track: the first Drum Machine in its chain and the instruments of the first eight layers of its root instrument or FX Layer; up to eight machines, sixteen pads each. No cursor devices or equality values. Full instances on the private selection-following track and on one group-child proxy that is kept pinned; presence-only instances on the selected track's first eight children. Legacy Drum64 retains its 64-pad windows on the selected track. [Contract](docs/drum-machines.md). |
| Deferred navigation | One pending selection per sibling bank, one parent-track proxy per nonempty bank; project/parent/cursor/count and row-position fences. One group-entry owner per native cursor, one submitted selection and one latest continuation. |
| Note copying | Four private pinned track/clip windows per editor shape, at most 128 pending cells each. Frozen project/track/scene/grid targets, per-note observed completion, generation-fenced callbacks and a bounded batch deadline. |
| Native maps | Complete 128-entry key/velocity tables; enabled notes restricted to claimed physical Push pads 36–99. |
| Output | 960×160 display, claimed regions, explicit temporary overlays, button/grid lights and touch strip. |
| Page presentation | Active mode only: Crossfade/Editing windows of at most eight slots; Browser seven filters and 48 visible items. No new actuator authority. |
| Learned controls | 128 banks of four permanent semantic endpoints, allocated per document to track UUIDs. All 64 physical PAD actions remain ordinary-dispatch-only. |

For ordinary native roles without persistent controller overrides, parameter references fence
domain, owner, page and slot/role. Selected/current/rendered
owners must agree. Old cleanup addressability is separate from new-write eligibility. Named selected/visible Volume/Pan
use pooled UUID actuators; selected mix survives visible-bank paging and exact outgoing touches remain
addressable. Device remotes use opaque retained child owners joined to the same observed page for
actions and rendering; source navigation cancels editing while exact cleanup retains its page.
Sends share the track actuator. Layer/pad mix stays beneath its exact retained Device; changes to its
child window retire the generation. Note edits capture each selected cell and reject stale clip/grid
or selection revisions. There is no ACTIVE bank or generic wrapper-identity lookup. See
[target limits](docs/findings/parameter-target-proxy-coupling.md) and the
[mapping contract](pull-core-api/src/main/java/de/mossgrabers/pull/core/api/CONTROLLER_MAPPING_IDENTITY.md).

Core behavior and configuration schemas using installed capabilities can change with a core reload.
Changes to parent-loaded code/API, startup-created Bitwig preferences or proxies, proxy capacity,
permanent bindings or output transport need shell installation and restart.
[Runtime](docs/reloadable-controller-core-design.md) owns activation and host barriers;
[TESTING](TESTING.md) owns verification. Use the [migration audit](docs/reloadable-core-migration-guide.md),
[remaining checklist](docs/reloadable-core-migration-roadmap.md) and [active findings](docs/findings/README.md)
before extending a family. New product policy belongs in core; action and feedback migrate together.
