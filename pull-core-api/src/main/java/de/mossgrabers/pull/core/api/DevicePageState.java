// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import de.mossgrabers.pull.core.api.output.RgbColor;
import java.util.List;
import java.util.Objects;

/** Bounded observations for the frozen details and Crossfade pages. No layout or actuator authority. */
public record DevicePageState (Kind kind, List<Channel> channels, Channel selectedChannel,
                               List<Send> sends, Selection selection)
    implements ControllerPageDisplayState
{
    public enum Kind { NONE, TRACK_DETAILS, LAYER_DETAILS, CROSSFADE }

    public DevicePageState
    {
        Objects.requireNonNull (kind, "kind");
        channels = window (channels);
        Objects.requireNonNull (selectedChannel, "selectedChannel");
        sends = window (sends);
        Objects.requireNonNull (selection, "selection");
    }

    /** Legacy local selection and physical observations, not successful host writes. */
    public record Selection (boolean drumPadBank, int mixSendOffset, boolean trackPinned, int midiEditChannel)
    {
        public Selection
        {
            if (mixSendOffset < 0 || mixSendOffset > 4 || midiEditChannel < 0 || midiEditChannel > 15)
                throw new IllegalArgumentException ("Invalid observed selection");
        }
        public static Selection empty () { return new Selection (false, 0, false, 0); }
    }

    public record Channel (boolean exists, String id, String name, String type, RgbColor color,
                           boolean selected, boolean active, boolean muted, boolean soloed,
                           boolean armed, boolean monitor, boolean autoMonitor, boolean groupExpanded,
                           double vuLeft, double vuRight)
    {
        public Channel
        {
            id = text (id); name = text (name); type = text (type);
            Objects.requireNonNull (color, "color");
            normalized (vuLeft); normalized (vuRight);
        }
        public static Channel empty () { return new Channel (false, "", "", "UNKNOWN", new RgbColor (0, 0, 0), false, false, false, false, false, false, false, false, 0, 0); }
    }

    public record Send (boolean exists, String name, int position, boolean enabled)
    {
        public Send { name = text (name); }
    }

    public static DevicePageState empty () { return new DevicePageState (Kind.NONE, List.of (), Channel.empty (), List.of (), Selection.empty ()); }

    private static <T> List<T> window (final List<T> values)
    {
        final List<T> result = List.copyOf (values);
        if (result.size () > 8) throw new IllegalArgumentException ("Observed window exceeds eight slots");
        return result;
    }

    private static String text (final String value)
    {
        Objects.requireNonNull (value, "text");
        if (value.length () > 1024) throw new IllegalArgumentException ("Observed text exceeds transport capacity");
        return value;
    }
    private static void normalized (final double value)
    {
        if (!Double.isFinite (value) || value < 0 || value > 1) throw new IllegalArgumentException ("Expected normalized observation");
    }
}
