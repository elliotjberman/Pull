// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

/**
 * When a track lets its input be heard.
 */
public enum TrackMonitorMode
{
    /** Monitoring is disabled. */
    OFF,

    /** Monitoring follows the host's automatic policy. */
    AUTO,

    /** Monitoring is always enabled. */
    ON;


    /** Read Bitwig's own name for the mode; an unknown name becomes {@link #OFF}. */
    public static TrackMonitorMode of (final String name)
    {
        for (final TrackMonitorMode mode: values ())
        {
            if (mode.name ().equalsIgnoreCase (name))
                return mode;
        }
        return OFF;
    }
}
