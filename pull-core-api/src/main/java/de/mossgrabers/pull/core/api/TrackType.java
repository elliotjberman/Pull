// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;


/** What kind of track Bitwig says a track is. */
public enum TrackType
{
    UNKNOWN,
    AUDIO,
    INSTRUMENT,
    HYBRID,
    GROUP,
    EFFECT,
    MASTER;


    /** Read Bitwig's own name for the kind; a name Pull does not know becomes {@link #UNKNOWN}. */
    public static TrackType of (final String name)
    {
        for (final TrackType type: values ())
        {
            if (type.name ().equalsIgnoreCase (name))
                return type;
        }
        return UNKNOWN;
    }
}
