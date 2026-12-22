// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;


/**
 * Complete replayable ownership of the permanent controller note input.
 *
 * @param active True when the note input must target the authoritative selected track
 * @param targetChannelId Stable selected-target channel identity that authorized the route
 */
public record DesiredNoteInputRoute (boolean active, String targetChannelId)
{
    private static final DesiredNoteInputRoute DISABLED = new DesiredNoteInputRoute (false, "");


    /** Validate route ownership and target identity. */
    public DesiredNoteInputRoute
    {
        targetChannelId = Objects.requireNonNull (targetChannelId, "targetChannelId");
        if (active && targetChannelId.isBlank ())
            throw new IllegalArgumentException ("An active note-input route requires a target identity");
        if (!active && !targetChannelId.isEmpty ())
            throw new IllegalArgumentException ("A disabled note-input route must not retain a target identity");
    }


    /**
     * Target the permanent note input at one authoritative selected-track observation.
     *
     * @param targetChannelId Stable selected-target channel identity
     * @return Active selected-track routing
     */
    public static DesiredNoteInputRoute selectedTrack (final String targetChannelId)
    {
        return new DesiredNoteInputRoute (true, targetChannelId);
    }


    /**
     * Do not route the permanent note input through the controller-owned selected-track path.
     *
     * @return Disabled route
     */
    public static DesiredNoteInputRoute disabled ()
    {
        return DISABLED;
    }
}
