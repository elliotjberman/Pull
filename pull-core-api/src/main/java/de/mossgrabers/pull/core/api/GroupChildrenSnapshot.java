// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.List;
import java.util.Objects;


/**
 * The selected group's first direct children, read for choosing which one the pads address.
 *
 * @param selectionGeneration Selected-track generation the children were read under
 * @param selectionId Stable identity of the selected group, or empty while no group is selected
 * @param children The children in track order, up to {@link #CAPACITY}
 * @param limited Whether the group has more direct children than were read
 */
public record GroupChildrenSnapshot (long selectionGeneration, String selectionId, List<Child> children, boolean limited)
{
    /** Direct children read beneath a selected group. */
    public static final int CAPACITY = 8;

    private static final GroupChildrenSnapshot EMPTY = new GroupChildrenSnapshot (0, "", List.of (), false);


    /**
     * One direct child.
     *
     * @param channelId The child's stable channel identity
     * @param canHoldNotes True for a track that takes notes and is not itself a group
     * @param hasDrumMachine True when the child holds a Drum Machine where drum lookup reads one
     */
    public record Child (String channelId, boolean canHoldNotes, boolean hasDrumMachine)
    {
        /** Validate the child. */
        public Child
        {
            Objects.requireNonNull (channelId, "channelId");
        }
    }


    /** Validate and copy the children. */
    public GroupChildrenSnapshot
    {
        if (selectionGeneration < 0)
            throw new IllegalArgumentException ("selectionGeneration must not be negative");
        selectionId = Objects.requireNonNull (selectionId, "selectionId");
        children = List.copyOf (Objects.requireNonNull (children, "children"));
        if (children.size () > CAPACITY)
            throw new IllegalArgumentException ("group children cannot exceed " + CAPACITY);
    }


    /** Get the state while no group is selected. */
    public static GroupChildrenSnapshot empty ()
    {
        return EMPTY;
    }
}
