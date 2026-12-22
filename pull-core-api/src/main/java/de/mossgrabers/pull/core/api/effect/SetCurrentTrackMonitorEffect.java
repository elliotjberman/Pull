// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.CurrentTrackTarget;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import java.util.Objects;

/** An absolute monitor-mode write on an observed current-bank track. */
public record SetCurrentTrackMonitorEffect (CurrentTrackTarget target, TrackMonitorMode mode) implements CoreEffect
{
    public SetCurrentTrackMonitorEffect
    {
        target = Objects.requireNonNull (target, "target");
        mode = Objects.requireNonNull (mode, "mode");
    }
}
