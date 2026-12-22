// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Retained Mix-button entry, momentary return, and VU preference policy. */
public final class TrackMixControlView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("TRACK");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final Set<String> GLOBAL_MODES = Set.of ("VOLUME", "PAN", "CROSSFADER", "SEND1", "SEND2", "SEND3", "SEND4", "SEND5", "SEND6", "SEND7", "SEND8");
    private static final Set<String> OTHER_LIT_MODES = Set.of ("TRACK", "TRACK_DETAILS", "REC_ARM");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.MIX_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.MIX_BUTTON, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON, Set.of (
        new ControllerActionIntent (ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)),
        new ControllerActionIntent (ControllerActionId.SET_CONTROLLER_PREFERENCE, Set.of (ControllerStateScope.CONTROLLER_SETTINGS)))));
    private final AuthoritativeBooleanToggle<String> vuToggle = new AuthoritativeBooleanToggle<> ();
    private final ButtonPresses presses = new ButtonPresses ();
    private final PageNavigation navigation;

    public TrackMixControlView (final PageNavigation navigation) { this.navigation = java.util.Objects.requireNonNull (navigation, "navigation"); }

    @Override public String id () { return "track-mix-control"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CONTROLLER_SETTINGS, BridgeSubscription.CURRENT_TRACK_BANK); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.vuToggle.pending ()); }
    @Override public void deactivate () { this.presses.clear (); this.vuToggle.clear (); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (!BUTTON.equals (control)) return ControllerView.super.inputTarget (control, kind, snapshot);
        if (!snapshot.bridge ().controllerSettings ().available ()) return null;
        final var bank = snapshot.bridge ().currentTrackBank ();
        final String first = bank.tracks ().isEmpty () ? "" : bank.tracks ().getFirst ().track ().channelId ();
        return new InputTarget.Composite (List.of (
            new InputTarget.Context (control, "current-track-bank", bank.bankId (), bank.generation ()),
            new InputTarget.Context (control, "first-track", first, bank.generation ())));
    }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        this.presses.cancel (control);
        return List.of ();
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        // The variant and every target are fixed here; a later modifier or selection cannot retarget them.
        if (snapshot.pressedControls ().contains (SHIFT))
            return this.presses.begin (BUTTON, binding.intent (ControllerActionId.SET_CONTROLLER_PREFERENCE), new ButtonPresses.Press ().then (latest -> this.updateVu (latest, true)));
        return this.presses.begin (BUTTON, binding.intent (ControllerActionId.SWITCH_PARAMETER_CONTEXT), new PagePress (snapshot));
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.updateVu (snapshot, false));
        effects.addAll (this.presses.handle (event, snapshot));
        return List.copyOf (effects);
    }

    private List<CoreEffect> updateVu (final ControllerSnapshot snapshot, final boolean pressed)
    {
        final var settings = snapshot.bridge ().controllerSettings ();
        if (!settings.available ()) { this.vuToggle.clear (); return List.of (); }
        return this.vuToggle.update ("controller", settings.vuMetersEnabled (), snapshot.monotonicTimeNanos (), pressed,
            (target, enabled) -> new SetControllerBooleanSettingEffect (SetControllerBooleanSettingEffect.Setting.VU_METERS, enabled.booleanValue ()));
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final String mode = this.navigation.legacyAlias ();
        final int brightness = mode.isEmpty () ? 0 : GLOBAL_MODES.contains (mode) || OTHER_LIT_MODES.contains (mode) ? 255 : 60;
        return new ViewOutput (Map.of (BUTTON, new RgbColor (brightness, brightness, brightness)), Map.of ());
    }

    private static CurrentTrackTarget firstUnselectedTrack (final ControllerSnapshot snapshot)
    {
        final var bank = snapshot.bridge ().currentTrackBank ();
        if (bank.tracks ().isEmpty () || bank.tracks ().stream ().anyMatch (track -> track.track ().selected ())) return null;
        final var first = bank.tracks ().getFirst ().track ();
        return first.exists () ? new CurrentTrackTarget (bank.generation (), bank.bankId (), 0, first.channelId ()) : null;
    }

    /** Enters the page on press. Releasing a long press returns to the captured page, even after an intervening one. */
    private final class PagePress extends ButtonPresses.Press
    {
        private final ControllerPageRef previous;
        private boolean entered;

        private PagePress (final ControllerSnapshot snapshot)
        {
            final PageNavigation navigation = TrackMixControlView.this.navigation;
            final String visible = navigation.legacyAlias ();
            final PageNavigation.Origin origin = navigation.origin ();
            final String destination = "TRACK".equals (visible) ? snapshot.bridge ().controllerSettings ().globalMixMode () : "TRACK";
            final CurrentTrackTarget firstTrack = firstUnselectedTrack (snapshot);
            this.previous = !"TRACK".equals (visible) && !GLOBAL_MODES.contains (visible) ? navigation.state ().selected () : ControllerPageRef.none ();
            this.then (latest -> {
                this.entered = !destination.isBlank () && navigation.select (origin, navigation.resolve (destination));
                return !this.entered || firstTrack == null ? List.of () : List.of (new CurrentTrackActionEffect (firstTrack, CurrentTrackActionEffect.Action.SELECT));
            });
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            if (this.longSeen () && this.previous.isPresent ()) this.then (latest -> {
                if (this.entered) TrackMixControlView.this.navigation.select (this.previous);
                return List.of ();
            });
            return List.of ();
        }
    }
}
