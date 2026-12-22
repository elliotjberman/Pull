// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Master is a page over the selected composition; holding its button opens the Frame page. */
public final class MasterButtonView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("MASTERTRACK");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.MASTER_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.MASTER_BUTTON, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON,
        ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
    private final ButtonPresses presses = new ButtonPresses ();
    private final ControllerPageTransitions pages;
    private boolean returnOnRelease;

    MasterButtonView (final ControllerPageTransitions pages) { this.pages = java.util.Objects.requireNonNull (pages, "pages"); }

    @Override public String id () { return "master-button"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public void deactivate () { this.presses.clear (); this.returnOnRelease = false; }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        this.presses.cancel (control);
        return List.of ();
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        if (!this.browser ()) this.returnOnRelease = false;
        return this.presses.begin (BUTTON, binding.intent (), new Press ());
    }

    @Override public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot) { return this.presses.handle (event, snapshot); }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final String mode = this.pages.visibleAlias ();
        final int brightness = mode.isEmpty () ? 0 : Set.of ("MASTER", "MASTER_TEMP", "FRAME").contains (mode) ? 255 : 60;
        return new ViewOutput (Map.of (BUTTON, new RgbColor (brightness, brightness, brightness)), Map.of ());
    }

    private boolean browser () { return "BROWSER".equals (this.pages.visibleAlias ()); }

    /** A tap toggles Master; holding shows Frame until release. The browser leaves the page alone. */
    private final class Press extends ControllerPageTransitions.PagePress
    {
        private boolean returning = MasterButtonView.this.returnOnRelease;
        private Press () { super (MasterButtonView.this.pages, MasterButtonView.this.returnOnRelease ? MasterButtonView.this.pages.adopt ("FRAME") : null); }

        @Override
        List<CoreEffect> onLong (final ControllerSnapshot snapshot)
        {
            if (MasterButtonView.this.browser ()) return List.of ();
            this.returning = true;
            MasterButtonView.this.returnOnRelease = true;
            this.open (MasterButtonView.this.pages.temporary (MasterButtonView.this.pages.origin (), "FRAME"));
            return List.of ();
        }

        @Override
        List<CoreEffect> onRelease (final ControllerSnapshot snapshot)
        {
            final ControllerPageTransitions pages = MasterButtonView.this.pages;
            if (MasterButtonView.this.browser ()) return List.of ();
            if (this.returning) this.close ();
            else this.open ("MASTER".equals (pages.visibleAlias ()) ? pages.restore (pages.origin ()) : pages.select (pages.origin (), "MASTER"));
            return List.of ();
        }
    }
}
