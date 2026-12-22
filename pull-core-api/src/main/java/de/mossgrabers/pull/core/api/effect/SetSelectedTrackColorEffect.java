// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.output.RgbColor;
import java.util.Objects;

/** Set the color of the exact track observed as selected. */
public record SetSelectedTrackColorEffect (String channelId, RgbColor color) implements CoreEffect
{
    public SetSelectedTrackColorEffect
    {
        Objects.requireNonNull (channelId, "channelId");
        Objects.requireNonNull (color, "color");
        if (channelId.isBlank ())
            throw new IllegalArgumentException ("invalid selected-track color target");
    }
}
