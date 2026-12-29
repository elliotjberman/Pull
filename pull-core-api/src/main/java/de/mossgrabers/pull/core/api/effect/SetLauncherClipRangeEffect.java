// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import java.util.Objects;

/** Set the loop and play range of one observed launcher clip, in quarter notes. */
public record SetLauncherClipRangeEffect (LauncherClipSnapshot.Target target, double start, double length) implements CoreEffect
{
    public SetLauncherClipRangeEffect
    {
        Objects.requireNonNull (target);
        if (start < 0 || length <= 0 || !Double.isFinite (start + length))
            throw new IllegalArgumentException ("Invalid launcher clip range");
    }
}
