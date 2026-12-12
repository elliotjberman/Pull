// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerLayoutSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.DrumContextSnapshot;
import de.mossgrabers.pull.core.api.SelectedTrackSnapshot;

/**
 * The one answer to "do the Drum views act on the pads track now?". Each Drum view adds only the
 * state it alone depends on.
 */
final class DrumTarget
{
    private DrumTarget () { }

    /** The Drum layout is engaged on a pads track that can take notes. */
    static boolean engaged (final ControllerSnapshot snapshot)
    {
        final ControllerLayoutSnapshot layout = snapshot.bridge ().layout ();
        final SelectedTrackSnapshot pads = PadsTrack.of (snapshot);
        return layout.drumLayoutActive () && layout.drumControllerEngaged () && pads.exists () && pads.canHoldNotes ();
    }

    /** Engaged, and the observed Drum Machines belong to that same pads-track generation. */
    static boolean machinesObserved (final ControllerSnapshot snapshot)
    {
        final SelectedTrackSnapshot pads = PadsTrack.of (snapshot);
        final DrumContextSnapshot drum = snapshot.bridge ().drum ();
        return engaged (snapshot) && drum.available () && drum.targetGeneration () == pads.generation () && drum.targetChannelId ().equals (pads.channelId ());
    }
}
