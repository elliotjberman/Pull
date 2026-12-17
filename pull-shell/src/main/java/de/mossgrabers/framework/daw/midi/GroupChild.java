// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.midi;

import java.util.Objects;


/**
 * One direct child of the selected group, as read for choosing a pads target.
 *
 * @param channelId The child's stable channel UUID
 * @param canHoldNotes True for a track that takes notes and is not itself a group
 * @param hasDrumMachine True when the child holds a Drum Machine where drum lookup reads one
 */
public record GroupChild (String channelId, boolean canHoldNotes, boolean hasDrumMachine)
{
    /** Validate the child. */
    public GroupChild
    {
        Objects.requireNonNull (channelId, "channelId");
    }
}
