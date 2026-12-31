// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.AcquireParameterTouchEffect;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SetParameterEnabledEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import de.mossgrabers.pull.core.view.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The knobs of one layer page and the upper keys above them, which lead to the others. The knobs are the
 * volume, pan and four sends of the selected layer, or one of these for eight layers. Drum pads work alike.
 */
final class LayerMixView implements ControllerView
{
    /** What the knobs of each page control. The first page is about the selected layer. */
    static final List<ParameterBankId> BANKS = Arrays.stream (ParameterBankId.values ()).filter (bank -> bank.isLayer () && bank != ParameterBankId.SELECTED_LAYER_SENDS).toList ();
    private static final List<ControlId> KEYS = IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.button ("ROW2_" + index)).toList ();
    private static final List<ControlId> KNOBS = IntStream.rangeClosed (1, 8).mapToObj (index -> PushControlIds.continuous ("KNOB" + index)).toList ();
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final ControlId SELECT = PushControlIds.button ("SELECT");
    private static final int OTHER_SENDS = 3;
    private static final int SENDS = 4;
    private static final int UP = 7;
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.ENCODER_TURNS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.ENCODER_TOUCHES, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = KEYS.stream ().map (key -> new ControllerActionBinding (key, InputKind.BUTTON,
        ControllerActionId.SELECT_PARAMETER_PAGE, Set.of (ControllerStateScope.ACTIVE_PARAMETERS))).collect (Collectors.toUnmodifiableSet ());

    private final ParameterBankId bank;
    private final PageNavigation pages;
    private final SendKeys sendKeys;
    private final AutomationOverrides overrides;
    private final MeterPeaks peaks;
    private final Toggles<ParameterTargetRef> sends = new Toggles<> ()
    {
        @Override
        Optional<Boolean> observed (final ParameterTargetRef target, final ControllerSnapshot snapshot)
        {
            return ParameterAlignment.targets (snapshot).values ().stream ().filter (parameter -> parameter.target ().equals (target)).findFirst ().flatMap (ParameterTargetSnapshot::enabled);
        }

        @Override
        CoreEffect change (final ParameterTargetRef target, final boolean on) { return new SetParameterEnabledEffect (target, on); }
    };

    private LayerMixView (final ParameterBankId bank, final PageNavigation pages, final SendKeys sendKeys, final AutomationOverrides overrides, final MeterPeaks peaks)
    {
        this.bank = bank;
        this.pages = Objects.requireNonNull (pages, "pages");
        this.sendKeys = sendKeys;
        this.overrides = overrides;
        this.peaks = peaks;
    }

    /** One view for each of {@link #BANKS}. */
    static Map<ParameterBankId, LayerMixView> all (final PageNavigation pages, final AutomationOverrides overrides, final MeterPeaks peaks)
    {
        final SendKeys sendKeys = new SendKeys ();
        return BANKS.stream ().collect (Collectors.toMap (Function.identity (), bank -> new LayerMixView (bank, pages, sendKeys, overrides, peaks)));
    }

    @Override public String id () { return "layer-mix-" + PageId.layer (this.bank).value (); }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.PARAMETERS, BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.DEVICE_LAYERS, BridgeSubscription.AUTOMATION, BridgeSubscription.ENCODER_CONFIGURATION);
    }
    @Override public Set<ParameterBankId> parameterBanks () { return this.ofSelectedLayer () ? Set.of (this.bank, ParameterBankId.SELECTED_LAYER_SENDS) : Set.of (this.bank); }
    @Override public Map<ControlId, ParameterSlot> parameterBindings () { return this.slots (0, 0); }
    @Override public Map<ControlId, ParameterSlot> parameterBindings (final ControllerSnapshot snapshot) { return ParameterAlignment.bindings (snapshot, this.slots (snapshot)); }
    @Override public Set<ControlId> parameterTouchControls (final ControllerSnapshot snapshot) { return SurfaceArea.ENCODER_TOUCHES.controls (); }
    @Override public boolean touchAfterReset () { return !this.ofSelectedLayer (); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.sends.pending ()); }
    @Override public void deactivate () { this.sends.clear (); }

    private boolean ofSelectedLayer () { return this.bank == ParameterBankId.SELECTED_LAYER; }

    private Map<ControlId, ParameterSlot> slots (final ControllerSnapshot snapshot)
    {
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        return this.slots (DevicePages.firstVisible (layers.selected ()), this.sendKeys.first (layers));
    }

    private Map<ControlId, ParameterSlot> slots (final int firstLayer, final int firstSend)
    {
        final Map<ControlId, ParameterSlot> slots = new LinkedHashMap<> ();
        for (int index = 0; index < KNOBS.size (); index++)
        {
            if (!this.ofSelectedLayer ())
                slots.put (KNOBS.get (index), new ParameterSlot (this.bank, firstLayer + index));
            else if (index < 2)
                slots.put (KNOBS.get (index), new ParameterSlot (this.bank, index));
            else if (index >= SENDS)
                slots.put (KNOBS.get (index), new ParameterSlot (ParameterBankId.SELECTED_LAYER_SENDS, firstSend + index - SENDS));
        }
        return Map.copyOf (slots);
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (KEYS.contains (control))
            return ControllerView.super.inputTarget (control, kind, snapshot);
        final ParameterSlot slot = this.slots (snapshot).get (control);
        final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, slot);
        if (target != null)
            return new InputTarget.Parameter (target.target ());
        // The two knobs without a parameter still use up Delete and stop automation when let go.
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        return this.ofSelectedLayer () && slot == null && layers.selected () >= 0 ? new InputTarget.Context (control, "layer-spacer", layers.layer (layers.selected ()).id ()) : null;
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.sends.advance (snapshot));
        if (event instanceof final ControllerInputEvent input && input.kind () == InputKind.RELATIVE)
        {
            final ParameterSlot slot = this.slots (snapshot).get (input.controlId ());
            final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, slot);
            if (target != null)
                effects.addAll (TrackEncoderResponse.adjust (switch (MixerPageProjections.kind (slot))
                {
                    case VOLUME -> TrackEncoderResponse.Role.VOLUME;
                    case PAN -> TrackEncoderResponse.Role.PAN;
                    default -> TrackEncoderResponse.Role.RANGED;
                }, target, input.value (), snapshot.pressedControls ().contains (SHIFT), snapshot.bridge ().encoderConfiguration ()));
        }
        return effects;
    }

    @Override public List<Shortcut> shortcuts () { return List.of (new Shortcut (Set.of (SHIFT, SELECT), InputKind.TOUCH, SurfaceArea.ENCODER_TOUCHES.controls (), this::toggleSend)); }

    private List<CoreEffect> toggleSend (final ControlId knob, final ControllerSnapshot snapshot)
    {
        final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, this.slots (snapshot).get (knob));
        if (target == null || target.enabled ().isEmpty ())
            return List.of ();
        final List<CoreEffect> effects = new ArrayList<> (List.of (new AcquireParameterTouchEffect (knob, target.target ())));
        effects.addAll (this.sends.press (target.target (), snapshot));
        return effects;
    }

    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final int key = KEYS.indexOf (input.controlId ());
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        final PageNavigation.Origin origin = this.pages.origin ();
        final boolean up = key == UP && (!snapshot.pressedControls ().contains (SHIFT) || !message (snapshot).isEmpty ());
        final boolean available = !this.menu (snapshot).get (key).label ().isEmpty ();
        final ParameterBankId destination = this.destination (key, layers);
        return ResolvedControllerAction.of (binding.intent (), () -> {
            if (up)
                return DevicePages.leaveLayers (this.pages, origin, snapshot.bridge ().selectedDevice ());
            if (available && key == OTHER_SENDS && this.pages.matches (origin))
                this.sendKeys.switchOver ();
            else if (available)
                this.pages.select (origin, DevicePages.layers (destination == this.bank ? ParameterBankId.SELECTED_LAYER : destination));
            return List.of ();
        });
    }

    /** The page behind an upper key, or null. */
    private ParameterBankId destination (final int key, final DeviceLayersSnapshot layers)
    {
        if (key < 2)
            return key == 0 ? ParameterBankId.LAYER_VOLUME : ParameterBankId.LAYER_PAN;
        final int send = this.sendKeys.first (layers) + key - SENDS;
        return key >= SENDS && send < layers.sends ().size () ? ParameterBankId.layerSend (send) : null;
    }

    private List<ChoiceCell> menu (final ControllerSnapshot snapshot)
    {
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        final boolean usable = message (snapshot).isEmpty ();
        // The last key names its send only while Shift opens it, or while its knob is held.
        final boolean up = !usable || !snapshot.pressedControls ().contains (SHIFT) && !snapshot.touchedControls ().contains (KNOBS.get (UP));
        return DevicePageRenderer.row (key -> {
            if (key == UP && up)
                return new ChoiceCell ("Up", true, true);
            final ParameterBankId destination = usable ? this.destination (key, layers) : null;
            final int first = this.sendKeys.first (layers);
            final String label = destination == null ? usable && key == OTHER_SENDS && layers.sends ().size () > SENDS ? "Sends " + (first + 1) + "–" + Math.min (first + SENDS, layers.sends ().size ()) : "" :
                key == 0 ? "Volume" : key == 1 ? "Pan" : layers.sends ().get (first + key - SENDS);
            return new ChoiceCell (label, true, destination == this.bank);
        });
    }

    private static String message (final ControllerSnapshot snapshot)
    {
        final SelectedDeviceSnapshot device = snapshot.bridge ().selectedDevice ();
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        if (!device.exists ())
            return DeviceListView.NO_DEVICE;
        if (!device.hasLayers ())
            return "This device does not have layers.";
        return layers.layers ().stream ().anyMatch (DeviceLayersSnapshot.Layer::exists) ? "" : layers.pads () ? "Please create a Drum Pad..." : "Please create a Device Layer...";
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final Map<ControlId, ParameterSlot> slots = this.slots (snapshot);
        final var visuals = DevicePageRenderer.selectedDevice (this.menu (snapshot), List.of (), MixerPageProjections.layers (snapshot, this.overrides, this.peaks, KNOBS.stream ().map (slots::get).toList ()), message (snapshot));
        return new ViewOutput (visuals.lights (), Map.of (), visuals.display ());
    }

    /** Which four sends the keys and the knobs of the selected layer show; the same on every layer page. */
    private static final class SendKeys
    {
        private int first;

        private int first (final DeviceLayersSnapshot layers) { return this.first < layers.sends ().size () ? this.first : 0; }
        private void switchOver () { this.first = SENDS - this.first; }
    }
}
