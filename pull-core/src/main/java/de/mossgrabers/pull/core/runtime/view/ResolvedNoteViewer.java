// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerNoteView;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DesiredNoteInputRoute;
import de.mossgrabers.pull.core.api.NoteViewSnapshot;
import de.mossgrabers.pull.core.api.SelectedTrackSnapshot;

import java.util.Objects;


/** One target-fenced note viewer and the controller mechanisms attached to it. */
record ResolvedNoteViewer (ControllerNoteView layout, DesiredNoteInputRoute noteInputRoute, boolean automaticRollAttached)
{
    /** Resolve the musical lease contributed by a composite lower-half Drum controller. */
    static ResolvedNoteViewer resolveCompositeDrum (final ControllerSnapshot snapshot)
    {
        final SelectedTrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        final NoteViewSnapshot preference = snapshot.bridge ().noteView ();
        final SelectedTrackSnapshot pads = PadsTrack.of (snapshot);
        if (!selected.exists () || !sameTarget (selected, preference) || !pads.canHoldNotes () || !preference.drumControllerApplicable () || PadsTrack.awaitingGroupChild (snapshot))
            return new ResolvedNoteViewer (ControllerNoteView.NONE, DesiredNoteInputRoute.disabled (), false);

        final DesiredNoteInputRoute route = DesiredNoteInputRoute.selectedTrack (pads.generation (), pads.channelId ());
        return new ResolvedNoteViewer (ControllerNoteView.NONE, route, automaticRollAttached (snapshot, preference, ControllerNoteView.NONE));
    }


    static ResolvedNoteViewer resolve (final ControllerSnapshot snapshot, final boolean noteDestinationPending)
    {
        return resolve (snapshot, noteDestinationPending, snapshot.bridge ().noteView ().preferredView ());
    }


    static ResolvedNoteViewer resolve (final ControllerSnapshot snapshot, final boolean noteDestinationPending, final ControllerNoteView preferredView)
    {
        final SelectedTrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        final NoteViewSnapshot preference = snapshot.bridge ().noteView ();
        if (!selected.exists () || !sameTarget (selected, preference))
            return new ResolvedNoteViewer (ControllerNoteView.NONE, DesiredNoteInputRoute.disabled (), false);

        final boolean alignedDrumTarget = preference.drumControllerApplicable ();
        final ControllerNoteView active = ControllerNoteView.fromStableId (snapshot.bridge ().layout ().viewId ());
        final boolean noteViewerVisible = noteDestinationPending || active.isPresent ();
        Objects.requireNonNull (preferredView, "preferredView");
        // A group's child is addressed for its Drum Machine only; it has no layout of its own to prefer.
        final SelectedTrackSnapshot pads = PadsTrack.of (snapshot);
        final ControllerNoteView layout;
        if (!noteViewerVisible || PadsTrack.awaitingGroupChild (snapshot))
            layout = ControllerNoteView.NONE;
        else if (PadsTrack.onGroupChild (snapshot))
            layout = pads.canHoldNotes () && alignedDrumTarget ? ControllerNoteView.DRUM_PAD : ControllerNoteView.NONE;
        else
            layout = resolveLayout (pads, preferredView, alignedDrumTarget);
        final DesiredNoteInputRoute noteInputRoute = layout.isPresent () && pads.canHoldNotes () ? DesiredNoteInputRoute.selectedTrack (pads.generation (), pads.channelId ()) : DesiredNoteInputRoute.disabled ();
        return new ResolvedNoteViewer (layout, noteInputRoute, automaticRollAttached (snapshot, preference, layout));
    }


    private static ControllerNoteView resolveLayout (final SelectedTrackSnapshot selected, final ControllerNoteView preferred, final boolean drumReady)
    {
        if (preferred == ControllerNoteView.DRUM_PAD && selected.canHoldNotes () && drumReady)
            return preferred;
        if (preferred == ControllerNoteView.CLIP_LENGTH && selected.canHoldAudio ())
            return preferred;
        if (preferred.isPresent () && preferred != ControllerNoteView.DRUM_PAD && preferred != ControllerNoteView.CLIP_LENGTH && selected.canHoldNotes ())
            return preferred;
        if (selected.canHoldNotes ())
            return drumReady ? ControllerNoteView.DRUM_PAD : ControllerNoteView.PLAY;
        return selected.canHoldAudio () ? ControllerNoteView.CLIP_LENGTH : ControllerNoteView.NONE;
    }


    private static boolean sameTarget (final SelectedTrackSnapshot selected, final NoteViewSnapshot preference)
    {
        return selected.generation () == preference.targetGeneration () && selected.channelId ().equals (preference.targetChannelId ()) && selected.position () == preference.trackPosition ();
    }


    private static boolean automaticRollAttached (final ControllerSnapshot snapshot, final NoteViewSnapshot preference, final ControllerNoteView layout)
    {
        return preference.drumControllerApplicable () && snapshot.bridge ().layout ().drumLayoutActive () && snapshot.bridge ().layout ().drumControllerEngaged () && (!layout.isPresent () || layout == ControllerNoteView.DRUM_PAD);
    }
}
