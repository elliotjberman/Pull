// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.InputTarget;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The eight knobs of the selected device. All Device pages share one instance, so a held knob survives a page change. */
final class DeviceRemoteControlsView implements ControllerView
{
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final Map<ControlId, ParameterSlot> BINDINGS = bindings ();
    private static final ViewProfile PROFILE = ViewProfile.fixed ("default", Set.of (
        new SurfaceClaim (SurfaceArea.ENCODER_TURNS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.ENCODER_TOUCHES, SurfaceClaim.Kind.EXCLUSIVE_INPUT)), Set.of ());

    @Override public String id () { return "device-remote-controls"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Map<ControlId, ParameterSlot> parameterBindings () { return BINDINGS; }
    @Override public Map<ControlId, ParameterSlot> parameterBindings (final ControllerSnapshot snapshot) { return ParameterAlignment.bindings (snapshot, BINDINGS); }
    @Override public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.PARAMETERS, BridgeSubscription.SELECTED_DEVICE, BridgeSubscription.AUTOMATION, BridgeSubscription.ENCODER_CONFIGURATION);
    }
    @Override public Set<ControlId> parameterTouchControls (final ControllerSnapshot snapshot) { return SurfaceArea.ENCODER_TOUCHES.controls (); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (ParameterAlignment.target (snapshot, BINDINGS.get (control)) != null)
            return ControllerView.super.inputTarget (control, kind, snapshot);
        // An empty/pending slot still owns Delete consumption and automation release. It never
        // acquires a parameter, and a later ready target cancels this physical tail.
        return kind == InputKind.TOUCH ? new InputTarget.Context (control, "device-parameter-touch", snapshot.bridge ().automation ().projectIdentity ()) : null;
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input) || input.kind () != InputKind.RELATIVE)
            return List.of ();
        final ParameterTargetSnapshot target = ParameterAlignment.target (snapshot, BINDINGS.get (input.controlId ()));
        return target == null ? List.of () : TrackEncoderResponse.adjust (TrackEncoderResponse.Role.RANGED, target, input.value (),
            snapshot.pressedControls ().contains (SHIFT), snapshot.bridge ().encoderConfiguration ());
    }

    private static Map<ControlId, ParameterSlot> bindings ()
    {
        final Map<ControlId, ParameterSlot> result = new LinkedHashMap<> ();
        for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
            result.put (PushControlIds.continuous ("KNOB" + (index + 1)), ParameterSlot.selectedDeviceRemote (index));
        return Map.copyOf (result);
    }
}
