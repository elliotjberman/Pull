// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.CurrentTrackBankSnapshot;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.TrackType;
import de.mossgrabers.pull.core.api.output.DisplayIcon;
import de.mossgrabers.pull.core.ui.page.TrackFooterPresentation;
import java.util.ArrayList;
import java.util.List;

/** Projects the chosen authoritative bank into footer values without retaining track identities. */
final class TrackFooterProjection
{
    private TrackFooterProjection () { }

    static TrackFooterPresentation currentBank (final CurrentTrackBankSnapshot bank)
    {
        final List<TrackFooterPresentation.Cell> cells = new ArrayList<> (8);
        for (int column = 0; column < bank.tracks ().size (); column++)
        {
            final TrackSnapshot track = bank.tracks ().get (column);
            if (!track.exists ()) continue;
            final DisplayIcon icon = track.selected () && bank.cursorPinned () ? DisplayIcon.PIN : icon (track);
            cells.add (cell (column, track, track.name ().substring (0, Math.min (12, track.name ().length ())), icon));
        }
        return new TrackFooterPresentation (cells);
    }

    private static TrackFooterPresentation.Cell cell (final int column, final TrackSnapshot track, final String name, final DisplayIcon icon)
    {
        return new TrackFooterPresentation.Cell (column, name, icon, track.color (), track.selected (), track.activated (), track.recordArmed ());
    }

    private static DisplayIcon icon (final TrackSnapshot track)
    {
        return switch (track.type ())
        {
            case AUDIO -> DisplayIcon.AUDIO_TRACK;
            case INSTRUMENT -> DisplayIcon.INSTRUMENT_TRACK;
            case HYBRID -> DisplayIcon.HYBRID_TRACK;
            case GROUP -> track.groupExpanded () ? DisplayIcon.GROUP_TRACK_OPEN : DisplayIcon.GROUP_TRACK;
            case EFFECT -> DisplayIcon.RETURN_TRACK;
            case MASTER -> DisplayIcon.MASTER;
            case UNKNOWN -> null;
        };
    }
}
