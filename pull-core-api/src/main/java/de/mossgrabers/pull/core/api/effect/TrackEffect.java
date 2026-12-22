// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.Objects;

/**
 * One change to one track, named by the permanent channel ID that every track snapshot carries.
 *
 * <p>It does not matter how the track was found: any change works on any track the controller can
 * see. The shell applies it to whatever live proxy shows that track at that moment, and does
 * nothing if none does. Like every effect it is a request; only a later snapshot shows the result.</p>
 */
public record TrackEffect (String channelId, Change change) implements CoreEffect
{
    public TrackEffect
    {
        Objects.requireNonNull (channelId, "channelId");
        Objects.requireNonNull (change, "change");
        if (channelId.isBlank ())
            throw new IllegalArgumentException ("a track change must name a track");
    }

    /** What to change. */
    public sealed interface Change permits Switch, Color, Action { }

    /** Turn a property on or off. */
    public record Switch (Property property, boolean on) implements Change
    {
        public Switch { Objects.requireNonNull (property, "property"); }
    }

    /** Give the track a color. */
    public record Color (RgbColor color) implements Change
    {
        public Color { Objects.requireNonNull (color, "color"); }
    }

    public enum Property
    {
        ACTIVATED,
        GROUP_EXPANDED,
        RECORD_ARMED,
        /** Input monitoring; either value also leaves the automatic mode. */
        MONITORING,
        MUTED,
        SOLOED
    }

    public enum Action implements Change
    {
        SELECT,
        DUPLICATE,
        REMOVE,
        /** Let Bitwig decide when to monitor the input. */
        MONITOR_AUTOMATICALLY,
        STOP,
        /** Stop without waiting for the launch quantization. */
        STOP_IMMEDIATELY,
        RETURN_TO_ARRANGEMENT,
        /** Go to the first child, selecting the group first if needed. Does nothing while the track cursor is pinned elsewhere. */
        ENTER_GROUP,
        /** Create and launch a clip of the configured default length. Does nothing unless the track cursor is on this track. */
        CREATE_NEW_CLIP
    }
}
