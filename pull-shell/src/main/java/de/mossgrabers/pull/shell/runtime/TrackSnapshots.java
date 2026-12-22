// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.TrackType;


/** Reads the full description of a track shown in a bank. */
final class TrackSnapshots
{
    private TrackSnapshots () { }


    static TrackSnapshot capture (final ITrack track, final long generation)
    {
        if (!track.doesExist () || track.getChannelID ().isBlank () || track.getPosition () < 0)
            return TrackSnapshot.empty (generation);
        return new TrackSnapshot (
            generation,
            track.getChannelID (),
            track.getName (),
            track.getPosition (),
            track.isGroup () ? TrackType.GROUP : TrackType.of (track.getType ().name ()),
            true,
            track.isSelected (),
            track.isGroupExpanded (),
            track.canHoldNotes (),
            track.canHoldAudioData (),
            track.isActivated (),
            track.isRecArm (),
            track.getMonitorMode (),
            track.isMonitor (),
            track.isMute (),
            track.isSolo (),
            track.isMutedBySolo (),
            track.isPlaying (),
            SessionBankHost.toRgb (track.getColor ()));
    }
}
