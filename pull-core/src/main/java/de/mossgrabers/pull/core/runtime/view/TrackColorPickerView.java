// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.SetSelectedTrackColorEffect;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.*;
import de.mossgrabers.pull.core.view.*;
import java.util.*;

import static de.mossgrabers.pull.core.view.SurfaceClaim.Kind.*;

/** Temporary full-grid picker for the live selected-track identity. */
final class TrackColorPickerView implements ControllerView
{
    private static final ViewProfile PROFILE = ViewProfile.fixed ("track-color", Set.of (
        new SurfaceClaim (SurfaceArea.GRID_UPPER, EXCLUSIVE_INPUT), new SurfaceClaim (SurfaceArea.GRID_LOWER, EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.GRID_UPPER, OUTPUT), new SurfaceClaim (SurfaceArea.GRID_LOWER, OUTPUT),
        new SurfaceClaim (SurfaceArea.GRID_UPPER, MUSICAL_INPUT), new SurfaceClaim (SurfaceArea.GRID_LOWER, MUSICAL_INPUT)), Set.of ());
    private static final DesiredNoteInputTranslation SILENT = DesiredNoteInputTranslation.silent ();
    private static final DesiredNotePerformance PERFORMANCE = new DesiredNotePerformance (DesiredControllerLayout.empty (), DesiredNoteInputRoute.disabled (), SILENT);
    private static final List<ControlId> PADS = java.util.stream.IntStream.rangeClosed (1, 64).mapToObj (PushControlIds::pad).toList ();
    private static final RgbColor OFF = new RgbColor (0, 0, 0);

    private final TrackDetailsView details;

    TrackColorPickerView (final TrackDetailsView details) { this.details = details; }
    @Override public String id () { return "track-color"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CONTROLLER_LAYOUT); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        if (kind != InputKind.PAD || !ready (snapshot))
            return null;
        return TrackDetailsView.target (control, TrackDetailsView.selectedTrack (snapshot));
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        if (!(event instanceof final ControllerInputEvent input) || input.kind () != InputKind.PAD || input.phase () != InputPhase.END || !ready (snapshot))
            return List.of ();
        final var track = TrackDetailsView.selectedTrack (snapshot);
        if (!this.details.pickingColor (track))
            return List.of ();
        this.details.closeColorPicker ();
        final List<RgbColor> colors = snapshot.bridge ().controllerSettings ().trackPalette ();
        final int index = PADS.indexOf (input.controlId ());
        return index >= 0 && index < colors.size () ? List.of (new SetSelectedTrackColorEffect (track.channelId (), colors.get (index))) : List.of ();
    }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final List<RgbColor> colors = ready (snapshot) ? snapshot.bridge ().controllerSettings ().trackPalette () : List.of ();
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        for (int index = 0; index < PADS.size (); index++)
            lights.put (PADS.get (index), index < colors.size () ? colors.get (index) : OFF);
        return new ViewOutput (lights, Map.of (), ControllerDisplayScene.empty (), ControllerPadGridOverlay.inactive (),
            ControllerDisplayOverlay.inactive (), PERFORMANCE, DesiredNoteRepeat.unowned (), DesiredControllerMappings.empty ());
    }

    private static boolean ready (final ControllerSnapshot snapshot)
    {
        return SILENT.equals (snapshot.bridge ().layout ().appliedNoteTranslation ());
    }
}
