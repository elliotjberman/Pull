// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import de.mossgrabers.pull.core.view.*;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The devices beside the selected one, on the upper keys above its knobs. A key selects its device; the
 * key of the selected device opens its layers, or its parameter pages when it has none.
 */
final class DeviceListView implements ControllerView
{
    static final String NO_DEVICE = "Please select a device or press 'Add Device'...";
    private static final List<ControlId> KEYS = IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button ("ROW2_" + index)).toList ();
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = KEYS.stream ().map (key -> new ControllerActionBinding (key, InputKind.BUTTON,
        ControllerActionId.NAVIGATE_SELECTED_TARGET, Set.of (ControllerStateScope.ACTIVE_PARAMETERS))).collect (Collectors.toUnmodifiableSet ());

    private final PageNavigation pages;
    private final AutomationOverrides overrides;

    DeviceListView (final PageNavigation pages, final AutomationOverrides overrides)
    {
        this.pages = Objects.requireNonNull (pages, "pages");
        this.overrides = Objects.requireNonNull (overrides, "overrides");
    }

    @Override public String id () { return "device-list"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.SELECTED_TRACK, BridgeSubscription.PARAMETERS, BridgeSubscription.ENCODER_CONFIGURATION);
    }

    @Override
    public List<Shortcut> shortcuts () { return List.of (onDevice ("DUPLICATE", Action.DUPLICATE), onDevice ("DELETE", Action.REMOVE)); }

    private static Shortcut onDevice (final String held, final Action action)
    {
        return new Shortcut (Set.of (PushControlIds.button (held)), InputKind.BUTTON, Set.copyOf (KEYS), (key, snapshot) -> {
            final DeviceLocation device = device (key, snapshot);
            return device == null ? List.of () : List.of (new DeviceEffect (device, action));
        }).changingParameters ();
    }

    /** The device under a key, or null. Works without a selected device too: Bitwig has none after deleting it. */
    private static DeviceLocation device (final ControlId key, final ControllerSnapshot snapshot)
    {
        final DeviceLocation selected = snapshot.bridge ().selectedDevice ().location ();
        final int index = DevicePages.firstVisible (selected.index ()) + KEYS.indexOf (key);
        return index < selected.chain ().size () ? selected.sibling (index) : null;
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        final DeviceLocation device = device (control, snapshot);
        return device == null ? null : new InputTarget.Context (control, "device", device.toString ());
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final DeviceLocation device = device (input.controlId (), snapshot);
        final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
        final PageNavigation.Origin origin = this.pages.origin ();
        return ResolvedControllerAction.of (binding.intent (), () -> {
            if (device == null)
                return List.of ();
            if (!device.equals (selected.location ()))
                return List.of (new DeviceEffect (device, Action.SELECT));
            this.pages.select (origin, selected.hasLayers () ? DevicePages.latestLayers (this.pages) : DevicePages.BANKS);
            return selected.hasLayers () ? List.of (new DeviceEffect (device, Action.SELECT_ANY_LAYER)) : List.of ();
        });
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final DeviceLocation selected = snapshot.bridge ().selectedDevice ().location ();
        final int first = DevicePages.firstVisible (selected.index ());
        final var visuals = DevicePageRenderer.selectedDevice (DevicePageRenderer.row (index -> new ChoiceCell (
            first + index < selected.chain ().size () ? selected.chain ().get (first + index) : "", true, first + index == selected.index ())),
            List.of (), MixerPageProjections.device (snapshot, this.overrides), message (snapshot));
        return new ViewOutput (visuals.lights (), java.util.Map.of (), visuals.display ());
    }

    static String message (final ControllerSnapshot snapshot)
    {
        final DeviceLocation device = snapshot.bridge ().selectedDevice ().location ();
        return device.trackId ().isEmpty () || !device.chain ().isEmpty () ? "" : NO_DEVICE;
    }
}
