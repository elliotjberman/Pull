// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import de.mossgrabers.pull.core.api.output.RgbColor;
import java.util.Objects;
import java.util.Optional;

/** The selected launcher slot, in quarter notes. Only the playing slot may carry column progress. */
public record LauncherClipSnapshot (Optional<Target> target, double playStart, double playStop, boolean looped, double loopStart, double loopLength, RgbColor color, Optional<Progress> progress)
{
    private static final LauncherClipSnapshot EMPTY = new LauncherClipSnapshot (Optional.empty (), 0, 0, false, 0, 0, new RgbColor (0, 0, 0), Optional.empty ());

    /** Generation changes on any observed loss of the selected slot or subscription. */
    public record Target (String project, String channelId, int scene, long generation)
    {
        public Target
        {
            if (project.isBlank () || channelId.isBlank () || scene < 0 || generation <= 0)
                throw new IllegalArgumentException ("Invalid launcher clip target");
        }
    }

    /** API 26 reports one of 64 steps through the playable region, plus the completed loop count. */
    public record Progress (int step, int loops)
    {
        public Progress
        {
            if (step < 0 || step >= 64 || loops < 0)
                throw new IllegalArgumentException ("Invalid launcher progress");
        }
    }

    public LauncherClipSnapshot
    {
        Objects.requireNonNull (color);
        Objects.requireNonNull (progress);
        if (target.isEmpty () && progress.isPresent ())
            throw new IllegalArgumentException ("Progress requires a launcher target");
        if (target.isPresent () && (!Double.isFinite (playStart) || !Double.isFinite (playStop) || playStop <= playStart ||
            !Double.isFinite (loopStart) || !Double.isFinite (loopLength) || loopLength <= 0 || !Double.isFinite (loopStart + loopLength)))
            throw new IllegalArgumentException ("Invalid launcher clip range");
    }

    public static LauncherClipSnapshot empty () { return EMPTY; }
}
