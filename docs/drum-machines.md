# Drum machines

The playable Drum grid combines up to eight Drum Machines on the selected track. A note is
populated when any of them has devices on that pad. Overlapping notes still produce one native
NoteInput stream to the selected track; Bitwig distributes it through the track's device routing.
Pressure is likewise emitted once. Existing first-machine editing and mixer pages are not a
composite mixer.

## Which machines are read

A chain's *instrument* is its first instrument-type device; note effects before it and audio
effects after it do not matter.

- If the track's instrument has drum pads, it is the track's one machine.
- If it is a layer container instead, such as an Instrument Layer, the machines are the
  instruments of its first eight layers that have drum pads, in layer order.
- A Drum Machine is a leaf. Instruments inside its pads are not machines.

Nothing else is read: no effect containers, no FX slots, no second instrument in a chain, and no
container inside a layer. The topologies in use fit this: a kit directly on the track, or several
kits in the layers of one Instrument Layer.

## Fixed footprint

`DrumMachines` holds nine permanent positions: the track's instrument and one per layer. Each is
item 0 of a one-device bank filtered by Bitwig's instrument matcher, so Bitwig keeps it on the
device at that place. There are no cursor devices, pins, native equality values, acquisition
states or timeouts, and nothing is selected in the editor. Keep it that way: Bitwig scans its
global list of equality values every time any proxy changes target, so each one registered here
is paid for on every track selection.

| Resource | Count |
| --- | ---: |
| One-device banks: track instrument, layer instruments, deeper-kit detection | 1 + 8 + 64 |
| Eight-layer banks: root container, one per layer for detection | 1 + 8 |
| Pad windows per position: sixteen pads, plus the legacy 64-pad window | 2 |

A position is an address, not a device identity. The root machine is `<track UUID>/drum`; a layer
machine is `<track UUID>/drum/<layer channel UUID>`, so removing or reordering other layers keeps
its address while its bank position moves. Replacing the device at a position keeps the address:
pad effects are fenced by the pad channel UUID and the window base note, which do change.

The limited-coverage flag is set in exactly two cases, and core shows its coverage notification:
the root container has more than eight layers, or a layer's instrument is itself a container
holding a Drum Machine one level down. The second case is detection only; that machine is never
controlled. Machines elsewhere outside the positions are simply not read. None of this alters
Bitwig's musical routing, so a machine that is not read can still sound.

The class takes any `Track` proxy and needs no selection, so the same lookup can run on a bank
item. Only the selected track's instance is installed.

## Selected track and the pinnable cursor

The one installed instance reads the private selection-following track from
`HostImpl.selectionTargetTrack()`, the same proxy the Push note route attaches to. Pads therefore
cannot show one track's kit while notes go to another.

The model publishes these positions as its drum devices only while its pinnable cursor track is
that same track (`ModelImpl.drumMachinesFollowCursor`). Pinned elsewhere, the model has no drum
device: the Drum snapshot is unavailable, the Drum layout does not engage, and prepared pad or
window effects fail their device-address fence. This is the only place that rule is decided.

## Host state and actions

Each machine publishes its own pad window and address. Core chooses the combined population and
requests matching octave windows. The native note map stays silent until every observed window
matches the requested base. Held playable pads defer window changes. Each window effect rechecks
selected-track identity, device address and old window position at application; a submitted
scroll is not read-back.

All values are ordinary subscribed bank read-back. A structural edit reaches the positions when
Bitwig publishes it; the controller adds no acknowledgement of its own.

## Capability audit

This is a bounded capability replacement, Core API 62 / Bitwig API 25. It removes
`DrumContextSnapshot.modelAligned` and the per-tree retained cursors, and installs the banks
above. Playable-pad and octave routes, modifiers, pressure, lights and the native-note lifecycle
remain core policy and are unchanged; core's Drum views now share one target test, `DrumTarget`.
The parent-loaded record change and the new native banks need one matched shell install and
restart. [TESTING](../TESTING.md#drum-machines) has the strict fake and the live smoke procedure.
