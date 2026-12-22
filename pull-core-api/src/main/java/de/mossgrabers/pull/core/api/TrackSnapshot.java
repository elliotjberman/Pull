// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.Objects;


/**
 * Everything Pull can read about one track. It is the same whether the track is the selected one,
 * the one the pads play, or one in a bank, and {@code TrackEffect} can change any of them.
 *
 * @param generation Changes whenever the place this was read from starts showing another track
 * @param channelId Permanent identity of the track, or empty while there is none
 * @param name Track name
 * @param position Position in its bank or group, or {@code -1} while there is no track
 * @param type The kind of track
 * @param exists True if there is a track
 * @param selected True if the track is selected
 * @param groupExpanded True if the track is a group showing its children
 * @param canHoldNotes True if the track can contain notes
 * @param canHoldAudio True if the track can contain audio
 * @param activated False if the track is deactivated
 * @param recordArmed True if armed for recording
 * @param monitorMode The configured monitor mode
 * @param monitoring True if the input is audible now, also through the automatic mode
 * @param muted True if muted
 * @param soloed True if soloed
 * @param mutedBySolo True if another track's solo silences this one
 * @param clipPlaying True if a launcher clip is playing
 * @param color Track color
 */
public record TrackSnapshot (long generation, String channelId, String name, int position, TrackType type, boolean exists, boolean selected, boolean groupExpanded, boolean canHoldNotes, boolean canHoldAudio, boolean activated, boolean recordArmed, TrackMonitorMode monitorMode, boolean monitoring, boolean muted, boolean soloed, boolean mutedBySolo, boolean clipPlaying, RgbColor color)
{
    private static final int           MAX_NAME = 128;
    private static final TrackSnapshot EMPTY    = empty (0);


    /** Validate the description and bound the name. */
    public TrackSnapshot
    {
        Objects.requireNonNull (channelId, "channelId");
        Objects.requireNonNull (type, "type");
        Objects.requireNonNull (monitorMode, "monitorMode");
        Objects.requireNonNull (color, "color");
        name = Objects.requireNonNullElse (name, "");
        if (name.length () > MAX_NAME)
            name = name.substring (0, MAX_NAME);
        if (generation < 0)
            throw new IllegalArgumentException ("generation must not be negative");
        if (exists ? channelId.isBlank () || position < 0 : !channelId.isEmpty () || position != -1)
            throw new IllegalArgumentException ("exactly an existing track has a channel ID and a position");
    }


    /** Get the description of no track. */
    public static TrackSnapshot empty () { return EMPTY; }


    /** Get the description of no track, read from a place that has shown one before. */
    public static TrackSnapshot empty (final long generation)
    {
        return new TrackSnapshot (generation, "", "", -1, TrackType.UNKNOWN, false, false, false, false, false, false, false, TrackMonitorMode.OFF, false, false, false, false, false, new RgbColor (0, 0, 0));
    }


    /** Whether the track is a group. */
    public boolean group () { return this.type == TrackType.GROUP; }
}
