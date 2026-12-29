// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import java.util.List;
import java.util.Objects;

/**
 * Where a device sits. Bitwig gives devices no ID, so this names one only for as long as its track
 * still shows exactly the same chain.
 *
 * @param trackId Channel ID of the track
 * @param chain Names of all devices in the same chain, at most {@link #MAX_DEVICES}
 * @param index The device in that chain, or -1 when the chain does not show it
 */
public record DeviceLocation (String trackId, List<String> chain, int index)
{
    public static final int MAX_DEVICES = 64;

    public DeviceLocation
    {
        Objects.requireNonNull (trackId, "trackId");
        chain = List.copyOf (chain);
        if (chain.size () > MAX_DEVICES || index < -1 || index >= chain.size ())
            throw new IllegalArgumentException ("a device must be inside its chain");
    }

    /** Another device in the same chain. */
    public DeviceLocation sibling (final int other) { return new DeviceLocation (this.trackId, this.chain, other); }

    public boolean sameChain (final DeviceLocation other) { return this.trackId.equals (other.trackId) && this.chain.equals (other.chain); }
}
