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
 * @param selectionId Stable identity of the selected group
 * @param childId Stable identity of the wanted child, or empty for no child
 */
public record DesiredPadsTarget (String selectionId, String childId)
{
    private static final DesiredPadsTarget INACTIVE = new DesiredPadsTarget ("", "");


    /** Validate the request. */
    public DesiredPadsTarget
    {
        selectionId = Objects.requireNonNull (selectionId, "selectionId");
        childId = Objects.requireNonNull (childId, "childId");
        if (!childId.isEmpty () && selectionId.isEmpty ())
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
