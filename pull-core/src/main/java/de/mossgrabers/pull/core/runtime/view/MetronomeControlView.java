// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControllerActionBinding;
import de.mossgrabers.pull.core.api.ControllerActionId;
import de.mossgrabers.pull.core.api.ControllerStateScope;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.CoreExecutionRequirements;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SetProjectTransportStateEffect;
import de.mossgrabers.pull.core.api.effect.SetTransportSettingEffect;
import de.mossgrabers.pull.core.api.effect.TransportSetting;
import de.mossgrabers.pull.core.api.effect.TransportState;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.InputTarget;
import de.mossgrabers.pull.core.view.ResolvedControllerAction;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewOutput;
import de.mossgrabers.pull.core.view.ViewProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Global metronome button, including the legacy consumed-release page latch. */
public final class MetronomeControlView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("METRONOME");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.METRONOME_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.METRONOME_BUTTON, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private final AuthoritativeBooleanToggle<String> metronome;
    private final AuthoritativeBooleanToggle<String> ticks = new AuthoritativeBooleanToggle<> ();
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON,
        ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
    private final ButtonPresses presses = new ButtonPresses ();
    private final ControllerPageTransitions pages;

    MetronomeControlView (final AuthoritativeBooleanToggle<String> metronome, final ControllerPageTransitions pages)
    {
        this.metronome = java.util.Objects.requireNonNull (metronome, "metronome");
        this.pages = java.util.Objects.requireNonNull (pages, "pages");
    }
    @Override public String id () { return "metronome-control"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public void deactivate () { this.presses.clear (); this.ticks.clear (); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return BUTTON.equals (control) ? new InputTarget.Composite (List.of (new InputTarget.Context (control, "project", snapshot.bridge ().project ().projectIdentity (), 0), new InputTarget.Context (control, "transport-settings-project", snapshot.bridge ().transportSettings ().projectIdentity (), 0))) : ControllerView.super.inputTarget (control, kind, snapshot);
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
        return this.presses.begin (BUTTON, binding.intent (), new Press ());
    }

    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT, BridgeSubscription.TRANSPORT_SETTINGS); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.metronome.pending () || this.ticks.pending ()); }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.presses.handle (event, snapshot));
        effects.addAll (this.advanceToggles (snapshot, false, false));
        return List.copyOf (effects);
    }

    private List<CoreEffect> advanceToggles (final ControllerSnapshot snapshot, final boolean toggle, final boolean toggleTicks)
    {
        final List<CoreEffect> effects = new ArrayList<> ();
        final var project = snapshot.bridge ().project ();
        final var transport = snapshot.bridge ().transport ();
        if (project.available () && !project.commandPending () && transport.available ())
            effects.addAll (this.metronome.update (project.projectIdentity (), transport.metronomeEnabled (), snapshot.monotonicTimeNanos (), toggle, (identity, enabled) -> new SetProjectTransportStateEffect (identity, identity, TransportState.METRONOME, enabled.booleanValue ())));
        else this.metronome.clear ();
        final var settings = snapshot.bridge ().transportSettings ();
        if (settings.available ())
            effects.addAll (this.ticks.update (settings.projectIdentity (), settings.tickPlaybackEnabled (), snapshot.monotonicTimeNanos (), toggleTicks, (identity, enabled) -> new SetTransportSettingEffect (identity, TransportSetting.TICK_PLAYBACK, enabled.booleanValue ())));
        else this.ticks.clear ();
        return List.copyOf (effects);
    }

    /** Holding opens the page and leaves it open; a later tap closes it. */
    private final class Press extends ControllerPageTransitions.PagePress
    {
        private boolean opened;
        private Press () { super (MetronomeControlView.this.pages, null); }

        @Override
        List<CoreEffect> onLong (final ControllerSnapshot snapshot)
        {
            if (snapshot.pressedControls ().contains (SHIFT)) return List.of ();
            this.opened = true;
            this.open (MetronomeControlView.this.pages.temporary (MetronomeControlView.this.pages.origin (), "TRANSPORT"));
            return List.of ();
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            final ControllerPageTransitions pages = MetronomeControlView.this.pages;
            if (this.opened) return List.of ();
            if (snapshot.pressedControls ().contains (SHIFT))
            {
                final String project = snapshot.bridge ().transportSettings ().projectIdentity ();
                this.then (latest -> MetronomeControlView.this.advanceToggles (latest, false, project.equals (latest.bridge ().transportSettings ().projectIdentity ())));
            }
            else if ("TRANSPORT".equals (pages.visibleAlias ())) this.open (pages.restore (pages.origin ()));
            else
            {
                final String project = snapshot.bridge ().project ().projectIdentity ();
                this.then (latest -> MetronomeControlView.this.advanceToggles (latest, project.equals (latest.bridge ().project ().projectIdentity ()), false));
            }
            return List.of ();
        }
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var state = snapshot.bridge ().transport ();
        final int value = !state.available () ? 0 : state.metronomeEnabled () ? 255 : 60;
        return new ViewOutput (Map.of (BUTTON, new RgbColor (value, value, value)), Map.of ());
    }
}
