// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;

/**
 * One observed track in the controller model's bounded current bank.
 *
 * @param track Shared track identity and mixer state
 * @param groupExpanded True if a group shows its children
 * @param vuLeft Normalized left level
 * @param vuRight Normalized right level
 * @param monitorMode Configured monitor mode
 * @param monitoring True if the track is effectively monitoring, including through automatic mode
 */
public record CurrentTrackSnapshot (SessionTrackSnapshot track, boolean groupExpanded, double vuLeft, double vuRight, TrackMonitorMode monitorMode, boolean monitoring)
{
    /** Create a track with monitoring off. */
    public CurrentTrackSnapshot (final SessionTrackSnapshot track, final boolean groupExpanded, final double vuLeft, final double vuRight)
    {
        this (track, groupExpanded, vuLeft, vuRight, TrackMonitorMode.OFF, false);
    }

    public CurrentTrackSnapshot
    {
        track = Objects.requireNonNull (track, "track");
        monitorMode = Objects.requireNonNull (monitorMode, "monitorMode");
        if (!Double.isFinite (vuLeft) || !Double.isFinite (vuRight) || vuLeft < 0 || vuLeft > 1 || vuRight < 0 || vuRight > 1)
            throw new IllegalArgumentException ("track VU values must be normalized");
        if (!track.exists () && (groupExpanded || vuLeft != 0 || vuRight != 0 || monitorMode != TrackMonitorMode.OFF || monitoring))
            throw new IllegalArgumentException ("unavailable tracks cannot contain state");
    }

    public static CurrentTrackSnapshot empty ()
    {
        return new CurrentTrackSnapshot (SessionTrackSnapshot.empty (), false, 0, 0);
    }
}
