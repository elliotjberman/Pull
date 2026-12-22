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

/** Accent toggle and temporary-page gesture, with observed configuration feedback. */
public final class AccentControlView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("ACCENT");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.ACCENT_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.ACCENT_BUTTON, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON,
        ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
    private final AuthoritativeBooleanToggle<String> enabled = new AuthoritativeBooleanToggle<> ();
    private final ButtonPresses presses = new ButtonPresses ();
    private final ControllerPageTransitions pages;

    AccentControlView (final ControllerPageTransitions pages) { this.pages = java.util.Objects.requireNonNull (pages, "pages"); }

    @Override public String id () { return "accent-control"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CONTROLLER_SETTINGS); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.enabled.pending ()); }
    @Override public void deactivate () { this.presses.clear (); this.enabled.clear (); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return snapshot.bridge ().controllerSettings ().available () ? ControllerView.super.inputTarget (control, kind, snapshot) : null;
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

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.toggle (snapshot, false));
        effects.addAll (this.presses.handle (event, snapshot));
        return List.copyOf (effects);
    }

    private List<CoreEffect> toggle (final ControllerSnapshot snapshot, final boolean press)
    {
        final var settings = snapshot.bridge ().controllerSettings ();
        if (!settings.available ()) { this.enabled.clear (); return List.of (); }
        return this.enabled.update ("accent", settings.accentEnabled (), snapshot.monotonicTimeNanos (), press,
            (ignored, value) -> new SetControllerBooleanSettingEffect (SetControllerBooleanSettingEffect.Setting.ACCENT_ENABLED, value.booleanValue ()));
    }

    @Override public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var settings = snapshot.bridge ().controllerSettings ();
        final int brightness = !settings.available () ? 0 : settings.accentEnabled () ? 255 : 60;
        return new ViewOutput (Map.of (BUTTON, new RgbColor (brightness, brightness, brightness)), Map.of ());
    }

    /** A tap toggles accent; holding shows the Accent page until release. */
    private final class Press extends ControllerPageTransitions.PagePress
    {
        private final PageNavigation.Origin origin = AccentControlView.this.pages.origin ();
        private Press () { super (AccentControlView.this.pages, null); }

        @Override
        List<CoreEffect> onLong (final ControllerSnapshot snapshot)
        {
            this.open (AccentControlView.this.pages.temporary (this.origin, "ACCENT"));
            return List.of ();
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            if (this.longSeen ()) this.close ();
            else this.then (latest -> AccentControlView.this.toggle (latest, true));
            return List.of ();
        }
    }
}
