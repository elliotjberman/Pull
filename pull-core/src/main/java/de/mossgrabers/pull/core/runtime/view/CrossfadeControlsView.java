// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SetParameterNormalizedValueEffect;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import de.mossgrabers.pull.core.view.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The knobs that put eight tracks on side A or B of the crossfader, and the whole display of that frozen page. */
final class CrossfadeControlsView implements ControllerView
{
    private static final String MODE = "CROSSFADER";
    private static final ViewProfile PROFILE = ViewProfile.fixed ("retained-channel-parameters", Set.of (
        new SurfaceClaim (SurfaceArea.ENCODER_TURNS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.ENCODER_TOUCHES, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Map<ControlId, ParameterSlot> BINDINGS = IntStream.range (0, 8).boxed ().collect (Collectors.toUnmodifiableMap (
        index -> PushControlIds.continuous ("KNOB" + (index + 1)), index -> new ParameterSlot (ParameterBankId.TRACK_CROSSFADE, index)));

    private final AutomationOverrides overrides;

    CrossfadeControlsView (final AutomationOverrides overrides) { this.overrides = overrides; }

    @Override public String id () { return "crossfade-parameters"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.PARAMETERS, BridgeSubscription.CONTROLLER_PAGE_DISPLAY, BridgeSubscription.AUTOMATION, BridgeSubscription.ENCODER_CONFIGURATION); }
    @Override public Set<ParameterBankId> parameterBanks () { return Set.of (ParameterBankId.TRACK_CROSSFADE); }
    @Override public Map<ControlId, ParameterSlot> parameterBindings () { return BINDINGS; }
    @Override public Map<ControlId, ParameterSlot> parameterBindings (final ControllerSnapshot snapshot) { return ParameterAlignment.bindings (snapshot, BINDINGS); }
    @Override public Set<ControlId> parameterTouchControls (final ControllerSnapshot snapshot) { return SurfaceArea.ENCODER_TOUCHES.controls (); }
    @Override public boolean consumesRelativeSamples () { return true; }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, BINDINGS.get (control));
        return target == null ? null : new InputTarget.Parameter (target.target ());
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input) || input.kind () != InputKind.RELATIVE || !snapshot.bridge ().encoderConfiguration ().available ())
            return List.of ();
        final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, BINDINGS.get (input.controlId ()));
        if (target == null)
            return List.of ();
        int position = (int) Math.round (2 * target.value () / (snapshot.bridge ().encoderConfiguration ().valueUpperBound () - 1.0));
        for (final long sample: input.relativeSamples ()) position = Math.max (0, Math.min (2, position + Long.signum (sample)));
        return List.of (new SetParameterNormalizedValueEffect (target.target (), position / 2.0));
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final var page = snapshot.bridge ().pageDisplay ();
        final DevicePageState state = MODE.equals (page.modeId ()) && page.state () instanceof final DevicePageState observed ? observed : DevicePageState.empty ();
        return new ViewOutput (Map.of (), Map.of (), DevicePageRenderer.render (state, MixerPageProjections.crossfade (snapshot, this.overrides, state.channels ())));
    }
}
