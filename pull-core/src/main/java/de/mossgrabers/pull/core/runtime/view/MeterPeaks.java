// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.CurrentTrackBankSnapshot;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot;
import de.mossgrabers.pull.core.api.MasterSnapshot;
import de.mossgrabers.pull.core.api.TrackMeterSnapshot;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import java.util.HashMap;
import java.util.Map;

/**
 * The loudest recent level of every track and layer, and which of them clipped since playback started.
 * Bitwig only reports the level of the moment. Tracks and layers outside the banks shown are not heard.
 */
public final class MeterPeaks
{
    private static final String MASTER = "";
    private static final double MASTER_MAXIMUM = 1023;
    private static final long HOLD_NANOS = 1_000_000_000L;
    private static final double FALL_NANOS = 2_000_000_000.0;

    private final Map<String, Stereo> peaks = new HashMap<> ();
    private String project = "";
    private boolean playing;


    /** Take in the levels of this moment. Starting playback, or another project, begins anew. */
    public void observe (final ControllerSnapshot snapshot)
    {
        final ControllerBridgeSnapshot bridge = snapshot.bridge ();
        final MasterSnapshot master = bridge.master ();
        final boolean starts = bridge.transport ().playing () && !this.playing;
        if (starts || !this.project.equals (master.projectIdentity ())) this.peaks.clear ();
        this.playing = bridge.transport ().playing ();
        this.project = master.projectIdentity ();

        final long now = snapshot.monotonicTimeNanos ();
        this.peaks.values ().removeIf (peak -> peak.left.isOver (now) && peak.right.isOver (now));
        final CurrentTrackBankSnapshot bank = bridge.currentTrackBank ();
        for (int index = 0; index < bank.tracks ().size (); index++)
            if (bank.tracks ().get (index).exists ()) this.observe (bank.tracks ().get (index).channelId (), bank.meters ().get (index), now);
        for (final DeviceLayersSnapshot.Layer layer: bridge.deviceLayers ().layers ())
            this.observe (layer.id (), layer.meter (), now);
        this.observe (MASTER, level (master), now);
    }


    private void observe (final String id, final TrackMeterSnapshot level, final long now)
    {
        if (level.left () > 0 || level.right () > 0 || this.peaks.containsKey (id))
            this.peaks.merge (id, new Stereo (Peak.of (level.left (), now), Peak.of (level.right (), now)), (before, latest) -> new Stereo (before.left.then (latest.left), before.right.then (latest.right)));
    }


    VerticalMeter.Stereo master (final ControllerSnapshot snapshot) { return this.of (MASTER, level (snapshot.bridge ().master ()), snapshot); }

    /** @param id The channel ID of a track or layer */
    VerticalMeter.Stereo of (final String id, final TrackMeterSnapshot level, final ControllerSnapshot snapshot)
    {
        final Stereo peak = this.peaks.getOrDefault (id, Stereo.NONE);
        final long now = snapshot.monotonicTimeNanos ();
        return new VerticalMeter.Stereo (peak.left.reading (level.left (), now), peak.right.reading (level.right (), now));
    }


    private static TrackMeterSnapshot level (final MasterSnapshot master)
    {
        return new TrackMeterSnapshot (Math.min (1, master.vuLeft () / MASTER_MAXIMUM), Math.min (1, master.vuRight () / MASTER_MAXIMUM));
    }


    private record Stereo (Peak left, Peak right) { private static final Stereo NONE = new Stereo (Peak.of (0, 0), Peak.of (0, 0)); }

    /** Stays for a moment, then falls. */
    private record Peak (double level, long at, boolean clipped)
    {
        static Peak of (final double level, final long now) { return new Peak (level, now, level >= 1); }

        double now (final long now) { return Math.max (0, this.level - Math.max (0, now - this.at - HOLD_NANOS) / FALL_NANOS); }

        boolean isOver (final long now) { return !this.clipped && this.now (now) == 0; }

        Peak then (final Peak latest)
        {
            final Peak louder = latest.level >= this.now (latest.at) ? latest : this;
            return new Peak (louder.level, louder.at, this.clipped || latest.clipped);
        }

        VerticalMeter.Reading reading (final double level, final long now) { return new VerticalMeter.Reading (level, Math.max (level, this.now (now)), this.clipped); }
    }
}
