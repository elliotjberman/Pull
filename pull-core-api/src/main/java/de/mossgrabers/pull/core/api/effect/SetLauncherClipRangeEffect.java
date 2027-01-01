// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

import java.util.Objects;


/**
 * Make the selected track's launcher clip loop and play exactly one range. Nothing happens when
 * Bitwig shows a different clip by then.
 *
 * @param channelId Track holding the clip
 * @param sceneIndex Launcher slot of the clip on that track
 * @param start Start of the range in quarter notes
 * @param length Length of the range in quarter notes
 */
public record SetLauncherClipRangeEffect (String channelId, int sceneIndex, double start, double length) implements CoreEffect
{
    /**
     * Validate the range.
     */
    public SetLauncherClipRangeEffect
    {
        if (Objects.requireNonNull (channelId, "channelId").isBlank () || sceneIndex < 0)
            throw new IllegalArgumentException ("A clip range requires an exact clip");
        if (!Double.isFinite (start) || start < 0 || !Double.isFinite (length) || length <= 0)
            throw new IllegalArgumentException ("A clip range must start at or after 0 and have a length");
    }
}
