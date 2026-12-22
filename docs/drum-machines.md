# Drum machines

The playable Drum grid combines up to eight Drum Machines on the pads track. A note is
populated when any of them has devices on that pad. Overlapping notes still produce one native
NoteInput stream to the pads track; Bitwig distributes it through the track's device routing.
Pressure is likewise emitted once. Existing first-machine editing and mixer pages are not a
composite mixer.

The pads track is the selected track, or, while a group is selected, the
[child the pads are aimed at](#group-tracks).

## Which machines are read

A chain's *instrument* is its first instrument-type device; note effects before it and audio
effects after it do not matter. A track's *root* is its first device that is an instrument or an
FX Layer.

1. If the root is a layer container, an Instrument Layer or an FX Layer, the machines are the
   instruments of its first eight layers that have drum pads, in layer order.
2. If that gives none, the machine is the first Drum Machine directly in the track's chain,
   whatever stands in front of it.

A Drum Machine is a leaf. Instruments inside its pads are not machines. The topologies in use fit
this: a kit directly on the track, or several kits in the layers of one Instrument Layer or FX
Layer.

A machine outside those places is not read. Where one is most likely to be, it sets the
limited-coverage flag, and core shows its coverage notification:

| Not read | Reported |
| --- | --- |
| A ninth or later layer of the root, whether or not it holds a kit | Yes |
| A kit in the container that is a layer's instrument, one level down | Yes |
| A kit in the chain while the root's layers hold kits; the kit right behind a root that is itself a kit | Yes |
| A kit in the first eight layers of the next instrument or FX Layer behind the root | Yes |
| Anything further back in the chain or deeper, a kit behind a layer's own instrument, an FX Layer inside a layer, other effect containers, FX slots | No |

Detection only: none of those machines is controlled. None of this alters Bitwig's musical
routing, so a machine that is not read can still sound, and one that is read sounds only if
Bitwig passes it notes.

## Fixed footprint

`DrumMachines` holds nine permanent positions: the first Drum Machine in the chain and one per
layer of the root. Each is item 0 of a one-device bank filtered by a Bitwig device matcher, so
Bitwig keeps it on the device at that place. There are no cursor devices, pins, native equality
values, acquisition states or timeouts, and nothing is selected in the editor. Keep it that way:
Bitwig scans its global list of equality values every time any proxy changes target, so each one
registered here is paid for on every track selection.

| Resource per instance | Full | Presence only |
| --- | ---: | ---: |
| Root bank: the root, and the device behind it for detection | Two devices | One device |
| One-device banks: chain machine, layer instruments, detection | 1 + 8 + 72 | 1 + 8 |
| Eight-layer banks: root container, detection | 1 + 9 | 1 |

A position is an address, not a device identity. The chain machine is `<track UUID>/drum`; a layer
machine is `<track UUID>/drum/<layer channel UUID>`, so removing or reordering other layers keeps
its address while its bank position moves. Replacing the device at a position keeps the address:
pad effects are fenced by the pad channel UUID and the window base note, which do change.

The class takes any `Track` proxy and needs no selection. Ten instances are installed:

| Instance | Track proxy | Kind | Pad windows per position |
| --- | --- | --- | --- |
| Selected track | `HostImpl.selectionTargetTrack()` | Full | Sixteen pads, plus the legacy 64-pad window |
| Group child | `GroupChildTarget.target()` | Full | Sixteen pads |
| Group child rows, eight | Items of the selected track's child bank | Presence only | None |

## Selected track and the pinnable cursor

The selected-track instance reads the private selection-following track, the same proxy the Push
note route attaches to. Pads therefore cannot show one track's kit while notes go to another.

The model publishes the pads track's positions as its drum devices only while its pinnable cursor
track is the selected track (`ModelImpl.drumMachinesFollowCursor`). Pinned elsewhere, the model
has no drum device: the Drum snapshot is unavailable, the Drum layout does not engage, and
prepared pad or window effects fail their device-address fence. This is the only place that rule
is decided.

## Group tracks

While a group is selected, core may aim the pads at one of its children. Selection stays on the
group: mixer, Session, transport and track controls keep addressing it.

The shell supplies the mechanism and no choice:

- `GroupChildTarget` reads the selected track's first eight direct children: channel UUID,
  whether the child takes notes and is not itself a group, and whether a Drum Machine sits at
  its positions. Bitwig ends a group's rows with the group's own master under the group's UUID;
  that row is never a child. A track row whose parent is not the current selection withholds
  the whole list, so a child list is never an earlier group's. A nested group cannot vouch for
  the rows, because its parent proxy reports the nested group itself.
- One private track proxy is moved onto the requested child. It is kept pinned: a cursor that
  has been unpinned is the editor's selection, so unpinning one puts it on the selected track
  and moving it then selects the track it is moved to. The proxy is never unpinned, and one
  the host shows unpinned on a track is pinned before it is moved. Only a proxy on no track,
  as Bitwig creates it, is moved unpinned, because a pin does not take there. It counts as
  engaged only when the host shows it pinned on that child, the child's parent is the group,
  and the group is still the selection. A submitted move is not an engagement.
- `PadsTarget` is the note target the Drum paths use: the engaged child, otherwise the selected
  track. It is an `IPadsNoteTarget`, which has identity, playing notes and the note route but no
  track controls, so nothing can mute, arm or stop a child through it. On the selected track its
  generation is the selection's. Each engagement of a child,
  and each change of the track under the proxy, takes a new generation from a range no selection
  generation reaches. Attaching the note input to one side always detaches the other.

Core chooses. `GroupPadsTargetView` requests the first child that takes notes and has a Drum
Machine, from children fenced to the current selection; it requests nothing for an ordinary
track. `PadsTrack` gives every Drum view the published pads track, and the selected track until
the shell reports the child engaged. Bitwig reports that a group takes notes, so while a
requested child is not yet engaged the pads get no layout and no note route; a group with no
such child is played like any selected track. On a child the layout is the Drum layout or none:
the stored melodic layout and the Layout button's preference belong to tracks selected directly.

What follows the child: drum state and pad lights, the note route, pressure, octave windows,
pad and window effects, learned drum controls, roll, playing-velocity read-back and fill
scanning. What does not: track selection, and anything a child beyond the eighth, a child inside
a nested group, or a child without a Drum Machine would need.

## Host state and actions

Each machine publishes its own pad window and address. Core chooses the combined population and
requests matching octave windows. The native note map stays silent until every observed window
matches the requested base. Held playable pads defer window changes. Each window effect rechecks
pads-track identity, device address and old window position at application; a submitted
scroll is not read-back.

All values are ordinary subscribed bank read-back. A structural edit reaches the positions when
Bitwig publishes it; the controller adds no acknowledgement of its own.

## Capability audit

This is a bounded capability replacement, Core API 66 / Bitwig API 25. It removes
`DrumContextSnapshot.modelAligned` and the per-tree retained cursors, and installs the banks
above, the child bank and the group-child proxy. `NoteViewSnapshot` gains the pads track and the
selected group's children; `DesiredBridgeSubscriptions` gains the requested pads target.
Playable-pad and octave routes, modifiers, pressure, lights and the native-note lifecycle remain
core policy; core's Drum views share one target test, `DrumTarget`, over `PadsTrack`. The
parent-loaded record changes and the new native banks need one matched shell install and restart.
[TESTING](../TESTING.md#drum-machines) has the strict fakes and the live smoke procedure.
