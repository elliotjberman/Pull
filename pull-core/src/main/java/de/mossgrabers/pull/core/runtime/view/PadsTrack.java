// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DesiredPadsTarget;
import de.mossgrabers.pull.core.api.NoteViewSnapshot;
import de.mossgrabers.pull.core.api.SelectedTrackSnapshot;

/**
 * The track the pads address. It is the selected track, except while the shell reports that it
 * has engaged a child of the selected group. Drum state, the note route and pad gestures are
 * fenced by this track's identity; mixer, Session and transport keep using the selected track.
 */
final class PadsTrack
{
    private PadsTrack () { }

    /** The pads track the shell published for this selection, else the selected track. */
    static SelectedTrackSnapshot of (final ControllerSnapshot snapshot)
    {
        final SelectedTrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        final NoteViewSnapshot note = snapshot.bridge ().noteView ();
        final SelectedTrackSnapshot pads = note.padsTrack ();
        final boolean published = selected.exists () && pads.exists () && selected.generation () == note.targetGeneration () && selected.channelId ().equals (note.targetChannelId ());
        return published ? pads : selected;
    }

    /** The pads address a child of the selected group rather than the selected track. */
    static boolean onGroupChild (final ControllerSnapshot snapshot)
    {
        final SelectedTrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        return selected.exists () && selected.group () && !of (snapshot).channelId ().equals (selected.channelId ());
    }

    /**
     * A child of the selected group is wanted and the shell has not engaged it. Bitwig reports
     * that a group takes notes, so until then the group must not be given the layout and the
     * note route that are about to belong to the child.
     */
    static boolean awaitingGroupChild (final ControllerSnapshot snapshot)
    {
        final DesiredPadsTarget wanted = GroupPadsTargetView.choose (snapshot);
        return wanted.active () && !wanted.childId ().equals (of (snapshot).channelId ());
    }
}
