// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectPage;

import java.util.List;
import java.util.Set;

/**
 * Left and right on the Device pages. On the device list they go to the next eight devices, and with
 * Shift move the selected one; on the other pages they go to the next eight parameter pages.
 */
final class DeviceNavigationView extends NavigationView
{
    private final boolean devices;

    DeviceNavigationView (final boolean devices)
    {
        super (Horizontal.INERT);
        this.devices = devices;
    }

    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CURRENT_TRACK_BANK, BridgeSubscription.SELECTED_DEVICE); }

    @Override
    List<CoreEffect> horizontal (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        if (!this.canGo (right, shift, snapshot))
            return List.of ();
        final var device = snapshot.bridge ().selectedDevice ();
        final var location = device.location ();
        if (!this.devices)
            return List.of (new DeviceEffect (location, new SelectPage (Math.min (device.pages ().size () - 1, device.selectedPage () + (right ? 8 : -8)))));
        if (shift)
            return List.of (new DeviceEffect (location, right ? Action.MOVE_RIGHT : Action.MOVE_LEFT));
        return List.of (new DeviceEffect (location.sibling (DevicePages.firstVisible (location.index ()) + (right ? 8 : -8)), Action.SELECT));
    }

    @Override
    boolean canGo (final boolean right, final boolean shift, final ControllerSnapshot snapshot)
    {
        final var device = snapshot.bridge ().selectedDevice ();
        final int selected = this.devices ? device.location ().index () : device.selectedPage ();
        final int count = this.devices ? device.location ().chain ().size () : device.pages ().size ();
        if (!device.exists () || selected < 0)
            return false;
        if (this.devices && shift)
            return right ? selected < count - 1 : selected > 0;
        return right ? DevicePages.firstVisible (selected) + 8 < count : selected >= 8;
    }
}
