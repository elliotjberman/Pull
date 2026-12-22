// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;


/**
 * Per-track note-view preference read through the private selection-following target.
 *
 * @param targetChannelId Stable selected-track identity
 * @param trackPosition Selected track's absolute position
 * @param preferredView Explicit stored preference, or {@link ControllerNoteView#NONE}
 * @param drumControllerApplicable Whether the pads track can take notes and has a Drum Machine
 * @param drumSearchLimited Whether aligned drum discovery exhausted a structural or machine window
 * @param padsTrack The track the pads address: the selected track, or the child of the selected
 *        group the shell has engaged for {@link DesiredPadsTarget}. Its channel identity fences
 *        drum state and the note route. Empty when not published.
 * @param groupChildren The selected group's first direct children, or empty for another track
 */
public record NoteViewSnapshot (String targetChannelId, int trackPosition, ControllerNoteView preferredView, boolean drumControllerApplicable, boolean drumSearchLimited, SelectedTrackSnapshot padsTrack, GroupChildrenSnapshot groupChildren)
{
    public NoteViewSnapshot (final String targetChannelId, final int trackPosition, final ControllerNoteView preferredView, final boolean drumControllerApplicable)
    {
        this (targetChannelId, trackPosition, preferredView, drumControllerApplicable, false);
    }


    /** A note view whose pads address the selected track, without a published pads track. */
    public NoteViewSnapshot (final String targetChannelId, final int trackPosition, final ControllerNoteView preferredView, final boolean drumControllerApplicable, final boolean drumSearchLimited)
    {
        this (targetChannelId, trackPosition, preferredView, drumControllerApplicable, drumSearchLimited, SelectedTrackSnapshot.empty (), GroupChildrenSnapshot.empty ());
    }

    private static final NoteViewSnapshot EMPTY = new NoteViewSnapshot ("", -1, ControllerNoteView.NONE, false);


    /** Validate the target-fenced preference. */
    public NoteViewSnapshot
    {
        targetChannelId = Objects.requireNonNull (targetChannelId, "targetChannelId");
        if (trackPosition < -1)
            throw new IllegalArgumentException ("trackPosition must be -1 or greater");
        preferredView = Objects.requireNonNull (preferredView, "preferredView");
        padsTrack = Objects.requireNonNull (padsTrack, "padsTrack");
        groupChildren = Objects.requireNonNull (groupChildren, "groupChildren");
    }


    /** Get unavailable preference state. */
    public static NoteViewSnapshot empty ()
    {
        return EMPTY;
    }
}
