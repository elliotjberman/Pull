// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import de.mossgrabers.pull.core.api.effect.DeviceEffect.Property;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The device the controller follows: the one selected in Bitwig, or the one it is pinned to.
 *
 * @param location Where it sits, including the devices beside it; without a track nothing was observed yet
 * @param on Everything that is switched on
 * @param nested Whether it sits inside another device
 * @param pages Names of all parameter pages
 * @param chains Names of the chains inside it, such as Pre FX
 * @param parameterOwnerId Who owns the knobs of this device and page; blank until they are ready
 */
public record SelectedDeviceSnapshot (DeviceLocation location, Set<Property> on, boolean nested, boolean hasLayers,
                                      List<String> pages, int selectedPage, List<String> chains, String parameterOwnerId)
{
    private static final SelectedDeviceSnapshot EMPTY = new SelectedDeviceSnapshot (new DeviceLocation ("", List.of (), -1), Set.of (), false, false, List.of (), -1, List.of (), "");

    public SelectedDeviceSnapshot
    {
        Objects.requireNonNull (location, "location");
        on = Set.copyOf (on);
        pages = List.copyOf (pages);
        chains = List.copyOf (chains);
        Objects.requireNonNull (parameterOwnerId, "parameterOwnerId");
    }

    public static SelectedDeviceSnapshot empty () { return EMPTY; }

    /** Whether a device is selected. Deleting it leaves the devices beside it in the chain with none selected. */
    public boolean exists () { return this.location.index () >= 0; }
}
