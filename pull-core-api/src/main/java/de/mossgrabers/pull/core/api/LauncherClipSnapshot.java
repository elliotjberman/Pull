// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;

import de.mossgrabers.pull.core.api.output.RgbColor;


/**
 * The launcher clip Bitwig shows for the selected track. Positions are in quarter notes from the
 * start of the clip.
 *
 * @param channelId Track holding the clip, or empty while there is no clip
 * @param sceneIndex Launcher slot of the clip on that track
 * @param color Clip color
 * @param loopEnabled Whether the clip loops
 * @param loopStart Start of the loop
 * @param loopLength Length of the loop
 * @param playStart Where the clip starts to play
 * @param playStop Where the clip stops to play when it does not loop
 * @param playing Whether this clip is the one playing on its track
 * @param progress How far playback is, from 0 to 1 in steps of 1/64. It covers a looping clip from its
 *            play start or loop start, whichever is first, to the loop end, and any other clip from
 *            play start to play stop.
 * @param loopCount How many times the playing clip has looped
 */
public record LauncherClipSnapshot (String channelId, int sceneIndex, RgbColor color, boolean loopEnabled, double loopStart, double loopLength, double playStart, double playStop, boolean playing, double progress, int loopCount)
{
    private static final LauncherClipSnapshot EMPTY = new LauncherClipSnapshot ("", 0, new RgbColor (0, 0, 0), false, 0, 0, 0, 0, false, 0, 0);


    /**
     * Validate clip state.
     */
    public LauncherClipSnapshot
    {
        channelId = Objects.requireNonNull (channelId, "channelId");
        color = Objects.requireNonNull (color, "color");
        if (sceneIndex < 0 || loopCount < 0)
            throw new IllegalArgumentException ("sceneIndex and loopCount must not be negative");
        if (!Double.isFinite (loopStart) || !Double.isFinite (loopLength) || !Double.isFinite (playStart) || !Double.isFinite (playStop))
            throw new IllegalArgumentException ("clip positions must be finite");
        if (!(progress >= 0 && progress <= 1))
            throw new IllegalArgumentException ("progress must be between 0 and 1");
    }


    /**
     * Get the state without a clip.
     *
     * @return Empty clip state
     */
    public static LauncherClipSnapshot empty ()
    {
        return EMPTY;
    }


    /**
     * Test whether there is a clip.
     *
     * @return True if there is a clip
     */
    public boolean exists ()
    {
        return !this.channelId.isBlank ();
    }
}
