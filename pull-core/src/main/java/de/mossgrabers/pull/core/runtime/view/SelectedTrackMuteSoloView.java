// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.CoreExecutionRequirements;
import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.view.ControllerView;
import de.mossgrabers.pull.core.view.InputTarget;
import de.mossgrabers.pull.core.view.SurfaceArea;
import de.mossgrabers.pull.core.view.SurfaceClaim;
import de.mossgrabers.pull.core.view.ViewOutput;
import de.mossgrabers.pull.core.view.ViewProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;


/** Selected-track Mute and Solo controls, independent of the active page or grid view. */
public final class SelectedTrackMuteSoloView implements ControllerView
{
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor AVAILABLE = new RgbColor (255, 255, 255);
    private static final RgbColor MUTED = new RgbColor (255, 84, 0);
    private static final RgbColor SOLOED = new RgbColor (228, 183, 76);
    private static final ControlId MUTE = PushControlIds.button ("MUTE");
    private static final ControlId SOLO = PushControlIds.button ("SOLO");
    private static final ViewProfile PROFILE = ViewProfile.fixed (
        "default",
        Set.of (
            new SurfaceClaim (SurfaceArea.MUTE_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.MUTE_BUTTON, SurfaceClaim.Kind.OUTPUT),
            new SurfaceClaim (SurfaceArea.SOLO_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
            new SurfaceClaim (SurfaceArea.SOLO_BUTTON, SurfaceClaim.Kind.OUTPUT)),
        Set.of ());

    private final TrackToggles toggles;


    SelectedTrackMuteSoloView (final TrackToggles toggles)
    {
        this.toggles = java.util.Objects.requireNonNull (toggles, "toggles");
    }


    /** {@inheritDoc} */
    @Override
    public String id ()
    {
        return "selected-track-mute-solo";
    }


    /** {@inheritDoc} */
    @Override
    public ViewProfile profile ()
    {
        return PROFILE;
    }


    /** {@inheritDoc} */
    @Override
    public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.SELECTED_TRACK);
    }


    /** Waiting presses of every view need time to pass so that they can expire. */
    @Override
    public CoreExecutionRequirements executionRequirements ()
    {
        return new CoreExecutionRequirements (this.toggles.pending ());
    }


    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        final TrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        return selected.exists () ? new InputTarget.Context (control, "selected-track", selected.channelId (), selected.generation ()) : null;
    }


    /** {@inheritDoc} */
    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final TrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        if (!selected.exists ())
            return new ViewOutput (Map.of (MUTE, OFF, SOLO, OFF), Map.of ());
        return new ViewOutput (Map.of (
            MUTE, selected.muted () ? MUTED : AVAILABLE,
            SOLO, selected.soloed () ? SOLOED : AVAILABLE), Map.of ());
    }


    /** {@inheritDoc} */
    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final List<CoreEffect> effects = new ArrayList<> (this.toggles.advance (snapshot));
        final TrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        if (selected.exists () && event instanceof final ControllerInputEvent input && input.kind () == InputKind.BUTTON && input.phase () == InputPhase.END)
        {
            if (MUTE.equals (input.controlId ()))
                effects.addAll (this.toggles.press (selected.channelId (), Property.MUTED, snapshot));
            else if (SOLO.equals (input.controlId ()))
                effects.addAll (this.toggles.press (selected.channelId (), Property.SOLOED, snapshot));
        }
        return effects;
    }
}
