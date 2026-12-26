// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;


/** The level of one track, apart from its {@link TrackSnapshot} because it changes all the time. */
public record TrackMeterSnapshot (double left, double right)
{
    private static final TrackMeterSnapshot SILENT = new TrackMeterSnapshot (0, 0);


    /** Validate normalized levels. */
    public TrackMeterSnapshot
    {
        if (!(left >= 0 && left <= 1 && right >= 0 && right <= 1))
            throw new IllegalArgumentException ("track levels must be between 0 and 1");
    }


    /** Get the level of a silent or missing track. */
    public static TrackMeterSnapshot silent () { return SILENT; }
}
