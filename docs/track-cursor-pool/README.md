# Retained track cursor pool

The pool is integrated with named selected-track and visible-bank Volume/Pan
parameters/sends/Crossfade, the Drum fill scanner and launch actuators, Device/Chains remotes,
layer/drum-pad mix and exact note parameters. [ARCH](../../ARCH.md) records current API versions
and ownership. Changing a resource below needs a matched shell installation and Bitwig restart.

## Resources and ownership

| Resource | Bound and scope |
| --- | --- |
| Discovery bank | 64 flat project tracks at offset zero, independent of UI selection and Session paging. Effect/master discovery was observed live; nested/collapsed groups and overflow still require live characterization. |
| Track cursors | 64 initialization-owned, individually named cursors; 52 mix resources, two device/page resources, one note editor, one eight-scene scanner, eight single-scene launch resources. |
| Mix profile | Retained volume, pan, crossfade assignment and eight sends. Selected and visible aliases for a track share its UUID assignment. Discovery parameters independently confirm acquisition values. |
| Clip profiles | Separate scanner and launcher slot windows. The launch resource is retained until the existing playback read-back barrier permits retirement. |
| Device/page profile | Two pinned child devices with separate named eight-remote pages: one current page and bounded outgoing cleanup. Device equality and opaque generations provide child authority. |
| Layer/pad children | Each retained Device has eight layers and sixteen drum pads with volume/pan/eight-send windows. Source bank/send offsets and child identities gate acquisition; any observed topology change retires the generation. |
| Note editor | One retained 128-step × 128-key clip, at most 128 selected cells and 17 attributes per cell. Clip equality, project/track/scene/grid/selection revisions and independent note readback gate acquisition. |

`RetainedCursorPool` is a host-independent state machine; `RetainedCursorHost` provisions Bitwig
resources and executes assignments. Existing complete core bank/scan/binding requests drive each
consumer namespace. Shell allocation is mechanical first-free selection within a declared profile;
it does not choose tracks, fill names, controls, views or navigation policy. No Bitwig object crosses
into core.

The lookup key is the observed project generation and track UUID. Handles also include cursor slot
and monotonically increasing assignment generation. Names and positions are never target keys.
There is no arbitrary-UUID Bitwig fetch: a first acquisition needs a discovered target. Existing
retained targets remain available outside the discovery window while their exact cursor is valid.
The catalog reports total count and FULL/PARTIAL/PENDING coverage. In projects above 64 targets,
undiscovered UUIDs are unavailable, not deleted. Active/retiring cursors are never evicted to satisfy
new requests; profile exhaustion returns unavailable.

Each controller tick advances host observation time once. Getters, input handling, effect preparation
and command submission cannot acknowledge an acquisition. The initial catalog is sampled once;
after that, an unused pool stops high-rate discovery sampling. Occupied resources and pending demand
keep their required observations active. No complete selected-track model is duplicated per cursor.

## Acquisition, effects and cleanup

1. Reconcile complete per-consumer requests. Replaying an unchanged request never unpins or reselects
   its target.
2. At assignment, recheck the discovery proxy's UUID and project before submitting selection/pinning.
   A rebinding discovery proxy rejects acquisition without faulting core or consuming a slot.
   A cursor is never unpinned: one that has been unpinned is the editor's selection, so moving it
   would select its target in Bitwig. A pinned cursor is moved as it is. One still on no track, as
   Bitwig creates it, is pinned with its move. One the host shows unpinned on a track is pinned
   first and moved after that read-back. An unanswered step is submitted again after 64 samples.
3. Wait for later host observations of existence, pinning and UUID. Mix readiness additionally compares
   the complete parameter values with an independently observed, UUID-checked discovery target over
   two later controller samples. A UUID update alone cannot publish the previous track's values.
4. Every prepared operation rechecks the live handle at application. Observed loss, unexpected retarget,
   project change and resource reuse permanently invalidate old handles. Undo needs fresh acquisition.
5. Exact holds outlive removed desired assignments. Release submits a host command; it does not unlock
   an actuator. Retirement follows later authoritative playback read-back. Lost exact targets retire
   with a diagnostic rather than attempting cleanup on a replacement.

Project ownership uses the existing subscribed project identity. This pool does not establish a
stronger identity contract for indistinguishable copied/open projects. Core replacement replays
normal desired state after existing parent cleanup; it never adopts an old gesture. Exit remains
best-effort with no assumed post-exit callback window.

## Consumer cutover

The mix and Device parameter guarantees below cover ordinary native roles without persistent
controller manual overrides. These overrides are distinct from remote-page editing reported by
`RemoteControl.isBeingMapped()` and can apply without a native hardware binding. They can change a
proxy's effective actuator without changing its native track or Device/page/slot address. API 25
exposes no public override-identity check; matching names and values do not exclude an override.
Private retained proxies therefore do not provide universal parameter identity or cleanup guarantees.

Selected Volume/Pan now address the private selected UUID after Session paging moves that track off
screen. New editing still requires the same authoritative selected target/generation. Visible-bank
Volume/Pan cancel ordinary editing when their visible binding changes, while an outgoing touch or
indication can still be released through the exact retained track. Control Return's existing
selection cancellation and restoration precision remain unchanged.

The fill host no longer constructs, selects, unpins or repins its own track cursors. Its adapter only
reads/operates the shared provisioned clip slots. Pool readiness replaces duplicated track acquisition;
clip scene/content coherence, catalog generations, one active fill, replacement sequencing and exact
release leases remain feature-specific contracts. Session structural-mutation guards remain in place.
A retained track does not make a numbered launcher slot an immutable clip identity.

The Device page’s eight encoder turns and touches now use named retained remotes, with Shift,
Delete/reset, touch cancellation and automation cleanup handled by the shared core lifecycle. Its
parameter values and touch display use those same observed targets. The old Device provider, direct
touch/reset body and duplicate raw parameter sampling are removed. Distinct Device menu rows,
hierarchy navigation and lights remain frozen. Chains uses the same retained remotes; its previously
inert touch/reset behavior stays inert.

Bitwig allows one main remote page following Device selection. The pool observes the existing
framework page; each retained child creates its own named independent page. A child first selects
the exact source Device, waits for observed equality, then selects its independent
remote page and waits for coherent slots. The ordinary unoverridden semantic address is the retained Device,
unfiltered page index and slot. Remote-control equality is not usable for this check: the tested
Bitwig runtime compares separately allocated parameter-target wrappers and reports unequal even
for matching mapped controls. Slot names and values confirm observation delivery; they are not IDs.
Source device/page navigation cancels new editing while outgoing cleanup retains its own pinned
child and page. Observed disappearance, unpinning, page
changes and mapping invalidations revoke the old generation permanently. A same-named remap with
no observable invalidation is not an established exact-cleanup guarantee. The creation-channel UUID
is acquisition context, not an inferred owning-track identity for a user-pinned Device. Ordinary
nested acquisition passed live testing; preserved cross-track and nested pins remain unproved.

Track sends have a fixed eight-slot window: a ninth send is outside the installed canopy. Adding a
ninth requires changing the capacity and restarting; project send-count changes within eight do not
rebuild the pool. Observed count/offset/existence/name changes revoke send generations and wait for
independent readback. A same-name, otherwise unobservable destination substitution remains an API
identity limit.

Layers use their exact retained Device and named channel roles. Notes use their exact retained clip
and selected cells. The old Push layer providers, NoteParameter, held-note timer, ACTIVE bank and
wrapper-search resolver are deleted. The core shares gesture cancellation and Snapback, capturing
each note's own baseline. Groove uses the same lifecycle with five project-scoped roles. Distinct
row/menu operations stay frozen until their own complete semantic slice migrates.

API 25 exposes no stable note ID or grid-geometry acknowledgement. Grid commands precede acquisition;
two later independent source/retained note samples must agree. Observed deletion, even followed by
Undo, retires the old note generation. Unobserved delete/recreate at the same cell is outside that
guarantee. Native gain readback uses twice the setter scale. No working edit cache is rendered
as host state.

## Verification and next acceptance

The pool was tested independently before consumer integration. Deterministic tests advance cursor
assignment, profile-property delivery, parameter writes, scene scrolling and playback separately.
They cover stale acquisition values, no-churn replay, two independent holds, pending/retiring capacity,
64/65 coverage, deletion/undo, same-UUID project changes, prepare/apply races, exact outgoing cleanup,
fill release acknowledgement, and idle sampling. Existing routed core and bridge tests verify
parameter feedback still follows later host state.

Remaining live characterization includes preserved cross-track pins, arbitrary nested topology,
duplicate/replaced devices and remote remapping; broader pool cases include collapsed groups,
64/65 targets, track rename/reorder/delete/undo, pending project/core replacement, and initialization
and subscribed sampling costs. Deterministic tests cover the bounded lifecycle cases, but do not
prove those runtime proxy contracts. Follow [TESTING](../../TESTING.md), checkpoint before restart
and hold the live lease throughout each exact-build smoke.

## API reference and future child retention

Methods were checked against the local `extension-api-25-sources.jar`: flat
`ControllerHost.createTrackBank(int,int,int,boolean)`, named
`createCursorTrack(String,String,int,int,boolean)`, `CursorChannel.selectChannel(Channel)`,
`channelId()`, `exists()`, `isPinned()`, current parameter values, and launcher slot APIs. No deprecated
method is introduced.

The earlier design's device/clip direction remains valid: `PinnableCursorDevice`,
`PinnableCursorClip`, and the named three-argument `createCursorRemoteControlsPage` support retained
children and UI-independent remote pages. [TDBitwig's cursor documentation](https://derivative.ca/UserGuide/TDBitwig_User_Guide#Cursors)
provides prior art; it does not prove Pull's exact cleanup guarantees after deletion/replacement or
remapping. Provision each next child profile only with its complete tested consumer and explicit bounds.
