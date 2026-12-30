// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerPageRef;
import de.mossgrabers.pull.core.api.ParameterBankId;
import de.mossgrabers.pull.core.api.SelectedDeviceSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.view.PageId;

import java.util.List;

/** The pages about the selected device, and which of them to come back to. */
final class DevicePages
{
    static final ControllerPageRef LIST = LegacyPageAliases.reference (PageId.DEVICES);
    static final ControllerPageRef BANKS = LegacyPageAliases.reference (PageId.DEVICE_BANKS);
    static final ControllerPageRef CHAINS = LegacyPageAliases.reference (PageId.DEVICE_CHAINS);
    private static final List<ControllerPageRef> PARAMETERS = List.of (LIST, BANKS);
    private static final List<ControllerPageRef> LAYERS = LayerMixView.BANKS.stream ().map (DevicePages::layers).toList ();

    private DevicePages () { }

    /** The device list or the parameter pages, whichever was open last. */
    static ControllerPageRef latest (final PageNavigation pages) { return pages.latestOf (PARAMETERS); }

    static ControllerPageRef layers (final ParameterBankId bank) { return LegacyPageAliases.reference (PageId.layer (bank)); }

    /** The layer page that was open last. */
    static ControllerPageRef latestLayers (final PageNavigation pages) { return pages.latestOf (LAYERS); }

    /** From the layers to the device around a nested one, otherwise to the device list, or to the track when there is no device. */
    static List<CoreEffect> leaveLayers (final PageNavigation pages, final PageNavigation.Origin origin, final SelectedDeviceSnapshot device)
    {
        final boolean left = pages.select (origin, !device.exists () ? LegacyPageAliases.reference (PageId.TRACK) : device.nested () ? BANKS : LIST);
        return left && device.exists () ? List.of (new DeviceEffect (device.location (), device.nested () ? Action.SELECT_PARENT : Action.SELECT)) : List.of ();
    }

    /** Long lists show the eight entries around the selected one. */
    static int firstVisible (final int selected) { return Math.max (0, selected) / 8 * 8; }

    static boolean contains (final ControllerPageRef page) { return PARAMETERS.contains (page) || CHAINS.equals (page) || LAYERS.contains (page); }
}
