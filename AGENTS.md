# Repository Agent Instructions

## Singleton live Bitwig/Push environment

- Offline builds, tests, edits, rebases, and reviews may run concurrently in separate worktrees.
- Before replacing `Pull.bwextension`, publishing or reloading a core, quitting/launching/restarting
  Bitwig or Ableton Live, or driving state-changing Push debugger input, enter
  `tools/with-pull-live --owner LABEL`. Keep that shell open through exact-build activation and the
  complete live smoke test; `exit` releases the lease. Do not acquire and release it around only the
  install/reload step.
- If the live environment is owned, or Elliot is in the studio, continue useful offline work.
  Do not bypass the lease with raw copy, publication, process-lifecycle, or debug commands.
- `tools/studio` shows whether Elliot is in, who has the lease and who is waiting. When a change needs
  live verification, get in line with `studio use --push` instead of stopping with it pending, and run
  `studio done` when finished. Run `studio in` or `studio out` only when Elliot says so, and pass
  `--elliot-asked` only when Elliot told you, in this session, to use Bitwig now.
- Read-only log and status inspection may proceed without the lease, but do not treat observations
  made during another owner's test as evidence for a different build.

## Closed-loop testing

- Read `TESTING.md` before validating controller behavior or changing debug ingress.
- Retain tests for observable controller behavior and real host/hardware/reload contracts. Do not
  keep implementation-mirroring or migration-only scaffolding when a behavior test covers the
  same outcome.
- Put the evidence that a change was tested in its pull request description, not in the
  repository. Build and core identities, hashes, dates, test counts, observed-result tables and
  timing runs describe one build and are stale at the next. Until the pull request exists, keep
  them with the raw captures under the untracked `target/`.
- `TESTING.md` and `docs/` hold only what stays true across builds: contracts, limits, harness
  how-tos and reusable smoke procedures. Do not add per-change evidence sections, smoke records,
  handoff notes or version-by-version history. When a change makes existing text untrue, correct
  or delete that text in the same pull request. Git history is the archive.
- A build or submitted command is not proof that a feature worked. Drive the real routed path and
  verify later authoritative host state and controller output. If the harness cannot drive or
  observe the feature, add the smallest reusable, bounded, opt-in debug capability needed to close
  the loop as part of the feature work.

## Zero-new-stable-policy boundary

- Do not add or change Pull product behavior in `pull-shell`. Mappings, modifier meanings, gesture
  policy, navigation recipes, view/workspace selection, color meaning, light behavior, display
  layout, animation, and other controller semantics belong in the reloadable core.
- This rule is not conditional on the installed canopy already being sufficient. If a requested
  behavior needs missing input, authoritative state, effects, or output ownership, treat it as one
  bounded canopy expansion: add the smallest reusable parent-loaded mechanism, then implement the
  complete semantic behavior in `pull-core`. If that expansion is too broad for the task, stop and
  report the feature as not ready; do not implement a temporary stable version.
- Stable adapters are frozen migration debt. They may preserve existing legacy behavior unchanged
  while adjacent capability work lands, but they may not acquire a new semantic branch or satisfy a
  new feature request. A stable change must be resource creation, state observation, validation,
  effect execution, hardware translation/transmission, lifecycle safety, or deletion of legacy
  policy.
- Input and output transports are mechanically independent, but a controller surface's action and
  feedback are one semantic slice. When migrating or changing a control that has feedback, migrate
  its action and feedback together. Do not leave its light/display supplier stable and knowingly
  create another restart for the next iteration.

## View architecture

- Read `ARCH.md` before changing Push views, modes, workspaces, input routing, display ownership, or
  Session bank topology. `docs/views-api-design.md` is the detailed design contract.
- Treat `ControllerViewFacet` and the stable `WorkspaceView`/`WorkspaceMode` adapters as frozen
  migration scaffolding, not the final view API. Every selected adapter must belong to a
  fixed-footprint core `ControllerView` profile with explicit `STABLE_ADAPTER_*` claims. Preserve
  existing adapter behavior only until it migrates; never add new behavior to an adapter.
- A workspace selects declared views and facets; it must never remap arbitrary callbacks onto raw
  hardware controls.

## Stable-to-core migration

- Read `docs/reloadable-core-migration-guide.md` before moving controller behavior across the
  stable-shell/core boundary. Use `docs/reloadable-core-migration-roadmap.md` to choose reusable
  canopy work and avoid feature-shaped bridge additions.
- Use the guide's capability audit before every Push mapping, mode, view, rendering, or navigation
  change, even when the request is described as a small bug fix rather than a migration.
- Complete the guide's capability audit before requesting `EXCLUSIVE` input ownership. Preserve
  every semantic variant or defer the entire migration and leave the existing control unchanged;
  never extend the stable implementation or retain it as fallback for behavior claimed by core.

## Repository topology

- `elliotjberman/Pull` is an intentionally one-time fork of
  `git-moss/DrivenByMoss`, not a branch expected to remain mergeable with upstream.
- Treat `elliotjberman/Pull:master` as the normal base and destination for Pull feature pull
  requests. Do not target `git-moss/DrivenByMoss` or interpret its current diff as the Pull review
  surface unless the user explicitly asks for an upstream contribution or resynchronization.

## Worktree lifecycle

- Perform every feature change and other write operation in its own dedicated worktree; only
  read-only inspection may use the main checkout. Keep that checkout clean on `master` and
  fast-forwarded to `origin/master` as the shared synchronization point for concurrent work.
- After a pull request merges or its work is explicitly abandoned, require a clean worktree,
  remove it without force, and delete its local branch with a non-forcing delete. Never discard a
  dirty worktree during cleanup.

## Active findings

- Before architectural work, inspect `docs/findings/`; update or delete any finding whose removal
  criteria the change satisfies.

## Authoritative state and controller feedback

- Treat hardware input as a request to alter state, not as proof that the requested state change
  succeeded.
- Grid lights, displays, and other controller feedback should render authoritative state read back
  from the stable shell or Bitwig. Do not derive feedback directly from the latest press or an
  emitted effect merely to make it feel immediate.
- Treat submitted parameter writes, clip launches, transport actions, and other effects as
  requests. UI state and hardware feedback must come from a later subscribed host read-back, not
  from the value most recently sent to Bitwig.
- Prefer one controller-tick of honest read-back latency over optimistic feedback that can disagree
  with playback. If measured latency is genuinely disruptive, improve state propagation first;
  use optimistic rendering only as an explicit exception with reconciliation and failure tests.
- Tests should distinguish input, requested effects, applied host state, snapshot read-back, and
  rendered output so a mock cannot accidentally confirm an optimistic shortcut.
- Model selected-track/device applicability, visible view, and physical-control layout ownership as
  separate state. A layout may decide which pads it owns, but a generic active-view enum is not
  proof that the selected target has the capability a controller feature needs.
- Derive authoritative selected-track applicability from a private selection-following target, not
  a user-pinnable cursor that can remain attached to a previously selected track.
- When controller actions and rendering use different host proxies, compare their stable target
  identity and fail closed while they disagree. Never render or mutate a pinned model target while
  actions are aimed through a different selected target.
- Treat a successful void Bitwig API call as command submission, not completion of the requested
  playback transition. Serialize dependent commands from a later subscribed host observation, and
  keep any exact actuator/lease frozen until that acknowledgement arrives.
- Fakes for asynchronous Bitwig behavior must separate command submission from host advancement;
  never make a release call synchronously mutate playback state when production read-back is what
  permits the next action.
- A drum-fill session has one opaque Bitwig-owned base and at most one acquired fill lease. A new
  press may replace the value-only pending intent, but it must never retain an older fill beneath
  the replacement or make the pending owner active.
- Serialize a fill replacement across the full host barrier: observe the active fill busy, submit
  Return, observe it later non-busy, retire its exact actuator, wait one later host sample, and only
  then prepare and launch the latest still-valid pending intent.
- Do not use `scheduleTask()` or blocking waits to fake asynchronous cleanup after controller
  `exit()`; API 25 provides no post-exit grace/completion contract. Keep terminal cleanup explicitly
  best-effort, and require a directly addressable restore target if shutdown restoration must be
  guaranteed.

## Bounded stable capability canopy

- Create practical Push input routers and reusable Bitwig cursor, bank, transport, clip, and device
  proxies, interested values, and observers eagerly during extension initialization. A reloadable
  child core may compose only the state and operations already present in this stable bounded
  canopy.
- Do not confuse eagerly installed Bitwig topology with unconditional shell/core sampling. The
  core must return the complete replayable `DesiredBridgeSubscriptions` it currently needs;
  unrequested domains publish their typed `empty()` values and must not incur their high-rate
  snapshot work. Returning a later result replaces the whole subscription set.
- Keep every bank, scanner, actuator pool, and proxy window explicitly bounded. Document its
  capacity, identity/generation rules, selection scope, and any required Bitwig
  session setup next to the feature that consumes it.
- Treat controller input ownership as complete replayable state. An absent route preserves only
  unchanged frozen legacy behavior,
  `OBSERVE` delivers to both the reloadable core and established controller behavior, and
  `EXCLUSIVE` is valid only for a migrated control whose permanent stable binding is intentionally
  semantically inert. Freeze an edge route and its active-core generation at gesture `BEGIN`
  through `LONG` and `END`, even across a route-map change. Do not replace the active core until the
  input router has no core-relevant active gesture, queued motion, or deferred stable callback; a
  pure stable-only `NONE` gesture with no semantic action does not cross the core boundary and does
  not fence replacement. A replacement must never receive the completion of a gesture whose press
  belonged to the previous generation.
- Install input arbitration once, below button consumed-state handling and below any continuous
  command/parameter rebinding. Never add a second MIDI or hardware callback to observe a migrated
  input. Coalesce relative motion by summing deltas and absolute/pressure motion by keeping the
  latest sample until the controller tick; preserve edge ordering around touch release.
- Controller-command arbitration and Bitwig's native `NoteInput` are separate paths. An
  `EXCLUSIVE` pad or pressure route suppresses stable framework commands and state only; it does
  not suppress musical note data that Bitwig routes from the permanent Push `NoteInput`.
- Do not confuse a permanent physical binding with permanent behavior policy. Implement controller
  behavior in the reloadable core with `OBSERVE` or `EXCLUSIVE` routing. Complete the migration:
  move every semantic variant of an exclusively owned gesture into the core, replace its stable
  command with an inert binding, and admit that exact control-and-kind pair to exclusive routing.
  Do not keep a second stable implementation for missing, incomplete, or faulted cores. Missing or
  faulted core behavior is inert and must be reported; a rejected replacement candidate may leave
  the previously active core running because activation is transactional. A restart is required
  only when the physical input, required state/effect capability, or output transport is missing
  from the installed canopy.
- Keep selected-track Note routing behind one stable lifecycle owner. The permanent Push
  `NoteInput` is excluded from `All Inputs`; while an aligned note-capable viewer is active, attach
  it with `Track.addNoteSource()` to the pads track: the private selection-following cursor, or
  the private group-child proxy while a child of the selected group is engaged, never both. The route
  stays on the cursor it was attached through while the pads track is the same track. The core returns one
  complete target-fenced layout-and-route value. Enter by attaching before activating the layout;
  exit by relinquishing the layout, waiting for physical input to become idle, neutralizing
  parent-owned MIDI state, and then detaching. Selection disagreement, a change of pads track and
  core failure detach and fail closed. Replaying an unchanged core result must not churn the route. Bitwig tracks explicitly
  configured for the named `Pads` input remain outside this selected-only controller guarantee.
- Controller-driven track/scene/window mutations must pass the shared host structural-mutation
  guard at the actual Bitwig proxy submission. Keep core and frozen callers on those guarded model
  methods; do not add handler-specific release calls or raw mutation bypasses. Opaque application
  edits conservatively end outstanding Session launch holds before submission.
- Parent-own cleanup for stateful raw MIDI sent through the permanent `NoteInput`. Neutralize
  outstanding poly-pressure, CC, channel-pressure, and pitch-bend state when the active core
  generation changes, selection changes as a conservative safety boundary, or the extension shuts
  down. Do not model
  this target-neutral effect as selected-track MIDI or promise target-specific cleanup; Bitwig
  decides which normally routed tracks receive both the value and its neutralization.
- Checks at prepare time are not enough for effects aimed through mutable proxies.
  Look the track of a `TrackEffect` up by its live channel ID when applying it, never by a slot or
  the selection captured earlier, and do nothing when it is gone. Look clips and scenes up the same
  way; scenes have no ID, so their position counts only with an unchanged scene count. Drum-pad effects
  aim at the pads track, which is the selected track or the engaged child of a selected group:
  fence its identity, the device address, bank base MIDI note and pad channel ID; fail closed if
  any identity changed. The model publishes drum devices only while its pinnable cursor is on the
  private selected track, so a cursor pinned elsewhere has no drum device to render or mutate.
- A requested group child is not the pads track. Treat it as engaged only from host read-back:
  the child proxy pinned on that child, the child still inside the group, and the group still
  selected. Until then, and whenever any of those stops holding, the pads track is the selection.
- An `IParameter` wrapper is not a semantic target identity. Cursor remote-control wrappers survive
  selected-owner and page changes. Fence mutable parameter actuators by their live domain, owner,
  page, and slot/role at prepare and apply time; exclude an unclassified Bitwig parameter proxy
  rather than leasing it by Java object identity.
- Do not imply that eager proxy/interested-value setup covers arbitrary project state. Bitwig proxy
  topology is initialization-owned, bank windows are finite, and projects are unbounded; a feature
  outside the installed canopy still requires a shell/API change and Bitwig restart.
- A core-only change inside the installed API/canopy hot reloads. Changing a parent-loaded API
  contract, adding a Bitwig proxy/property/observer, changing a permanent binding or proxy capacity,
  or broadening hardware output ownership requires a shell build/install and Bitwig restart.
- `ARCH.md` records the current working Core API composition contract and live activation status. Each view contributes fixed claims,
  facets, state subscriptions, semantic actions, musical routing, and owned output; workspaces may
  merge only disjoint contributions. `ARCH.md` is the canonical current inventory and
  `docs/views-api-design.md` is the detailed contract—do not duplicate or extend product policy in
  this instruction file.
- Preserve these migration boundaries: physical controller mappings use permanent semantic
  identities while all 64 raw PAD actions remain ordinary-dispatch-only; generic button/grid light
  arbitration grants no semantic ownership by itself; display producers stay within compiler-owned
  clip scopes; and unclaimed light/display behavior remains frozen legacy policy.
- Session controls are core-exclusive, including Stop-plus-pad. Plain Stop targets the
  private selected track, Shift/Select Stop targets the exact bounded Session bank, and
  Stop-plus-track captures the exact visible bank track and stops it without changing selection. Mute/Solo and
  Record/overdub toggles must serialize dependent writes across later authoritative read-back.
- Master is a page replacement over the exact selected composition, not a workspace-ID-specific
  screen. It must retain the active Session/Drum/Note routes and view lifecycles. The temporary
  full-grid/full-display overlay plane remains an explicit whole-surface carveout; ordinary base
  display regions compose through claims.
- Stable adapter facets and other remaining debt listed in `ARCH.md`
  are not extension points. Missing/faulted core output
  stays blank or inert instead of reviving deleted policy.

## Bitwig controller API compatibility

- This repository currently targets Bitwig controller API 26. Keep the
  `com.bitwig:extension-api` version in `pom.xml` and
  `AbstractControllerExtensionDefinition.getRequiredAPIVersion()` exactly synchronized.
  Do not confuse this Bitwig API version with the separate reloadable-core API version.
- Bitwig 6.2 runs extensions on a Java without the `java.desktop` module. Production code must not
  use `java.awt`, `javax.imageio` or `javax.sound`; tests may, because they run on the full JDK.
- Before adding or changing a direct `com.bitwig.extension.*` call, verify the exact method
  and overload against the locally resolved `extension-api` JAR for the declared version.
  Do not rely on old examples, memory, or successful compilation alone.
- Do not introduce calls marked `@Deprecated` in the declared Bitwig API. Bitwig may reject
  deprecated controller methods at runtime instead of merely logging a warning.
- For changes that touch Bitwig API objects, run the complete package build with deprecation
  reporting enabled:

  ```bash
  mvn -o -Dmaven.compiler.showDeprecation=true package
  ```

  Treat every deprecation warning in changed code as a blocking failure.
- Fake-host tests do not exercise Bitwig's runtime proxy enforcement. After the offline build
  passes, explicitly call out when a first live Bitwig smoke test is still required.
- When a controller fails during startup, inspect `~/Library/Logs/Bitwig/BitwigStudio.log` and
  `~/Library/Logs/Bitwig/BitwigStudio-previous-run.log` for the full stack trace before patching.
