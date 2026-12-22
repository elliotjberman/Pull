// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.effect.TrackEffect.Property;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import de.mossgrabers.pull.core.view.*;
import java.util.*;

import static de.mossgrabers.pull.core.api.effect.TrackEffect.Property.*;
import static de.mossgrabers.pull.core.view.SurfaceClaim.Kind.*;

/** Display and track actions for the same observed, selection-following target. */
final class TrackDetailsView implements ControllerView
{
    private static final SurfaceArea BUTTONS = SurfaceArea.TRACK_DETAILS_ACTIONS;
    private static final ViewProfile PROFILE = ViewProfile.fixed ("track-details", Set.of (
        new SurfaceClaim (BUTTONS, EXCLUSIVE_INPUT), new SurfaceClaim (BUTTONS, OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, OUTPUT), new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, OUTPUT)), Set.of ());
    private static final List<Property> SWITCHES = List.of (ACTIVATED, RECORD_ARMED, MUTED, SOLOED, MONITORING);
    private static final RgbColor OFF = new RgbColor (0, 0, 0);

    private final TrackToggles toggles;
    private TrackSnapshot colorTarget;

    TrackDetailsView (final TrackToggles toggles) { this.toggles = toggles; }
    @Override public String id () { return "track-details"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions ()
    {
        return Set.of (BridgeSubscription.SELECTED_TRACK, BridgeSubscription.CONTROLLER_PAGE_DISPLAY, BridgeSubscription.CONTROLLER_SETTINGS);
    }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return target (control, selectedTrack (snapshot));
    }

    static TrackSnapshot selectedTrack (final ControllerSnapshot snapshot)
    {
        final var track = snapshot.bridge ().selectedTrack ();
        final var master = snapshot.bridge ().master ();
        // The separate Master observation may arrive before the selection cursor catches up.
        return master.available () && master.trackSelected () != (track.type () == TrackType.MASTER) ? TrackSnapshot.empty () : track;
    }

    static InputTarget target (final ControlId control, final TrackSnapshot track)
    {
        return track.exists () ? new InputTarget.Context (control, "selected-track", track.channelId (), track.generation ()) : null;
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final TrackSnapshot track = selectedTrack (snapshot);
        final List<CoreEffect> effects = new ArrayList<> ();
        if (track.exists () && event instanceof final ControllerInputEvent input && input.kind () == InputKind.BUTTON && input.phase () == InputPhase.END)
        {
            for (int index = 0; index < SWITCHES.size (); index++)
                if (button (index + 1).equals (input.controlId ()))
                    effects.addAll (this.toggles.press (track.channelId (), SWITCHES.get (index), snapshot));
            if (button (6).equals (input.controlId ()))
                effects.add (new TrackEffect (track.channelId (), track.monitorMode () == TrackMonitorMode.AUTO ? new TrackEffect.Switch (MONITORING, false) : TrackEffect.Action.MONITOR_AUTOMATICALLY));
            if (button (8).equals (input.controlId ()) && !snapshot.bridge ().controllerSettings ().trackPalette ().isEmpty ())
                this.colorTarget = this.colorTarget == null ? track : null;
        }
        return effects;
    }

    boolean pickingColor (final TrackSnapshot track)
    {
        if (this.colorTarget != null && (!track.exists () || track.generation () != this.colorTarget.generation () || !track.channelId ().equals (this.colorTarget.channelId ())))
            this.colorTarget = null;
        return this.colorTarget != null;
    }

    void closeColorPicker () { this.colorTarget = null; }

    @Override public void deactivate () { this.closeColorPicker (); }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final TrackSnapshot track = selectedTrack (snapshot);
        final Map<ControlId, RgbColor> lights = new LinkedHashMap<> ();
        lights.put (button (1), light (track, track.activated (), 168, 168, 0, 64, 64, 0));
        lights.put (button (2), light (track, track.recordArmed (), 255, 0, 0, 64, 0, 0));
        lights.put (button (3), light (track, track.muted (), 255, 84, 0, 64, 21, 0));
        lights.put (button (4), light (track, track.soloed (), 255, 84, 0, 64, 21, 0));
        lights.put (button (5), light (track, track.monitoring (), 0, 255, 0, 0, 64, 0));
        lights.put (button (6), light (track, track.monitorMode () == TrackMonitorMode.AUTO, 0, 255, 0, 0, 64, 0));
        lights.put (button (8), track.exists () && !snapshot.bridge ().controllerSettings ().trackPalette ().isEmpty () ? new RgbColor (0, 255, 0) : OFF);
        final var observed = snapshot.bridge ().pageDisplay ();
        final var settings = "TRACK_DETAILS".equals (observed.modeId ()) && observed.state () instanceof final DevicePageState state && state.kind () == DevicePageState.Kind.TRACK_DETAILS
            ? Optional.of (state.selection ()) : Optional.<DevicePageState.Selection>empty ();
        return new ViewOutput (lights, Map.of (), DevicePageRenderer.renderTrackDetails (track, settings));
    }

    private static RgbColor light (final TrackSnapshot track, final boolean active, final int r, final int g, final int b, final int dimR, final int dimG, final int dimB)
    {
        return track.exists () ? active ? new RgbColor (r, g, b) : new RgbColor (dimR, dimG, dimB) : OFF;
    }

    private static ControlId button (final int n) { return PushControlIds.button ("ROW1_" + n); }
}
