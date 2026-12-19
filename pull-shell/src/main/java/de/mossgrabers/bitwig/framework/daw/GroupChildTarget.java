// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.bitwig.framework.daw;

import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.Track;
import com.bitwig.extension.controller.api.TrackBank;

import de.mossgrabers.pull.shell.SelectionDebug;

import java.util.ArrayList;
import java.util.List;

/**
 * The selected group's first direct children, and one private track proxy that can be put on one
 * of them.
 *
 * <p>This is mechanism only. It reports which children exist, which can take notes and which hold
 * a Drum Machine, and it moves its proxy to the child it is asked for. Which child to ask for is
 * decided by the reloadable core.</p>
 *
 * <p>The proxy is a cursor that is kept pinned. It is {@link #engaged() engaged} only while it is
 * observed on the requested child and that child's parent is the selected group, so a selection
 * change, a reorder or a move out of the group disengages it without a request.</p>
 *
 * <p>A cursor that has been unpinned is the editor's selection, whatever it was created to
 * follow: unpinning puts it on the selected track, and moving it then selects the track it is
 * moved to. So the proxy is never unpinned, and one the host shows unpinned on a track is pinned
 * before it is moved. Only a proxy on no track at all is moved unpinned: that is how Bitwig
 * creates it, a pin does not take there, and the editor is not involved. Bitwig keeps a named
 * cursor's track and pin state across controller restarts.</p>
 *
 * <p>Bitwig's rows beneath a group are not only its child tracks. The last row is the group's own
 * master under the group's channel UUID, and it is counted. A nested group is a row whose parent
 * proxy reports the nested group itself, because a group's parent proxy is its own master. So
 * the master row is never a child, and only a track row can show whose rows these are.</p>
 */
public final class GroupChildTarget
{
    /** Direct children read beneath a selected group. */
    public static final int CHILDREN = 8;

    /** Refreshes to wait for a pin or a move to be observed before submitting it again. */
    private static final int RESUBMIT_AFTER = 64;

    private static final String PIN = "PIN ";
    private static final String MOVE = "MOVE ";

    /**
     * One direct child of the selected group.
     *
     * @param id The child's channel UUID
     * @param canHoldNotes True for a track that takes notes and is not itself a group
     * @param hasDrumMachine True when the fixed positions on the child hold a Drum Machine
     */
    public record Child (String id, boolean canHoldNotes, boolean hasDrumMachine) { }

    private final CursorTrack selection;
    private final TrackBank rows;
    private final Track [] rowParents = new Track [CHILDREN];
    private final DrumMachines [] rowMachines = new DrumMachines [CHILDREN];
    private final CursorTrack target;
    private final Track targetParent;
    private String groupId = "";
    private String childId = "";
    private String submitted = "";
    private boolean wasEngaged;
    private int waited;

    /**
     * Install the child rows and the proxy. Must run during extension initialization.
     *
     * @param host The controller host
     * @param selection The private selection-following track
     */
    public GroupChildTarget (final ControllerHost host, final CursorTrack selection)
    {
        this.selection = selection;
        selection.exists ().markInterested ();
        selection.channelId ().markInterested ();
        selection.isGroup ().markInterested ();

        this.rows = selection.createTrackBank (CHILDREN, 0, 0, false);
        this.rows.itemCount ().markInterested ();
        for (int i = 0; i < CHILDREN; i++)
        {
            final Track row = this.rows.getItemAt (i);
            row.exists ().markInterested ();
            row.channelId ().markInterested ();
            row.canHoldNoteData ().markInterested ();
            row.isGroup ().markInterested ();
            this.rowParents[i] = parentOf (row);
            // Asked only whether a machine exists, so the deeper-machine banks are left out.
            this.rowMachines[i] = new DrumMachines (host, row, false);
        }

        this.target = host.createCursorTrack ("PULL_PADS_GROUP_CHILD", "Pull Pads Group Child", 0, 0, false);
        this.target.exists ().markInterested ();
        this.target.channelId ().markInterested ();
        this.target.isPinned ().markInterested ();
        this.targetParent = parentOf (this.target);
    }

    private static Track parentOf (final Track track)
    {
        final Track parent = track.createParentTrack (0, 0);
        parent.exists ().markInterested ();
        parent.channelId ().markInterested ();
        return parent;
    }

    /** The permanent proxy. It names a pads target only while {@link #engaged()}. */
    public Track target () { return this.target; }

    /**
     * The selected group's first direct children in order, or none while the selection is not a
     * group. A track row still showing a child of an earlier selection empties the whole answer.
     */
    public List<Child> children ()
    {
        final String group = this.selectedGroupId ();
        if (group.isEmpty ()) return List.of ();
        final List<Child> found = new ArrayList<> ();
        for (int i = 0; i < CHILDREN; i++)
        {
            final Track row = this.rows.getItemAt (i);
            if (!row.exists ().get ()) continue;
            final String id = row.channelId ().get ();
            if (id == null || id.isBlank () || id.equals (group)) continue;
            final boolean nestedGroup = row.isGroup ().get ();
            if (!nestedGroup && !childOf (this.rowParents[i], group)) return List.of ();
            found.add (new Child (id, !nestedGroup && row.canHoldNoteData ().get (), !this.rowMachines[i].machines ().isEmpty ()));
        }
        return found;
    }

    /** The selected group has more direct children than are read. */
    public boolean limited ()
    {
        // The count includes the group's own master row.
        return !this.selectedGroupId ().isEmpty () && this.rows.itemCount ().get () - 1 > CHILDREN;
    }

    /**
     * Ask for the proxy to be on one child of one group, or for nothing with empty arguments.
     * Repeat the call every refresh: it moves the proxy only when the group is selected, the
     * child is one of its track rows, and the proxy is not yet observed there. Each call submits
     * at most one step, chosen from what the host shows, and the next waits for its read-back.
     *
     * @param groupId The channel UUID of the group that must be selected
     * @param childId The channel UUID of the wanted child
     */
    public void request (final String groupId, final String childId)
    {
        this.groupId = groupId;
        this.childId = childId;
        final boolean engaged = this.engaged ();
        if (engaged != this.wasEngaged)
        {
            this.wasEngaged = engaged;
            this.trace (engaged ? "ENGAGED" : "DISENGAGED");
        }
        final String wanted = groupId + "/" + childId;
        if (childId.isEmpty () || !groupId.equals (this.selectedGroupId ()) || engaged)
        {
            this.submitted = engaged ? MOVE + wanted : "";
            this.waited = 0;
            return;
        }
        final Track row = this.row (childId);
        if (row == null) return;
        final String step = this.target.exists ().get () && !this.target.isPinned ().get () ? PIN : MOVE;
        if ((step + wanted).equals (this.submitted) && ++this.waited < RESUBMIT_AFTER) return;
        this.submitted = step + wanted;
        this.waited = 0;
        this.trace (step);
        if (PIN.equals (step))
            this.target.isPinned ().set (true);
        else
            this.target.selectChannel (row);
    }

    /** One line for the opt-in selection diagnostics: the step, and where the host shows the proxy. */
    private void trace (final String event)
    {
        if (!SelectionDebug.recording ()) return;
        SelectionDebug.record ("PADS_CHILD", event + " group=" + this.groupId + " child=" + this.childId + " proxy=" +
            (this.target.exists ().get () ? this.target.channelId ().get () : "none") + " pinned=" + this.target.isPinned ().get () + " parent=" +
            (this.targetParent.exists ().get () ? this.targetParent.channelId ().get () : "none"));
    }

    /** The proxy is observed on the requested child of the group that is selected now. */
    public boolean engaged ()
    {
        return !this.childId.isEmpty () && this.groupId.equals (this.selectedGroupId ()) && this.target.exists ().get () &&
            this.target.isPinned ().get () && this.childId.equals (this.target.channelId ().get ()) && childOf (this.targetParent, this.groupId);
    }

    private String selectedGroupId ()
    {
        if (!this.selection.exists ().get () || !this.selection.isGroup ().get ()) return "";
        final String id = this.selection.channelId ().get ();
        return id == null ? "" : id;
    }

    private Track row (final String id)
    {
        for (int i = 0; i < CHILDREN; i++)
        {
            final Track row = this.rows.getItemAt (i);
            if (row.exists ().get () && id.equals (row.channelId ().get ()) && !row.isGroup ().get () && !id.equals (this.groupId) &&
                childOf (this.rowParents[i], this.groupId)) return row;
        }
        return null;
    }

    private static boolean childOf (final Track parent, final String groupId)
    {
        return parent.exists ().get () && groupId.equals (parent.channelId ().get ());
    }
}
