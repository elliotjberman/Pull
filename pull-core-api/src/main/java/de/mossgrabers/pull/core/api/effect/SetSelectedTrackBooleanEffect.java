// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

import java.util.Objects;

/**
 * Request an absolute boolean state on the selected target observed in a snapshot.
 *
 * @param channelId Required stable channel identity
 * @param property Property to set
 * @param enabled Desired state
 */
public record SetSelectedTrackBooleanEffect (String channelId, SelectedTrackBoolean property, boolean enabled) implements CoreEffect
{
    /**
     * Validate the effect.
     */
    public SetSelectedTrackBooleanEffect
    {
        channelId = Objects.requireNonNull (channelId, "channelId");
        if (channelId.isBlank ())
            throw new IllegalArgumentException ("channelId must not be blank");
        property = Objects.requireNonNull (property, "property");
    }
}
