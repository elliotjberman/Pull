// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.midi;

import de.mossgrabers.framework.daw.data.ITrackControls;
import de.mossgrabers.pull.core.api.GroupChildrenSnapshot.Child;

import java.util.List;


/**
 * Authoritative state and actions for a private selection-following track target.
 *
 * <p>The target observes selection and owns the stable shell actuator for the permanent controller
 * note input. Reloadable policy may acquire or release that actuator without receiving Bitwig
 * objects.</p>
 */
public interface ISelectedTrackNoteTarget extends IPadsNoteTarget, ITrackControls
{
    /**
     * The track the pads address: this selected target, or the child of this selected group that
     * {@link #aimPadsAtGroupChild} asked for, once the host shows the private child proxy on it.
     * Note routing, playing notes and drum state are read through this target.
     *
     * @return The pads target, with its own identity generation
     */
    default IPadsNoteTarget padsTarget ()
    {
        return this;
    }


    /**
     * The selected group's first direct children in order.
     *
     * @return The children, or none while the selection is not a group
     */
    default List<Child> groupChildren ()
    {
        return List.of ();
    }


    /**
     * Ask for the pads to address one direct child of the selected group, or the selected track
     * itself with empty arguments. This is a request; {@link #padsTarget()} shows the outcome.
     * Callers repeat it every refresh.
     *
     * @param groupChannelId The channel UUID of the group that must be selected
     * @param childChannelId The channel UUID of the wanted child
     */
    default void aimPadsAtGroupChild (final String groupChannelId, final String childChannelId)
    {
        // A target without group children always addresses itself.
    }
}
