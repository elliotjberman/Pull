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
import de.mossgrabers.pull.core.api.effect.ConsumeControllerButtonEffect;
import de.mossgrabers.pull.core.api.effect.ResetAutomationOverridesEffect;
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

/** Retained Automation button policy, independent of the page selected by its long press. */
public final class AutomationControlView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("AUTOMATION");
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final ControlId DELETE = PushControlIds.button ("DELETE");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.AUTOMATION_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.AUTOMATION_BUTTON, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.DELETE_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private final AutomationControlState state;
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON,
        ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
    private final ButtonPresses presses = new ButtonPresses ();
    private final ControllerPageTransitions pages;
    private boolean restoreOnRelease;

    AutomationControlView (final AutomationControlState state, final ControllerPageTransitions pages)
    {
        this.state = java.util.Objects.requireNonNull (state, "state");
        this.pages = java.util.Objects.requireNonNull (pages, "pages");
    }
    @Override public String id () { return "automation-control"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public void deactivate () { this.presses.clear (); this.restoreOnRelease = false; }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return BUTTON.equals (control) ? new InputTarget.Context (control, "automation-project", snapshot.bridge ().automation ().projectIdentity (), 0) : ControllerView.super.inputTarget (control, kind, snapshot);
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
        final boolean deleting = snapshot.pressedControls ().contains (DELETE);
        if (!deleting) this.restoreOnRelease = false;
        final Press press = new Press ();
        final var automation = snapshot.bridge ().automation ();
        if (deleting && automation.available ())
            press.then (latest -> automation.projectIdentity ().equals (latest.bridge ().automation ().projectIdentity ()) ? List.of (new ResetAutomationOverridesEffect (automation.projectIdentity ())) : List.of ());
        final var action = this.presses.begin (BUTTON, binding.intent (), press);
        // Delete's physical release can precede admission, so consume it at the original BEGIN.
        return deleting ? action.withImmediateConsumption (DELETE) : action;
    }

    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.AUTOMATION); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.state.pending ()); }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.presses.handle (event, snapshot));
        effects.addAll (this.state.advance (snapshot));
        return List.copyOf (effects);
    }

    /** Holding shows the page until release. Releasing with Delete keeps it, and the next Delete press takes it over. */
    private final class Press extends ControllerPageTransitions.PagePress
    {
        private boolean returning = AutomationControlView.this.restoreOnRelease;
        private Press () { super (AutomationControlView.this.pages, AutomationControlView.this.restoreOnRelease ? AutomationControlView.this.pages.adopt ("AUTOMATION") : null); }

        @Override
        List<CoreEffect> onLong (final ControllerSnapshot snapshot)
        {
            if (snapshot.pressedControls ().contains (DELETE)) return List.of (new ConsumeControllerButtonEffect (DELETE));
            this.returning = true;
            AutomationControlView.this.restoreOnRelease = true;
            this.open (AutomationControlView.this.pages.temporary (AutomationControlView.this.pages.origin (), "AUTOMATION"));
            return List.of ();
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            if (snapshot.pressedControls ().contains (DELETE)) return List.of (new ConsumeControllerButtonEffect (DELETE));
            final var automation = snapshot.bridge ().automation ();
            if (this.returning) this.close ();
            else if (automation.available ()) this.then (latest -> {
                if (!automation.projectIdentity ().equals (latest.bridge ().automation ().projectIdentity ())) return List.of ();
                AutomationControlView.this.state.toggle (latest);
                return AutomationControlView.this.state.advance (latest);
            });
            return List.of ();
        }
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var automation = snapshot.bridge ().automation ();
        final RgbColor color = !automation.available () ? new RgbColor (0, 0, 0) : !automation.writingEnabled () ? new RgbColor (30, 30, 30) : snapshot.pressedControls ().contains (SHIFT) ? new RgbColor (89, 29, 0) : new RgbColor (255, 0, 0);
        return new ViewOutput (Map.of (BUTTON, color), Map.of ());
    }
}
