// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.LightBlink;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;

import java.util.*;

/** Complete Session gestures and observed feedback for either installed launcher window. */
public final class SessionView implements ControllerView
{
    public static final String SCENE_LAUNCH = "scene-launch";
    private static final ControlId STOP = PushControlIds.button ("STOP_CLIP");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final ControlId SELECT = PushControlIds.button ("SELECT");
    private static final ControlId DELETE = PushControlIds.button ("DELETE");
    private static final ControlId DUPLICATE = PushControlIds.button ("DUPLICATE");
    private static final ControlId BROWSE = PushControlIds.button ("BROWSE");
    private static final ControlId UP = PushControlIds.button ("ARROW_UP");
    private static final ControlId DOWN = PushControlIds.button ("ARROW_DOWN");
    private static final ControlId PAGE_LEFT = PushControlIds.button ("PAGE_LEFT");
    private static final ControlId PAGE_RIGHT = PushControlIds.button ("PAGE_RIGHT");
    private static final ControlId OCTAVE_DOWN = PushControlIds.button ("OCTAVE_DOWN");
    private static final ControlId OCTAVE_UP = PushControlIds.button ("OCTAVE_UP");
    private static final List<ControlId> TRACKS = controls ("ROW1_", 8);
    private static final List<ControlId> SCENES = controls ("SCENE", 8);
    private static final List<ControlId> PADS = java.util.stream.IntStream.rangeClosed (1, 64).mapToObj (PushControlIds::pad).toList ();
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor WHITE = new RgbColor (255, 255, 255);
    private static final RgbColor RED = new RgbColor (255, 0, 0);
    private static final RgbColor DIM = new RgbColor (30, 30, 30);
    private static final RgbColor ROSE = new RgbColor (114, 17, 106);
    private static final RgbColor GREEN = new RgbColor (0, 89, 0);
    private static final RgbColor GREEN_SELECTED = new RgbColor (0, 255, 0);
    private static final RgbColor AMBER = new RgbColor (89, 29, 0);
    private static final Set<BridgeSubscription> SUBSCRIPTIONS = Set.of (BridgeSubscription.SELECTED_TRACK, BridgeSubscription.SESSION_BANK,
        BridgeSubscription.SESSION_CLIPS, BridgeSubscription.CONTROLLER_SETTINGS, BridgeSubscription.PROJECT);

    private final int rows;
    private final boolean scenesEnabled;
    private final ViewProfile profile;
    // One entry per physical launcher control; the shared router owns admission and cancellation.
    private final Map<ControlId, CoreEffect> releases = new LinkedHashMap<> ();
    private final Map<ControlId, PendingClip> pending = new LinkedHashMap<> ();
    private ClipLocation copySource;
    private String project = "";
    private PendingNavigation navigation;

    private SessionView (final int rows, final boolean scenesEnabled)
    {
        this.rows = rows;
        this.scenesEnabled = scenesEnabled;
        this.profile = profile (rows, scenesEnabled);
    }

    public static SessionView full () { return new SessionView (8, true); }
    public static SessionView upper (final boolean scenesEnabled) { return new SessionView (4, scenesEnabled); }
    @Override public String id () { return "session-" + this.profile.id (); }
    @Override public ViewProfile profile () { return this.profile; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return SUBSCRIPTIONS; }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (!this.pending.isEmpty () || this.navigation != null, !this.pending.isEmpty () || this.navigation != null); }

    /** Vertical scene arrows remain core-owned when a legacy parameter body owns the horizontal keys. */
    public ControllerView legacyPageNavigation () { return new LegacyPageNavigation (); }

    @Override public void deactivate () { this.navigation = null; this.pending.clear (); }

    @Override
    public void reconcile (final ControllerSnapshot snapshot)
    {
        final String current = snapshot.bridge ().project ().projectIdentity ();
        final boolean sameProject = current.equals (this.project);
        this.project = current;
        if (!sameProject || this.copySource != null && !this.visible (this.copySource, snapshot)) this.copySource = null;
        this.pending.entrySet ().removeIf (entry -> !sameProject || this.waitingFor (entry.getKey (), entry.getValue (), snapshot) == null);
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (STOP.equals (control)) return TrackInputTargets.stop (control, snapshot);
        if (PADS.contains (control) || SCENES.contains (control))
        {
            final var bank = snapshot.bridge ().sessionBank ();
            return new InputTarget.Composite (List.of (new InputTarget.SessionBank (control, bank.generation (), bank.shape ()),
                new InputTarget.Context (control, "project", snapshot.bridge ().project ().projectIdentity ())));
        }
        return ControllerView.super.inputTarget (control, kind, snapshot);
    }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        this.pending.remove (control);
        return this.finish (control);
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input)) return this.advancePending (snapshot);
        if (input.kind () != InputKind.PAD && input.kind () != InputKind.BUTTON) return List.of ();
        final ControlId control = input.controlId ();
        if (STOP.equals (control)) return input.phase () == InputPhase.END ? stopSelectedTrack (snapshot) : List.of ();
        if (input.phase () == InputPhase.END) return this.finish (control);
        if (input.phase () != InputPhase.BEGIN) return List.of ();
        if (PADS.contains (control)) return this.pressPad (control, snapshot);
        if (this.scenesEnabled && SCENES.indexOf (control) >= 0 && SCENES.indexOf (control) < this.rows) return this.pressScene (control, snapshot);
        return this.navigate (control, snapshot);
    }

    private List<CoreEffect> pressPad (final ControlId control, final ControllerSnapshot snapshot)
    {
        final ClipLocation target = this.pending.containsKey (control) ? null : this.clip (control, snapshot);
        if (target == null) return List.of ();
        final var slot = slot (control, snapshot);
        final var settings = snapshot.bridge ().controllerSettings ().session ();
        if (!settings.available ()) return List.of ();
        final List<CoreEffect> effects = new ArrayList<> ();
        if (settings.selectOnLaunch ()) effects.add (new ClipEffect (target, ClipEffect.Action.SELECT));
        if (!snapshot.bridge ().sessionBank ().tracks ().get (column (control)).recordArmed () || slot.hasContent ())
            effects.add (this.launch (control, target, held (snapshot, SHIFT)));
        else if (settings.actionForArmedPad () == 0)
        {
            if (!slot.recording ())
            {
                effects.add (new ClipEffect (target, ClipEffect.Action.RECORD));
                this.pending.put (control, new PendingClip (target, false, false));
            }
            else effects.add (this.launch (control, target, false));
        }
        else if (settings.actionForArmedPad () == 1)
        {
            effects.add (new ClipEffect (target, new ClipEffect.Create (settings.newClipLengthBeats ())));
            this.pending.put (control, new PendingClip (target, true, false));
        }
        return effects;
    }

    private List<CoreEffect> pressScene (final ControlId control, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.selectScene (control, snapshot));
        if (effects.isEmpty ()) return effects;
        this.releases.put (control, this.onScene (control, SceneEffect.Action.RELEASE, snapshot).getFirst ());
        effects.addAll (this.onScene (control, held (snapshot, SHIFT) ? SceneEffect.Action.LAUNCH_ALTERNATIVE : SceneEffect.Action.LAUNCH, snapshot));
        return effects;
    }

    private List<CoreEffect> selectScene (final ControlId control, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.onScene (control, SceneEffect.Action.SELECT, snapshot));
        if (!effects.isEmpty () && !scene (control, snapshot).name ().isBlank ()) effects.add (new ShowHostNotificationEffect (scene (control, snapshot).name ()));
        return effects;
    }

    private List<CoreEffect> onScene (final ControlId control, final SceneEffect.Action action, final ControllerSnapshot snapshot)
    {
        if (!this.ready (snapshot) || !scene (control, snapshot).exists ()) return List.of ();
        return List.of (new SceneEffect (scene (control, snapshot).position (), sceneCount (snapshot), action));
    }

    private static SessionSceneSnapshot scene (final ControlId control, final ControllerSnapshot snapshot)
    {
        return snapshot.bridge ().sessionBank ().clips ().scenes ().get (SCENES.indexOf (control));
    }

    @Override
    public List<Shortcut> shortcuts ()
    {
        final Set<ControlId> pads = Set.copyOf (PADS.subList (64 - this.rows * 8, 64));
        final List<Shortcut> shortcuts = new ArrayList<> (List.of (
            new Shortcut (Set.of (SHIFT, SELECT), InputKind.PAD, pads, this::jump),
            this.onClip (SELECT, pads, (pad, clip, snapshot) -> slot (pad, snapshot).exists () ? new ClipEffect (clip, ClipEffect.Action.SELECT) : null),
            this.onClip (DELETE, pads, (pad, clip, snapshot) -> slot (pad, snapshot).exists () ? new ClipEffect (clip, ClipEffect.Action.REMOVE) : null),
            this.onClip (DUPLICATE, pads, this::copyOrPaste),
            this.onClip (STOP, pads, (pad, clip, snapshot) -> new TrackEffect (clip.channelId (), held (snapshot, SHIFT) ? TrackEffect.Action.STOP_IMMEDIATELY : TrackEffect.Action.STOP)),
            this.onClip (BROWSE, pads, (pad, clip, snapshot) -> new ClipEffect (clip, ClipEffect.Action.BROWSE)),
            new Shortcut (Set.of (STOP), InputKind.BUTTON, Set.copyOf (TRACKS), SessionView::stopVisibleTrack),
            new Shortcut (Set.of (SHIFT), InputKind.BUTTON, Set.of (STOP), SessionView::stopBank),
            new Shortcut (Set.of (SELECT), InputKind.BUTTON, Set.of (STOP), SessionView::stopBank)));
        final Set<ControlId> scenes = Set.copyOf (SCENES.subList (0, this.rows));
        if (this.scenesEnabled) shortcuts.addAll (List.of (
            new Shortcut (Set.of (SELECT), InputKind.BUTTON, scenes, this::selectScene),
            new Shortcut (Set.of (DELETE), InputKind.BUTTON, scenes, (scene, snapshot) -> this.onScene (scene, SceneEffect.Action.REMOVE, snapshot)),
            new Shortcut (Set.of (DUPLICATE), InputKind.BUTTON, scenes, (scene, snapshot) -> this.onScene (scene, SceneEffect.Action.DUPLICATE, snapshot))));
        return shortcuts;
    }

    private Shortcut onClip (final ControlId held, final Set<ControlId> pads, final ClipAction action)
    {
        return new Shortcut (Set.of (held), InputKind.PAD, pads, (pad, snapshot) -> {
            // A pad still waiting for its new clip does nothing else.
            final ClipLocation clip = this.pending.containsKey (pad) ? null : this.clip (pad, snapshot);
            final CoreEffect effect = clip == null ? null : action.on (pad, clip, snapshot);
            return effect == null ? List.of () : List.of (effect);
        });
    }

    /** The grid shows one pad per page of eight tracks while Shift and Select are held. */
    private List<CoreEffect> jump (final ControlId pad, final ControllerSnapshot snapshot)
    {
        if (this.pending.containsKey (pad) || !this.ready (snapshot)) return List.of ();
        this.navigation = null;
        final var bank = snapshot.bridge ().sessionBank ();
        final int index = PADS.indexOf (pad);
        final int trackPage = bank.trackOffset () / 8;
        final int scenePage = bank.sceneOffset () / this.rows;
        return List.of (new SetSessionBankPositionEffect (bank.generation (),
            (trackPage / 8 * 8 + index % 8) * 8, (scenePage / this.rows * this.rows + 7 - index / 8) * this.rows));
    }

    private CoreEffect copyOrPaste (final ControlId pad, final ClipLocation clip, final ControllerSnapshot snapshot)
    {
        if (slot (pad, snapshot).hasContent ()) this.copySource = clip;
        else if (this.copySource != null) return new ClipEffect (clip, new ClipEffect.CopyFrom (this.copySource));
        return null;
    }

    private static SessionSlotSnapshot slot (final ControlId pad, final ControllerSnapshot snapshot)
    {
        return snapshot.bridge ().sessionBank ().clips ().slot (column (pad), row (pad));
    }

    private CoreEffect launch (final ControlId control, final ClipLocation clip, final boolean alternative)
    {
        this.releases.put (control, new ClipEffect (clip, ClipEffect.Action.RELEASE));
        return new ClipEffect (clip, alternative ? ClipEffect.Action.LAUNCH_ALTERNATIVE : ClipEffect.Action.LAUNCH);
    }

    private List<CoreEffect> finish (final ControlId control)
    {
        final var waiting = this.pending.get (control);
        if (waiting != null) this.pending.put (control, new PendingClip (waiting.target (), waiting.created (), true));
        final var release = this.releases.remove (control);
        return release == null ? List.of () : List.of (release);
    }

    private List<CoreEffect> advancePending (final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.advanceNavigation (snapshot));
        final var iterator = this.pending.entrySet ().iterator ();
        while (iterator.hasNext ())
        {
            final var entry = iterator.next ();
            final var intent = entry.getValue ();
            final ClipLocation clip = this.waitingFor (entry.getKey (), intent, snapshot);
            if (clip == null)
            {
                iterator.remove ();
                continue;
            }
            final var slot = slot (entry.getKey (), snapshot);
            // While playback is stopped Bitwig only queues the recording; launching it starts both.
            if (intent.created () ? !slot.hasContent () : !slot.recording () && !slot.recordingQueued ()) continue;
            iterator.remove ();
            if (intent.created ()) effects.add (new ClipEffect (clip, ClipEffect.Action.SELECT));
            effects.add (this.launch (entry.getKey (), clip, false));
            if (intent.created ()) effects.add (new SetTransportStateEffect (TransportState.LAUNCHER_OVERDUB, true));
            if (intent.released ()) effects.add (this.releases.remove (entry.getKey ()));
        }
        return effects;
    }

    private List<CoreEffect> navigate (final ControlId control, final ControllerSnapshot snapshot)
    {
        if (!this.ready (snapshot)) return List.of ();
        final var bank = snapshot.bridge ().sessionBank ();
        final boolean tracks = PAGE_LEFT.equals (control) || PAGE_RIGHT.equals (control);
        final boolean arrow = UP.equals (control) || DOWN.equals (control);
        final boolean scenes = this.rows == 8 && (OCTAVE_DOWN.equals (control) || OCTAVE_UP.equals (control) || arrow);
        if (!tracks && !scenes) return List.of ();
        this.navigation = null;
        final boolean previous = PAGE_LEFT.equals (control) || OCTAVE_UP.equals (control) || UP.equals (control);
        final boolean page = !arrow || held (snapshot, SHIFT);
        final var bounds = tracks ? bank.clips ().trackNavigation () : bank.clips ().sceneNavigation ();
        if (previous ? !(page ? bounds.previousPage () : bounds.previousItem ()) : !(page ? bounds.nextPage () : bounds.nextItem ())) return List.of ();
        final int position = Math.max (0, (tracks ? bank.trackOffset () : bank.sceneOffset ()) + (previous ? -1 : 1) * (page ? tracks ? 8 : this.rows : 1));
        if (page) this.navigation = new PendingNavigation (snapshot.bridge ().project ().projectIdentity (), bank.shape (), bank.generation (),
            tracks ? position : bank.trackOffset (), scenes ? position : bank.sceneOffset (), scenes);
        return List.of (new SetSessionBankPositionEffect (bank.generation (), tracks ? position : -1, scenes ? position : -1));
    }

    private List<CoreEffect> advanceNavigation (final ControllerSnapshot snapshot)
    {
        final var intent = this.navigation;
        if (intent == null) return List.of ();
        final var bank = snapshot.bridge ().sessionBank ();
        if (!intent.project ().equals (snapshot.bridge ().project ().projectIdentity ()) || !intent.shape ().equals (bank.shape ()))
        {
            this.navigation = null;
            return List.of ();
        }
        if (bank.generation () == intent.generation ()) return List.of ();
        if (!this.ready (snapshot)) return List.of ();
        this.navigation = null;
        if (bank.trackOffset () != intent.trackOffset () || bank.sceneOffset () != intent.sceneOffset ()) return List.of ();
        if (intent.scene ()) return this.onScene (SCENES.getFirst (), SceneEffect.Action.SELECT, snapshot);
        final var track = bank.tracks ().getFirst ();
        return track.exists () ? List.of (new TrackEffect (track.channelId (), TrackEffect.Action.SELECT)) : List.of ();
    }

    private static List<CoreEffect> stopVisibleTrack (final ControlId control, final ControllerSnapshot snapshot)
    {
        final var bank = snapshot.bridge ().sessionBank ();
        final int index = TRACKS.indexOf (control);
        return bank.shape ().isPresent () && index < bank.tracks ().size () ? stop (bank.tracks ().get (index)) : List.of ();
    }

    private static List<CoreEffect> stopSelectedTrack (final ControllerSnapshot snapshot) { return stop (snapshot.bridge ().selectedTrack ()); }

    private static List<CoreEffect> stop (final TrackSnapshot track)
    {
        return track.exists () ? List.of (new TrackEffect (track.channelId (), TrackEffect.Action.STOP_IMMEDIATELY)) : List.of ();
    }

    private static List<CoreEffect> stopBank (final ControlId stop, final ControllerSnapshot snapshot)
    {
        final var bank = snapshot.bridge ().sessionBank ();
        return bank.shape ().isPresent () ? List.of (new StopSessionBankEffect (bank.generation ())) : List.of ();
    }

    private boolean ready (final ControllerSnapshot snapshot)
    {
        final var bank = snapshot.bridge ().sessionBank ();
        return snapshot.bridge ().project ().available () && bank.shape ().tracks () == 8 && bank.shape ().scenes () == this.rows && bank.clips ().aligned ();
    }

    /** The slot a pad stands for, or null while the window is not ready or has no track there. */
    private ClipLocation clip (final ControlId pad, final ControllerSnapshot snapshot)
    {
        if (!this.ready (snapshot) || row (pad) >= this.rows) return null;
        final var bank = snapshot.bridge ().sessionBank ();
        final TrackSnapshot track = bank.tracks ().get (column (pad));
        return track.exists () ? new ClipLocation (track.channelId (), bank.sceneOffset () + row (pad), sceneCount (snapshot)) : null;
    }

    /** The slot a pad is waiting for, or null when the pad shows another one. A clip below the last scene can add scenes, so their number may differ. */
    private ClipLocation waitingFor (final ControlId pad, final PendingClip intent, final ControllerSnapshot snapshot)
    {
        final ClipLocation clip = this.clip (pad, snapshot);
        return clip != null && clip.channelId ().equals (intent.target ().channelId ()) && clip.scene () == intent.target ().scene () ? clip : null;
    }

    private boolean visible (final ClipLocation clip, final ControllerSnapshot snapshot)
    {
        final var bank = snapshot.bridge ().sessionBank ();
        final int row = clip.scene () - bank.sceneOffset ();
        return this.ready (snapshot) && clip.sceneCount () == sceneCount (snapshot) && row >= 0 && row < this.rows &&
            bank.tracks ().stream ().anyMatch (track -> track.channelId ().equals (clip.channelId ()));
    }

    private static int column (final ControlId pad) { return PADS.indexOf (pad) % 8; }
    private static int row (final ControlId pad) { return 7 - PADS.indexOf (pad) / 8; }
    private static int sceneCount (final ControllerSnapshot snapshot) { return snapshot.bridge ().sessionBank ().clips ().sceneNavigation ().itemCount (); }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        final Map<ControlId, LightBlink> blinks = new LinkedHashMap<> ();
        lights.put (STOP, held (snapshot, STOP) ? RED : WHITE);
        final var bank = snapshot.bridge ().sessionBank ();
        final boolean available = this.ready (snapshot);
        final boolean birdsEye = held (snapshot, SHIFT) && held (snapshot, SELECT);
        for (int row = 0; row < this.rows; row++)
        {
            for (int column = 0; column < 8; column++)
            {
                final ControlId control = PADS.get ((7 - row) * 8 + column);
                if (!available) lights.put (control, OFF);
                else if (birdsEye) lights.put (control, this.birdsEyeColor (column, row, bank));
                else this.drawSlot (control, bank.clips ().slot (column, row), bank.tracks ().get (column).recordArmed (), snapshot.bridge ().controllerSettings ().session ().drawRecordStripe (), lights, blinks);
            }
            if (this.scenesEnabled)
            {
                final var scene = available ? bank.clips ().scenes ().get (row) : SessionSceneSnapshot.empty ();
                lights.put (SCENES.get (row), !scene.exists () ? OFF : scene.selected () ? GREEN_SELECTED : GREEN);
            }
        }
        final var tracks = available ? bank.clips ().trackNavigation () : BankNavigationSnapshot.empty ();
        final var scenes = available ? bank.clips ().sceneNavigation () : BankNavigationSnapshot.empty ();
        lights.put (PAGE_LEFT, tracks.previousPage () ? DIM : OFF);
        lights.put (PAGE_RIGHT, tracks.nextPage () ? DIM : OFF);
        if (this.rows == 8)
        {
            // Preserve Push's existing octave availability convention separately from its direction.
            lights.put (OCTAVE_UP, scenes.nextPage () ? DIM : OFF);
            lights.put (OCTAVE_DOWN, scenes.previousPage () ? DIM : OFF);
        }
        return new ViewOutput (lights, Map.of ()).withLightBlinks (blinks);
    }

    private void drawSlot (final ControlId control, final SessionSlotSnapshot slot, final boolean armed, final boolean stripe,
                          final Map<ControlId, RgbColor> lights, final Map<ControlId, LightBlink> blinks)
    {
        final RgbColor color;
        if (slot.recordingQueued ()) { color = ROSE; blinks.put (control, new LightBlink (OFF, true)); }
        else if (slot.recording ()) { color = slot.color (); blinks.put (control, new LightBlink (ROSE, false)); }
        else if (slot.playbackQueued () || slot.stopQueued ()) { color = slot.color (); blinks.put (control, new LightBlink (GREEN, true)); }
        else if (slot.playing ()) { color = slot.color (); blinks.put (control, new LightBlink (GREEN, false)); }
        else if (slot.hasContent ())
        {
            color = slot.color ();
            if (slot.selected ()) blinks.put (control, new LightBlink (WHITE, false));
        }
        else color = slot.exists () && armed && stripe ? AMBER : OFF;
        lights.put (control, color);
    }

    private RgbColor birdsEyeColor (final int column, final int row, final SessionBankSnapshot bank)
    {
        final int trackPage = (bank.trackOffset () + 7) / 8;
        final int scenePage = (bank.sceneOffset () + this.rows - 1) / this.rows;
        if (column == trackPage % 8 && row == scenePage % this.rows) return GREEN;
        return column + trackPage / 8 * 8 < (bank.clips ().trackNavigation ().itemCount () + 7) / 8 &&
            row + scenePage / this.rows * this.rows < (bank.clips ().sceneNavigation ().itemCount () + this.rows - 1) / this.rows ? AMBER : OFF;
    }

    private static ViewProfile profile (final int rows, final boolean scenesEnabled)
    {
        final Set<SurfaceClaim> claims = new LinkedHashSet<> ();
        for (final var area: List.of (SurfaceArea.STOP_CLIP_BUTTON, SurfaceArea.GRID_UPPER, SurfaceArea.NAVIGATION_PAGE)) own (claims, area);
        if (rows == 8)
            for (final var area: List.of (SurfaceArea.GRID_LOWER, SurfaceArea.SCENE_KEYS_UPPER, SurfaceArea.SCENE_KEYS_LOWER, SurfaceArea.NAVIGATION_OCTAVE)) own (claims, area);
        for (final var area: List.of (SurfaceArea.SHIFT_MODIFIER, SurfaceArea.SOFT_KEYS_LOWER)) claims.add (new SurfaceClaim (area, SurfaceClaim.Kind.OBSERVE_INPUT));
        if (rows == 8) return ViewProfile.fixed ("full", claims, Set.of (ControllerViewFacet.SESSION_GRID_FULL));
        final var sceneFacet = new ViewFacet (SCENE_LAUNCH, Set.of (new SurfaceClaim (SurfaceArea.SCENE_KEYS_UPPER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.SCENE_KEYS_UPPER, SurfaceClaim.Kind.OUTPUT)), Set.of (ControllerViewFacet.SESSION_SCENE_KEYS_UPPER));
        return new ViewProfile ("upper", claims, Set.of (ControllerViewFacet.SESSION_CLIP_GRID_UPPER), Map.of (SCENE_LAUNCH, sceneFacet), scenesEnabled ? Set.of (SCENE_LAUNCH) : Set.of ());
    }

    private static void own (final Set<SurfaceClaim> claims, final SurfaceArea area)
    {
        claims.add (new SurfaceClaim (area, SurfaceClaim.Kind.EXCLUSIVE_INPUT));
        claims.add (new SurfaceClaim (area, SurfaceClaim.Kind.OUTPUT));
    }
    private static boolean held (final ControllerSnapshot snapshot, final ControlId control) { return snapshot.pressedControls ().contains (control); }
    private static List<ControlId> controls (final String prefix, final int count)
    {
        return java.util.stream.IntStream.rangeClosed (1, count).mapToObj (index -> PushControlIds.button (prefix + index)).toList ();
    }
    private final class LegacyPageNavigation implements ControllerView
    {
        private final ViewProfile arrows = ViewProfile.fixed ("legacy-parameter-arrows", Set.of (
            new SurfaceClaim (SurfaceArea.NAVIGATION_HORIZONTAL, SurfaceClaim.Kind.STABLE_ADAPTER_INPUT),
            new SurfaceClaim (SurfaceArea.NAVIGATION_HORIZONTAL, SurfaceClaim.Kind.STABLE_ADAPTER_OUTPUT),
            new SurfaceClaim (SurfaceArea.NAVIGATION_VERTICAL, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.NAVIGATION_VERTICAL, SurfaceClaim.Kind.OUTPUT),
            new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of (ControllerViewFacet.SESSION_GRID_FULL));
        @Override public String id () { return "session-legacy-page-navigation"; }
        @Override public ViewProfile profile () { return this.arrows; }
        @Override public Set<BridgeSubscription> bridgeSubscriptions () { return SUBSCRIPTIONS; }
        @Override public void deactivate () { SessionView.this.navigation = null; }
        @Override
        public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
        {
            return event instanceof final ControllerInputEvent input && input.phase () == InputPhase.BEGIN &&
                (UP.equals (input.controlId ()) || DOWN.equals (input.controlId ())) ? SessionView.this.navigate (input.controlId (), snapshot) : List.of ();
        }
        @Override
        public ViewOutput render (final ControllerSnapshot snapshot)
        {
            final var bounds = SessionView.this.ready (snapshot) ? snapshot.bridge ().sessionBank ().clips ().sceneNavigation () : BankNavigationSnapshot.empty ();
            final boolean shift = held (snapshot, SHIFT);
            return new ViewOutput (Map.of (UP, (shift ? bounds.previousPage () : bounds.previousItem ()) ? DIM : OFF,
                DOWN, (shift ? bounds.nextPage () : bounds.nextItem ()) ? DIM : OFF), Map.of ());
        }
    }

    @FunctionalInterface
    private interface ClipAction { CoreEffect on (ControlId pad, ClipLocation clip, ControllerSnapshot snapshot); }
    private record PendingClip (ClipLocation target, boolean created, boolean released) { }
    private record PendingNavigation (String project, SessionBankShape shape, long generation, int trackOffset, int sceneOffset, boolean scene) { }
}
