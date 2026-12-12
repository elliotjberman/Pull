// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;


/**
 * The direct child of the selected group that the pads should address. Inactive means the pads
 * address the selected track itself.
 *
 * <p>This is a request. The shell honors it only while that group is still the selection, and
 * {@link NoteViewSnapshot#padsTrack()} shows which track the pads address in fact.</p>
 *
 * @param selectionGeneration Selected-track generation the choice was made under
 * @param selectionId Stable identity of the selected group
 * @param childId Stable identity of the wanted child, or empty for no child
 */
public record DesiredPadsTarget (long selectionGeneration, String selectionId, String childId)
{
    private static final DesiredPadsTarget INACTIVE = new DesiredPadsTarget (0, "", "");


    /** Validate the request. */
    public DesiredPadsTarget
    {
        selectionId = Objects.requireNonNull (selectionId, "selectionId");
        childId = Objects.requireNonNull (childId, "childId");
        if (selectionGeneration < 0)
            throw new IllegalArgumentException ("selectionGeneration must not be negative");
        if (!childId.isEmpty () && (selectionGeneration == 0 || selectionId.isEmpty ()))
            throw new IllegalArgumentException ("a child target needs the identity of its selected group");
    }


    /** Test whether a child is wanted. */
    public boolean active ()
    {
        return !this.childId.isEmpty ();
    }


    /** Get the request for the selected track itself. */
    public static DesiredPadsTarget inactive ()
    {
        return INACTIVE;
    }
}
