// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.data;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.pull.core.api.TrackMonitorMode;


/** Everything that can be changed on a track, whichever Bitwig proxy shows it. */
public interface ITrackControls
{
    void setIsActivated (boolean value);

    /** Expand or collapse a group. */
    void setGroupExpanded (boolean isExpanded);

    void setRecArm (boolean value);

    void setMonitorMode (TrackMonitorMode mode);

    void setMute (boolean value);

    void setSolo (boolean value);

    void setColor (ColorEx color);

    void select ();

    void duplicate ();

    void remove ();

    /** Go to the first child of a group, selecting the group first if needed. */
    void enter ();

    /**
     * Stop launcher playback.
     *
     * @param isAlternative True to stop immediately, bypassing launch quantization
     */
    void stop (boolean isAlternative);

    /** Switch playback back to the arrangement. */
    void returnToArrangement ();
}
