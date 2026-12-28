// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.ui.page.MacroPageRenderer;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DesiredControllerMappings;
import de.mossgrabers.pull.core.api.DesiredNotePerformance;
import de.mossgrabers.pull.core.api.DesiredNoteRepeat;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.AdjustParameterValueEffect;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.api.output.ControllerDisplayOverlay;
import de.mossgrabers.pull.core.api.output.ControllerPadGridOverlay;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewOutput;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;


/**
 * Project remote controls on the top encoder and parameter-display row.
 */
public final class ProjectMacroControlsView implements ControllerView
{

    private static final double PARAMETER_STEP_SIZE = 10.0;
    private static final ControlId DELETE = PushControlIds.button ("DELETE");
    private static final Map<ControlId, ParameterSlot> PARAMETER_BINDINGS = projectParameterBindings ();
    private static final ViewProfile PROFILE = ViewProfile.fixed (
        "default",
        Set.of (
            new SurfaceClaim (SurfaceArea.ENCODER_TURNS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.ENCODER_TOUCHES, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT)),
        Set.of ());

    private final AutomationOverrides overrides;


    public ProjectMacroControlsView (final AutomationOverrides overrides)
    {
        this.overrides = Objects.requireNonNull (overrides, "overrides");
    }


    /** {@inheritDoc} */
    @Override
    public String id ()
    {
        return "project-macro-controls";
    }


    /** {@inheritDoc} */
    @Override
    public ViewProfile profile ()
    {
        return PROFILE;
    }


    /** {@inheritDoc} */
    @Override
    public Map<ControlId, ParameterSlot> parameterBindings ()
    {
        return PARAMETER_BINDINGS;
    }


    @Override
    public Map<ControlId, ParameterSlot> parameterBindings (final ControllerSnapshot snapshot)
    {
        return ParameterAlignment.bindings (snapshot, PARAMETER_BINDINGS);
    }


    /** {@inheritDoc} */
    @Override
    public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.PARAMETERS, BridgeSubscription.AUTOMATION, BridgeSubscription.TRANSPORT, BridgeSubscription.SELECTED_TRACK);
    }


    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input))
            return List.of ();
        final boolean turned = input.kind () == InputKind.RELATIVE;
        // The shared touch policy submits the reset itself.
        final boolean reset = input.kind () == InputKind.TOUCH && input.phase () == InputPhase.BEGIN && snapshot.pressedControls ().contains (DELETE);
        final ParameterTargetSnapshot target = turned || reset ? ParameterAlignment.target (snapshot, PARAMETER_BINDINGS.get (input.controlId ())) : null;
        if (target == null)
            return List.of ();
        this.overrides.move (target, snapshot);
        return reset ? List.of () : List.of (new AdjustParameterValueEffect (target.target (), input.value () * PARAMETER_STEP_SIZE));
    }


    @Override
    public de.mossgrabers.pull.core.view.InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (kind == InputKind.TOUCH)
        {
            final ParameterSlot slot = PARAMETER_BINDINGS.get (control);
            if (ParameterAlignment.contradicts (snapshot, slot)) return null;
        }
        return ControllerView.super.inputTarget (control, kind, snapshot);
    }


    @Override
    public Set<ControlId> parameterTouchControls (final ControllerSnapshot snapshot)
    {
        return SurfaceArea.ENCODER_TOUCHES.controls ();
    }


    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        return new ViewOutput (
            Map.of (),
            Map.of (),
            MacroPageRenderer.render (MixerPageProjections.macros (snapshot, this.overrides)),
            ControllerPadGridOverlay.inactive (),
            ControllerDisplayOverlay.inactive (),
            DesiredNotePerformance.inactive (),
            DesiredNoteRepeat.unowned (),
            DesiredControllerMappings.empty ());
    }


    private static Map<ControlId, ParameterSlot> projectParameterBindings ()
    {
        final Map<ControlId, ParameterSlot> bindings = new LinkedHashMap<> ();
        for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
            bindings.put (PushControlIds.continuous ("KNOB" + (index + 1)), ParameterSlot.projectRemote (index));
        return Map.copyOf (bindings);
    }
}
