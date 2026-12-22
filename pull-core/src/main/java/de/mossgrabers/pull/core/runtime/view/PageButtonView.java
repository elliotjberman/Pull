// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** A button that opens its page over the current one, and returns when pressed again. */
public final class PageButtonView implements ControllerView
{
    private final String page;
    private final Set<String> litPages;
    private final ControlId button;
    private final ViewProfile profile;
    private final Set<ControllerActionBinding> actions;
    private final PageNavigation navigation;

    /** The button and its page share a name; the light also stays on for the other lit pages. */
    public PageButtonView (final SurfaceArea area, final String page, final Set<String> litPages, final PageNavigation navigation)
    {
        this.page = Objects.requireNonNull (page, "page");
        this.litPages = Set.copyOf (litPages);
        this.button = PushControlIds.button (page);
        this.profile = ViewProfile.fixed ("default", Set.of (
            new SurfaceClaim (area, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (area, SurfaceClaim.Kind.OUTPUT)), Set.of ());
        this.actions = Set.of (new ControllerActionBinding (this.button, InputKind.BUTTON,
            ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));
        this.navigation = Objects.requireNonNull (navigation, "navigation");
    }

    @Override public String id () { return this.page.toLowerCase (Locale.ROOT) + "-control"; }
    @Override public ViewProfile profile () { return this.profile; }
    @Override public Set<ControllerActionBinding> actionBindings () { return this.actions; }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final PageNavigation.Origin origin = this.navigation.origin ();
        final ControllerPageRef target = this.navigation.resolve (this.page);
        final boolean restore = this.navigation.visible ().equals (target);
        return ResolvedControllerAction.of (binding.intent (), () -> {
            if (restore) this.navigation.restore (origin);
            else this.navigation.temporary (origin, target);
            return List.of ();
        });
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final int brightness = this.litPages.contains (this.navigation.legacyAlias ()) ? 255 : 60;
        return new ViewOutput (Map.of (this.button, new RgbColor (brightness, brightness, brightness)), Map.of ());
    }
}
