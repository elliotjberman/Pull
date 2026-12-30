// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot.Layer;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.DisplayIcon;
import de.mossgrabers.pull.core.ui.component.TextContent;
import de.mossgrabers.pull.core.ui.page.TrackFooterPresentation;
import de.mossgrabers.pull.core.ui.page.TrackFooterRenderer;
import de.mossgrabers.pull.core.view.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Eight layers or drum pads of the selected device on the lower keys. A key selects its layer; the key of
 * the selected layer opens the devices in it. Holding any key leaves the layers.
 */
final class LayerRowView implements ControllerView
{
    private static final List<ControlId> KEYS = IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button ("ROW1_" + index)).toList ();
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = KEYS.stream ().map (key -> new ControllerActionBinding (key, InputKind.BUTTON,
        ControllerActionId.NAVIGATE_SELECTED_TARGET, Set.of (ControllerStateScope.ACTIVE_PARAMETERS))).collect (Collectors.toUnmodifiableSet ());

    private final PageNavigation pages;
    private final ButtonPresses presses = new ButtonPresses ();

    LayerRowView (final PageNavigation pages) { this.pages = Objects.requireNonNull (pages, "pages"); }

    @Override public String id () { return "layer-row"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.DEVICE_LAYERS); }
    @Override public void deactivate () { this.presses.clear (); }
    @Override public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot) { return this.presses.handle (event, snapshot); }

    private static Layer layer (final int key, final ControllerSnapshot snapshot)
    {
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        return layers.layer (DevicePages.firstVisible (layers.selected ()) + key);
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return new InputTarget.Context (control, "layer", snapshot.bridge ().selectedDevice ().location () + layer (KEYS.indexOf (control), snapshot).id ());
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
        final int key = KEYS.indexOf (input.controlId ());
        final PageNavigation.Origin origin = this.pages.origin ();
        return this.presses.begin (input.controlId (), binding.intent (), new ButtonPresses.Press ()
        {
            @Override
            void onLong (final ControllerSnapshot held) { this.then (latest -> DevicePages.leaveLayers (LayerRowView.this.pages, origin, held.bridge ().selectedDevice ())); }

            @Override
            void onRelease (final ControllerSnapshot released)
            {
                final Layer layer = layer (key, released);
                if (!this.longSeen () && layer.exists ())
                    this.then (latest -> LayerRowView.this.open (layer, origin, released.bridge ().selectedDevice ().location ()));
            }
        });
    }

    private List<CoreEffect> open (final Layer layer, final PageNavigation.Origin origin, final DeviceLocation device)
    {
        if (!layer.selected ())
            return List.of (new DeviceEffect (device, new DeviceEffect.SelectLayer (layer.id ())));
        // Without a device in it Bitwig would go to the one around the layers.
        return layer.hasDevices () && this.pages.select (origin, DevicePages.LIST) ? List.of (new DeviceEffect (device, new DeviceEffect.EnterLayer (layer.id ()))) : List.of ();
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var visuals = TrackFooterRenderer.render (new TrackFooterPresentation (IntStream.range (0, 8).filter (key -> layer (key, snapshot).exists ()).mapToObj (key -> {
            final Layer layer = layer (key, snapshot);
            return new TrackFooterPresentation.Cell (key, TextContent.candidate (layer.name (), 128), DisplayIcon.MULTI_LAYER, layer.color (), layer.selected (), layer.activated (), false);
        }).toList ()));
        return new ViewOutput (visuals.lights (), Map.of (), visuals.display ());
    }
}
