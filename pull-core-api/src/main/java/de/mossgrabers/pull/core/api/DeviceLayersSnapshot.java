// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.List;
import java.util.Objects;

/**
 * The layers of the selected device, or its drum pads, that Bitwig currently shows the controller.
 *
 * @param pads Whether these are drum pads. There are gaps between them
 * @param first Place of the first one in the device
 * @param count Number of places in the device
 * @param layers One for each place shown, at most {@link #MAX_LAYERS}
 * @param sends Names of the sends each of them has, at most {@link #MAX_SENDS}
 */
public record DeviceLayersSnapshot (boolean pads, int first, int count, List<Layer> layers, List<String> sends)
{
    public static final int MAX_LAYERS = 16;
    public static final int MAX_SENDS = 8;
    private static final DeviceLayersSnapshot EMPTY = new DeviceLayersSnapshot (false, 0, 0, List.of (), List.of ());

    public DeviceLayersSnapshot
    {
        layers = List.copyOf (layers);
        sends = List.copyOf (sends);
        if (first < 0 || count < 0 || layers.size () > MAX_LAYERS || sends.size () > MAX_SENDS)
            throw new IllegalArgumentException ("only a bounded part of the layers can be shown");
    }

    public static DeviceLayersSnapshot empty () { return EMPTY; }

    /** The layer at a place, counted from the first one shown. */
    public Layer layer (final int index) { return index >= 0 && index < this.layers.size () ? this.layers.get (index) : Layer.EMPTY; }

    /** Which of the layers shown is selected, or -1. */
    public int selected ()
    {
        for (int index = 0; index < this.layers.size (); index++)
            if (this.layers.get (index).selected ()) return index;
        return -1;
    }

    /**
     * One layer or drum pad.
     *
     * @param id Its channel ID; empty when there is none at this place
     */
    public record Layer (String id, String name, RgbColor color, boolean selected, boolean activated, boolean hasDevices, TrackMeterSnapshot meter)
    {
        public static final Layer EMPTY = new Layer ("", "", new RgbColor (0, 0, 0), false, false, false, TrackMeterSnapshot.silent ());

        public Layer
        {
            Objects.requireNonNull (id, "id");
            Objects.requireNonNull (name, "name");
            Objects.requireNonNull (color, "color");
            Objects.requireNonNull (meter, "meter");
        }

        public boolean exists () { return !this.id.isEmpty (); }
    }
}
