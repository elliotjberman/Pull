// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.ClipLocation;

import java.util.Objects;

/**
 * One change to one launcher slot in the visible Session window. The shell looks the slot up when
 * it applies the change and does nothing if it is not there any more. Like every effect it is a
 * request; only a later snapshot shows the result.
 */
public record ClipEffect (ClipLocation clip, Change change) implements CoreEffect
{
    public ClipEffect
    {
        Objects.requireNonNull (clip, "clip");
        Objects.requireNonNull (change, "change");
    }

    /** What to change. */
    public sealed interface Change permits Action, Create, CopyFrom { }

    /** Create an empty clip in an empty slot. */
    public record Create (int beats) implements Change
    {
        public Create
        {
            if (beats <= 0)
                throw new IllegalArgumentException ("a clip needs a length");
        }
    }

    /** Replace the content of the slot with a copy of another clip, which must be visible too. */
    public record CopyFrom (ClipLocation source) implements Change
    {
        public CopyFrom { Objects.requireNonNull (source, "source"); }
    }

    public enum Action implements Change
    {
        LAUNCH,
        LAUNCH_ALTERNATIVE,
        /** Let go of a launched clip, in the way it was launched. Does nothing if it was not launched. */
        RELEASE,
        SELECT,
        REMOVE,
        RECORD,
        BROWSE
    }
}
