// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.ui.page.TrackFooterRenderer;
import de.mossgrabers.pull.core.ui.page.PageVisuals;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Track footer: release-time modifiers, selected-group navigation, and host-read lights. Held Shift shows and toggles monitoring. */
public final class CurrentTrackFooterView implements ControllerView
{
    private static final ControlId DUPLICATE = PushControlIds.button ("DUPLICATE");
    private static final ControlId DELETE = PushControlIds.button ("DELETE");
    private static final ControlId RECORD = PushControlIds.button ("RECORD");
    private static final ControlId SELECT = PushControlIds.button ("SELECT");
    private static final ControlId STOP = PushControlIds.button ("STOP_CLIP");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final RgbColor MONITORING = new RgbColor (0, 255, 0);
    private static final RgbColor NOT_MONITORING = new RgbColor (0, 64, 0);
    private static final List<ControlId> BUTTONS = java.util.stream.IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button ("ROW1_" + index)).toList ();
    private static final Set<ControllerActionBinding> ACTIONS = BUTTONS.stream ().map (button -> new ControllerActionBinding (button, InputKind.BUTTON, Set.of (new ControllerActionIntent (ControllerActionId.NAVIGATE_SELECTED_TARGET, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)), new ControllerActionIntent (ControllerActionId.STOP_VISIBLE_SESSION_TRACK, Set.of (ControllerStateScope.SESSION_PLAYBACK))))).collect (java.util.stream.Collectors.toUnmodifiableSet ());
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DUPLICATE_BUTTON, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.DELETE_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.RECORD_BUTTON, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.SELECT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private final ButtonGestureConsumption buttonGestures;
    private final SessionStopGesture stopGesture;
    private final ButtonPresses presses = new ButtonPresses ();
    private final List<AuthoritativeBooleanToggle<CurrentTrackTarget>> arms = lanes ();
    private final List<AuthoritativeBooleanToggle<CurrentTrackTarget>> groups = lanes ();
    private final List<AuthoritativeBooleanToggle<CurrentTrackTarget>> monitors = lanes ();
    private final PageNavigation pages;

    public CurrentTrackFooterView (final ButtonGestureConsumption buttonGestures, final SessionStopGesture stopGesture, final PageNavigation pages)
    {
        this.pages = java.util.Objects.requireNonNull (pages, "pages");
        this.buttonGestures = java.util.Objects.requireNonNull (buttonGestures, "buttonGestures");
        this.stopGesture = java.util.Objects.requireNonNull (stopGesture, "stopGesture");
    }

    @Override
    public String id () { return "current-track-footer"; }

    @Override
    public ViewProfile profile () { return PROFILE; }

    @Override
    public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.CURRENT_TRACK_BANK, BridgeSubscription.CONTROLLER_LAYOUT);
    }

    @Override
    public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        final int index = BUTTONS.indexOf (control);
        if (kind != InputKind.BUTTON || index < 0)
            return ControllerView.super.inputTarget (control, kind, snapshot);
        return TrackInputTargets.row (control, index, snapshot);
    }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final de.mossgrabers.pull.core.view.InputTarget target, final ControllerSnapshot snapshot)
    {
        if (kind == InputKind.BUTTON) this.presses.cancel (control);
        return List.of ();
    }

    @Override
    public CoreExecutionRequirements executionRequirements ()
    {
        return new CoreExecutionRequirements (this.arms.stream ().anyMatch (AuthoritativeBooleanToggle::pending) || this.groups.stream ().anyMatch (AuthoritativeBooleanToggle::pending) || this.monitors.stream ().anyMatch (AuthoritativeBooleanToggle::pending));
    }

    @Override
    public void deactivate ()
    {
        this.presses.clear ();
        this.arms.forEach (AuthoritativeBooleanToggle::clear);
        this.groups.forEach (AuthoritativeBooleanToggle::clear);
        this.monitors.forEach (AuthoritativeBooleanToggle::clear);
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final int index = BUTTONS.indexOf (input.controlId ());
        final SessionBankSnapshot session = snapshot.bridge ().sessionBank ();
        if (!snapshot.pressedControls ().contains (STOP) || !session.shape ().isPresent ())
            return this.presses.begin (input.controlId (), binding.intent (ControllerActionId.NAVIGATE_SELECTED_TARGET), new TrackPress (index));
        this.stopGesture.consume ();
        final SessionTrackSnapshot track = index < session.tracks ().size () ? session.tracks ().get (index) : SessionTrackSnapshot.empty ();
        return this.presses.begin (input.controlId (), binding.intent (ControllerActionId.STOP_VISIBLE_SESSION_TRACK), new ButtonPresses.Press ().then (latest -> {
            final ConsumeControllerButtonEffect consume = new ConsumeControllerButtonEffect (input.controlId ());
            final SessionBankSnapshot live = latest.bridge ().sessionBank ();
            final boolean unchanged = track.exists () && live.generation () == session.generation () && live.shape ().equals (session.shape ()) && index < live.tracks ().size () && live.tracks ().get (index).channelId ().equals (track.channelId ());
            return unchanged ? List.of (consume, new StopSessionTrackEffect (session.generation (), session.shape (), index, track.channelId (), true)) : List.of (consume);
        }));
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.advanceToggles (snapshot));
        effects.addAll (this.presses.handle (event, snapshot));
        return List.copyOf (effects);
    }

    /** Holding goes to the parent group; releasing does what the modifiers held at that moment say. */
    private final class TrackPress extends ButtonPresses.Press
    {
        private final int index;
        private TrackPress (final int index) { this.index = index; }

        @Override
        List<CoreEffect> onLong (final ControllerSnapshot snapshot)
        {
            final CurrentTrackBankSnapshot held = snapshot.bridge ().currentTrackBank ();
            this.then (latest -> {
                final CurrentTrackBankSnapshot bank = latest.bridge ().currentTrackBank ();
                return bank.parentAvailable () && bank.parentGeneration () == held.parentGeneration () && bank.cursorChannelId ().equals (held.cursorChannelId ()) ?
                    List.of (new NavigateTrackParentEffect (held.parentGeneration (), held.cursorChannelId ())) : List.of ();
            });
            return List.of (new ConsumeControllerButtonEffect (BUTTONS.get (this.index)));
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            if (this.longSeen ()) return List.of ();
            final Intent intent = CurrentTrackFooterView.this.captureRelease (this.index, snapshot);
            this.then (latest -> CurrentTrackFooterView.this.execute (intent, latest));
            // Consumption belongs to this physical release. Waiting for Snapback could miss the
            // modifier's own release or consume a later press instead.
            return intent.consume () == null ? List.of () : List.of (new ConsumeControllerButtonEffect (intent.consume ()));
        }
    }

    private Intent captureRelease (final int index, final ControllerSnapshot snapshot)
    {
        final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
        final CurrentTrackTarget target = target (bank, index);
        final Set<ControlId> pressed = snapshot.pressedControls ();
        final Operation operation;
        final ControlId consume;
        if (pressed.contains (DUPLICATE)) { operation = Operation.DUPLICATE; consume = DUPLICATE; }
        else if (pressed.contains (DELETE)) { operation = Operation.REMOVE; consume = DELETE; }
        else if (pressed.contains (RECORD)) { operation = Operation.ARM; consume = RECORD; this.buttonGestures.consume (RECORD); }
        else if (pressed.contains (SELECT)) { operation = Operation.NONE; consume = SELECT; }
        else
        {
            consume = null;
            if (target == null)
                operation = Operation.NONE;
            else
            {
                final CurrentTrackSnapshot track = bank.tracks ().get (index);
                if (pressed.contains (SHIFT) && canMonitor (track)) operation = Operation.MONITOR;
                else operation = !track.track ().selected () ? Operation.SELECT : isGroup (track) ? pressed.contains (SHIFT) ? Operation.GROUP_TOGGLE : Operation.ENTER : Operation.DEVICE;
            }
        }
        return new Intent (operation, target, this.pages.origin (), consume);
    }

    private List<CoreEffect> execute (final Intent intent, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> ();
        final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
        final CurrentTrackTarget target = intent.target ();
        if (target == null || !target.equals (target (bank, target.trackIndex ())))
            return List.copyOf (effects);
        final CurrentTrackSnapshot track = bank.tracks ().get (target.trackIndex ());
        switch (intent.operation ())
        {
            case SELECT -> effects.add (new CurrentTrackActionEffect (target, CurrentTrackActionEffect.Action.SELECT));
            case DUPLICATE -> effects.add (new CurrentTrackActionEffect (target, CurrentTrackActionEffect.Action.DUPLICATE));
            case REMOVE -> effects.add (new CurrentTrackActionEffect (target, CurrentTrackActionEffect.Action.REMOVE));
            case ARM -> effects.addAll (this.arms.get (target.trackIndex ()).update (target, track.track ().recordArmed (), snapshot.monotonicTimeNanos (), true, (key, value) -> new SetCurrentTrackBooleanEffect (key, SetCurrentTrackBooleanEffect.Property.RECORD_ARMED, value.booleanValue ())));
            case MONITOR -> effects.addAll (this.updateMonitor (target, track, snapshot, true));
            case GROUP_TOGGLE ->
            {
                if (isGroup (track))
                    effects.addAll (this.groups.get (target.trackIndex ()).update (target, track.groupExpanded (), snapshot.monotonicTimeNanos (), true, (key, value) -> new SetCurrentTrackBooleanEffect (key, SetCurrentTrackBooleanEffect.Property.GROUP_EXPANDED, value.booleanValue ())));
            }
            case ENTER ->
            {
                if (isGroup (track) && track.track ().selected () && target.channelId ().equals (bank.cursorChannelId ()))
                {
                    effects.add (new SetCurrentTrackBooleanEffect (target, SetCurrentTrackBooleanEffect.Property.GROUP_EXPANDED, true));
                    effects.add (new CurrentTrackActionEffect (target, CurrentTrackActionEffect.Action.ENTER_SELECTED_GROUP));
                }
            }
            case DEVICE ->
            {
                if (track.track ().selected () && !isGroup (track) && this.pages.matches (intent.pageOrigin ()))
                    this.pages.select (intent.pageOrigin (), this.pages.resolve ("DEVICE_PARAMS"));
            }
            case NONE -> { }
        }
        return List.copyOf (effects);
    }

    private List<CoreEffect> advanceToggles (final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> ();
        final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
        for (int index = 0; index < 8; index++)
        {
            final CurrentTrackTarget target = target (bank, index);
            if (target == null)
            {
                this.arms.get (index).clear ();
                this.groups.get (index).clear ();
                this.monitors.get (index).clear ();
                continue;
            }
            final CurrentTrackSnapshot track = bank.tracks ().get (index);
            effects.addAll (this.arms.get (index).update (target, track.track ().recordArmed (), snapshot.monotonicTimeNanos (), false, (key, value) -> new SetCurrentTrackBooleanEffect (key, SetCurrentTrackBooleanEffect.Property.RECORD_ARMED, value.booleanValue ())));
            if (isGroup (track))
                effects.addAll (this.groups.get (index).update (target, track.groupExpanded (), snapshot.monotonicTimeNanos (), false, (key, value) -> new SetCurrentTrackBooleanEffect (key, SetCurrentTrackBooleanEffect.Property.GROUP_EXPANDED, value.booleanValue ())));
            else
                this.groups.get (index).clear ();
            effects.addAll (this.updateMonitor (target, track, snapshot, false));
        }
        return List.copyOf (effects);
    }

    /** Leaves automatic mode on the first toggle, matching the Track Details Monitor switch. */
    private List<CoreEffect> updateMonitor (final CurrentTrackTarget target, final CurrentTrackSnapshot track, final ControllerSnapshot snapshot, final boolean pressed)
    {
        return this.monitors.get (target.trackIndex ()).update (target, track.monitoring (), snapshot.monotonicTimeNanos (), pressed, (key, value) -> new SetCurrentTrackMonitorEffect (key, value.booleanValue () ? TrackMonitorMode.ON : TrackMonitorMode.OFF));
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
        final PageVisuals visuals = TrackFooterRenderer.render (TrackFooterProjection.currentBank (bank));
        if (!snapshot.pressedControls ().contains (SHIFT))
            return new ViewOutput (visuals.lights (), Map.of (), visuals.display ());
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> (visuals.lights ());
        for (int index = 0; index < bank.tracks ().size (); index++)
        {
            final CurrentTrackSnapshot track = bank.tracks ().get (index);
            if (track.track ().activated () && canMonitor (track))
                lights.put (BUTTONS.get (index), track.monitoring () ? MONITORING : NOT_MONITORING);
        }
        return new ViewOutput (lights, Map.of (), visuals.display ());
    }


    private static CurrentTrackTarget target (final CurrentTrackBankSnapshot bank, final int index)
    {
        if (index < 0 || index >= bank.tracks ().size () || !bank.tracks ().get (index).track ().exists ())
            return null;
        return new CurrentTrackTarget (bank.generation (), bank.bankId (), index, bank.tracks ().get (index).track ().channelId ());
    }

    private static boolean isGroup (final CurrentTrackSnapshot track)
    {
        return track.track ().type () == SessionTrackType.GROUP || track.track ().type () == SessionTrackType.GROUP_OPEN;
    }

    /** Only tracks with their own input monitor; Shift keeps its group and plain meanings elsewhere. */
    private static boolean canMonitor (final CurrentTrackSnapshot track)
    {
        return switch (track.track ().type ())
        {
            case AUDIO, INSTRUMENT, HYBRID -> true;
            default -> false;
        };
    }

    private static List<AuthoritativeBooleanToggle<CurrentTrackTarget>> lanes ()
    {
        return java.util.stream.IntStream.range (0, 8).mapToObj (ignored -> new AuthoritativeBooleanToggle<CurrentTrackTarget> ()).toList ();
    }

    private enum Operation { NONE, SELECT, DUPLICATE, REMOVE, ARM, MONITOR, GROUP_TOGGLE, ENTER, DEVICE }
    private record Intent (Operation operation, CurrentTrackTarget target, PageNavigation.Origin pageOrigin, ControlId consume) { }
}
