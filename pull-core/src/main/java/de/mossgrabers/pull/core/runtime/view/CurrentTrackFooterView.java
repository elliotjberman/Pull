// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.ui.page.TrackFooterRenderer;
import de.mossgrabers.pull.core.ui.page.PageVisuals;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The track row: select, enter groups, shortcuts and host-read lights. Held Shift shows and toggles monitoring. */
public final class CurrentTrackFooterView implements ControllerView
{
    private static final ControlId DUPLICATE = PushControlIds.button ("DUPLICATE");
    private static final ControlId DELETE = PushControlIds.button ("DELETE");
    private static final ControlId RECORD = PushControlIds.button ("RECORD");
    private static final ControlId SELECT = PushControlIds.button ("SELECT");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final RgbColor MONITORING = new RgbColor (0, 255, 0);
    private static final RgbColor NOT_MONITORING = new RgbColor (0, 64, 0);
    private static final List<ControlId> BUTTONS = java.util.stream.IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button ("ROW1_" + index)).toList ();
    private static final Set<ControllerActionBinding> ACTIONS = BUTTONS.stream ().map (button -> new ControllerActionBinding (button, InputKind.BUTTON, ControllerActionId.NAVIGATE_SELECTED_TARGET, Set.of (ControllerStateScope.ACTIVE_PARAMETERS))).collect (java.util.stream.Collectors.toUnmodifiableSet ());
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private final ButtonPresses presses = new ButtonPresses ();
    private final TrackToggles toggles;
    private final PageNavigation pages;

    CurrentTrackFooterView (final PageNavigation pages, final TrackToggles toggles)
    {
        this.toggles = java.util.Objects.requireNonNull (toggles, "toggles");
        this.pages = java.util.Objects.requireNonNull (pages, "pages");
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
    public List<Shortcut> shortcuts ()
    {
        return List.of (
            onTrack (DUPLICATE, (track, snapshot) -> List.of (new TrackEffect (track.channelId (), TrackEffect.Action.DUPLICATE))).changingParameters (),
            onTrack (DELETE, (track, snapshot) -> List.of (new TrackEffect (track.channelId (), TrackEffect.Action.REMOVE))).changingParameters (),
            onTrack (RECORD, (track, snapshot) -> this.toggles.press (track.channelId (), Property.RECORD_ARMED, snapshot)),
            onTrack (SHIFT, this::shifted).changingParameters (),
            // Selecting several tracks is not supported; do nothing rather than select one.
            onTrack (SELECT, (track, snapshot) -> List.of ()));
    }

    /** Monitoring, or folding the selected group; tracks with neither keep their plain press. */
    private List<CoreEffect> shifted (final TrackSnapshot track, final ControllerSnapshot snapshot)
    {
        return canMonitor (track) ? this.toggles.press (track.channelId (), Property.MONITORING, snapshot) :
            track.selected () && track.group () ? this.toggles.press (track.channelId (), Property.GROUP_EXPANDED, snapshot) :
            this.execute (plain (track), track.channelId (), this.pages.origin (), snapshot);
    }

    private static Operation plain (final TrackSnapshot track)
    {
        return !track.selected () ? Operation.SELECT : track.group () ? Operation.ENTER : Operation.DEVICE;
    }

    private static Shortcut onTrack (final ControlId held, final java.util.function.BiFunction<TrackSnapshot, ControllerSnapshot, List<CoreEffect>> action)
    {
        return new Shortcut (Set.of (held), InputKind.BUTTON, Set.copyOf (BUTTONS), (button, snapshot) -> {
            final TrackSnapshot track = track (BUTTONS.indexOf (button), snapshot);
            return track.exists () ? action.apply (track, snapshot) : List.of ();
        });
    }

    private static TrackSnapshot track (final int index, final ControllerSnapshot snapshot)
    {
        final List<TrackSnapshot> tracks = snapshot.bridge ().currentTrackBank ().tracks ();
        return index < tracks.size () ? tracks.get (index) : TrackSnapshot.empty ();
    }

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
    public void deactivate ()
    {
        this.presses.clear ();
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        return this.presses.begin (input.controlId (), binding.intent (), new TrackPress (BUTTONS.indexOf (input.controlId ())));
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        return this.presses.handle (event, snapshot);
    }

    /** Holding goes to the parent group; releasing selects the track, or acts on the one already selected. */
    private final class TrackPress extends ButtonPresses.Press
    {
        private final int index;
        private TrackPress (final int index) { this.index = index; }

        @Override
        void onLong (final ControllerSnapshot snapshot)
        {
            final String cursor = snapshot.bridge ().currentTrackBank ().cursorChannelId ();
            this.then (latest -> {
                final CurrentTrackBankSnapshot bank = latest.bridge ().currentTrackBank ();
                return bank.parentAvailable () && bank.cursorChannelId ().equals (cursor) ? List.of (new NavigateTrackParentEffect (cursor)) : List.of ();
            });
        }

        @Override
        void onRelease (final ControllerSnapshot snapshot)
        {
            if (this.longSeen ()) return;
            final TrackSnapshot track = track (this.index, snapshot);
            final PageNavigation.Origin origin = CurrentTrackFooterView.this.pages.origin ();
            this.then (latest -> CurrentTrackFooterView.this.execute (plain (track), track.channelId (), origin, latest));
        }
    }

    private List<CoreEffect> execute (final Operation operation, final String channelId, final PageNavigation.Origin origin, final ControllerSnapshot snapshot)
    {
        final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
        final int index = bank.indexOf (channelId);
        if (index < 0)
            return List.of ();
        final TrackSnapshot track = bank.tracks ().get (index);
        return switch (operation)
        {
            case SELECT -> List.of (new TrackEffect (channelId, TrackEffect.Action.SELECT));
            case ENTER -> track.group () && track.selected () && channelId.equals (bank.cursorChannelId ()) ? List.of (
                new TrackEffect (channelId, new TrackEffect.Switch (Property.GROUP_EXPANDED, true)),
                new TrackEffect (channelId, TrackEffect.Action.ENTER_GROUP)) : List.of ();
            case DEVICE ->
            {
                if (track.selected () && !track.group () && this.pages.matches (origin))
                    this.pages.select (origin, this.pages.resolve ("DEVICE_PARAMS"));
                yield List.of ();
            }
        };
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
            final TrackSnapshot track = bank.tracks ().get (index);
            if (track.activated () && canMonitor (track))
                lights.put (BUTTONS.get (index), track.monitoring () ? MONITORING : NOT_MONITORING);
        }
        return new ViewOutput (lights, Map.of (), visuals.display ());
    }


    /** Only tracks with their own input monitor; Shift keeps its group and plain meanings elsewhere. */
    private static boolean canMonitor (final TrackSnapshot track)
    {
        return switch (track.type ())
        {
            case AUDIO, INSTRUMENT, HYBRID -> true;
            default -> false;
        };
    }

    private enum Operation { SELECT, ENTER, DEVICE }
}
