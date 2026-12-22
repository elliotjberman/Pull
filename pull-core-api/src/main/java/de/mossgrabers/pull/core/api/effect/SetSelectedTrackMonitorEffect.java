// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.TrackMonitorMode;

import java.util.Objects;

/**
 * Request an absolute monitoring mode on the selected target observed in a snapshot.
 *
 * @param channelId Required stable channel identity
 * @param mode Desired monitoring mode
 */
public record SetSelectedTrackMonitorEffect (String channelId, TrackMonitorMode mode) implements CoreEffect
{
    /**
     * Validate the effect.
     */
    public SetSelectedTrackMonitorEffect
    {
        channelId = Objects.requireNonNull (channelId, "channelId");
        if (channelId.isBlank ())
            throw new IllegalArgumentException ("channelId must not be blank");
        mode = Objects.requireNonNull (mode, "mode");
    }
}
