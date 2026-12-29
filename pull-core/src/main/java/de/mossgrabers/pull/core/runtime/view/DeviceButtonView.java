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
import java.util.Objects;
import java.util.Set;

/** The Device button opens the Device page that was open last. Pressed on one of them it goes up, ending at the device list. */
final class DeviceButtonView implements ControllerView
{
    private static final ControlId BUTTON = PushControlIds.button ("DEVICE");
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.DEVICE_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.DEVICE_BUTTON, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = Set.of (new ControllerActionBinding (BUTTON, InputKind.BUTTON,
        ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)));

    private final ButtonPresses presses = new ButtonPresses ();
    private final PageNavigation pages;

    DeviceButtonView (final PageNavigation pages) { this.pages = Objects.requireNonNull (pages, "pages"); }

    @Override public String id () { return "device-button"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public void deactivate () { this.presses.clear (); }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final ControllerPageRef visible = this.pages.visible ();
        final boolean open = DevicePages.contains (visible);
        final ControllerPageRef destination = !open ? DevicePages.latest (this.pages) : visible.equals (DevicePages.CHAINS) ? DevicePages.BANKS : DevicePages.LIST;
        return this.presses.begin (BUTTON, binding.intent (), new MomentaryPagePress (this.pages, destination, open ? ControllerPageRef.none () : this.pages.state ().selected (), List.of ()));
    }

    @Override public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot) { return this.presses.handle (event, snapshot); }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        this.presses.cancel (control);
        return List.of ();
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final int brightness = DevicePages.contains (this.pages.visible ()) ? 255 : 60;
        return new ViewOutput (Map.of (BUTTON, new RgbColor (brightness, brightness, brightness)), Map.of ());
    }
}
