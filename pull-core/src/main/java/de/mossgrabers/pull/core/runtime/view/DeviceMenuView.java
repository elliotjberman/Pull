// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.EnterChain;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Property;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectPage;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Switch;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import de.mossgrabers.pull.core.view.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The selected device: its menu on the upper keys, and its parameter pages or its chains on the lower ones. */
final class DeviceMenuView implements ControllerView
{
    private static final List<String> LABELS = List.of ("On", "Parameters", "Expanded", "Chains", "Banks", "Pin Device", "Window", "Up");
    private static final List<ControlId> UPPER = keys ("ROW2_");
    private static final List<ControlId> LOWER = keys ("ROW1_");
    private static final Map<ControlId, Property> SWITCHES = Map.of (UPPER.get (0), Property.ENABLED, UPPER.get (1), Property.PARAMETERS_VISIBLE,
        UPPER.get (2), Property.EXPANDED, UPPER.get (5), Property.PINNED, UPPER.get (6), Property.WINDOW_OPEN);
    private static final ControlId CHAINS = UPPER.get (3);
    private static final ControlId BANKS = UPPER.get (4);
    private static final ControlId UP = UPPER.get (7);
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = Stream.concat (Stream.of (CHAINS, BANKS, UP), LOWER.stream ())
        .map (key -> new ControllerActionBinding (key, InputKind.BUTTON, ControllerActionId.SELECT_PARAMETER_PAGE, Set.of (ControllerStateScope.ACTIVE_PARAMETERS)))
        .collect (Collectors.toUnmodifiableSet ());

    private final boolean chains;
    private final PageNavigation pages;
    private final AutomationOverrides overrides;
    private final Toggles<DeviceSwitch> toggles = new Toggles<> ()
    {
        @Override
        Optional<Boolean> observed (final DeviceSwitch target, final ControllerSnapshot snapshot)
        {
            final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
            return selected.location ().equals (target.device ()) ? Optional.of (Boolean.valueOf (selected.on ().contains (target.property ()))) : Optional.empty ();
        }

        @Override
        CoreEffect change (final DeviceSwitch target, final boolean on) { return new DeviceEffect (target.device (), new Switch (target.property (), on)); }
    };

    private DeviceMenuView (final boolean chains, final PageNavigation pages, final AutomationOverrides overrides)
    {
        this.chains = chains;
        this.pages = Objects.requireNonNull (pages, "pages");
        this.overrides = Objects.requireNonNull (overrides, "overrides");
    }

    static DeviceMenuView banks (final PageNavigation pages, final AutomationOverrides overrides) { return new DeviceMenuView (false, pages, overrides); }
    static DeviceMenuView chains (final PageNavigation pages, final AutomationOverrides overrides) { return new DeviceMenuView (true, pages, overrides); }

    @Override public String id () { return this.chains ? "device-chains" : "device-banks"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.toggles.pending ()); }
    @Override public void deactivate () { this.toggles.clear (); }
    @Override public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.SELECTED_TRACK, BridgeSubscription.PARAMETERS, BridgeSubscription.ENCODER_CONFIGURATION);
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (CHAINS.equals (control) || BANKS.equals (control) || UP.equals (control))
            return ControllerView.super.inputTarget (control, kind, snapshot);
        final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
        return selected.exists () ? new InputTarget.Context (control, "device", selected.location ().toString ()) : null;
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.toggles.advance (snapshot));
        final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
        if (event instanceof final ControllerInputEvent input && input.kind () == InputKind.BUTTON && input.phase () == InputPhase.BEGIN && SWITCHES.containsKey (input.controlId ()) && selected.exists ())
            effects.addAll (this.toggles.press (new DeviceSwitch (selected.location (), SWITCHES.get (input.controlId ())), snapshot));
        return effects;
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
        final PageNavigation.Origin origin = this.pages.origin ();
        final int lower = LOWER.indexOf (input.controlId ());
        return ResolvedControllerAction.of (binding.intent (), () -> lower < 0 ? this.navigate (input.controlId (), selected, origin) :
            this.chains ? this.enterChain (lower, selected, origin) : selectPage (lower, selected));
    }

    /** Up leads from the chains to the parameter pages, to the device around a nested one, and otherwise to the device list. */
    private List<CoreEffect> navigate (final ControlId key, final SelectedDeviceSnapshot selected, final PageNavigation.Origin origin)
    {
        final boolean up = UP.equals (key);
        if (up && !this.chains && selected.exists () && selected.nested ())
            return List.of (new DeviceEffect (selected.location (), Action.SELECT_PARENT));
        this.pages.select (origin, this.chains ? DevicePages.BANKS : CHAINS.equals (key) ? DevicePages.CHAINS :
            up && !selected.exists () ? LegacyPageAliases.reference (PageId.TRACK) : DevicePages.LIST);
        return List.of ();
    }

    private List<CoreEffect> enterChain (final int key, final SelectedDeviceSnapshot selected, final PageNavigation.Origin origin)
    {
        if (!selected.exists () || key >= selected.chains ().size ())
            return List.of ();
        this.pages.select (origin, DevicePages.BANKS);
        return List.of (new DeviceEffect (selected.location (), new EnterChain (selected.chains ().get (key))));
    }

    private static List<CoreEffect> selectPage (final int key, final SelectedDeviceSnapshot selected)
    {
        final int page = DevicePages.firstVisible (selected.selectedPage ()) + key;
        return selected.exists () && page < selected.pages ().size () ? List.of (new DeviceEffect (selected.location (), new SelectPage (page))) : List.of ();
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final SelectedDeviceSnapshot selected = snapshot.bridge ().selectedDevice ();
        final List<String> names = this.chains ? selected.chains () : selected.pages ();
        final int first = this.chains ? 0 : DevicePages.firstVisible (selected.selectedPage ());
        final var visuals = DevicePageRenderer.selectedDevice (
            DevicePageRenderer.row (index -> new ChoiceCell (LABELS.get (index), selected.exists () || !SWITCHES.containsKey (UPPER.get (index)), this.isOn (UPPER.get (index), selected))),
            DevicePageRenderer.row (index -> new ChoiceCell (first + index < names.size () ? names.get (first + index) : "", true, this.chains || first + index == selected.selectedPage ())),
            MixerPageProjections.device (snapshot, this.overrides), DeviceListView.message (snapshot));
        return new ViewOutput (visuals.lights (), Map.of (), visuals.display ());
    }

    private boolean isOn (final ControlId key, final SelectedDeviceSnapshot selected)
    {
        final Property property = SWITCHES.get (key);
        return property == null ? UP.equals (key) || CHAINS.equals (key) == this.chains : selected.on ().contains (property);
    }

    private static List<ControlId> keys (final String row) { return IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button (row + index)).toList (); }

    private record DeviceSwitch (DeviceLocation device, Property property) { }
}
