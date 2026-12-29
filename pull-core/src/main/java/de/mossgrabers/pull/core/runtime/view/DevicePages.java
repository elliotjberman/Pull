// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerPageRef;
import de.mossgrabers.pull.core.view.PageId;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The pages about the selected device, and which of them to come back to. */
final class DevicePages
{
    static final ControllerPageRef LIST = LegacyPageAliases.reference (PageId.DEVICES);
    static final ControllerPageRef BANKS = LegacyPageAliases.reference (PageId.DEVICE_BANKS);
    static final ControllerPageRef CHAINS = LegacyPageAliases.reference (PageId.DEVICE_CHAINS);
    private static final List<ControllerPageRef> PARAMETERS = List.of (LIST, BANKS);
    private static final List<ControllerPageRef> LAYERS = Stream.concat (Stream.of ("DEVICE_LAYER", "DEVICE_LAYER_VOLUME", "DEVICE_LAYER_PAN"),
        IntStream.rangeClosed (1, 8).mapToObj (send -> "DEVICE_LAYER_SEND" + send)).map (LegacyPageAliases::resolve).toList ();

    private DevicePages () { }

    /** The device list or the parameter pages, whichever was open last. */
    static ControllerPageRef latest (final PageNavigation pages) { return pages.latestOf (PARAMETERS); }

    /** The layer page that was open last. */
    static ControllerPageRef latestLayers (final PageNavigation pages) { return pages.latestOf (LAYERS); }

    /** Long lists show the eight entries around the selected one. */
    static int firstVisible (final int selected) { return Math.max (0, selected) / 8 * 8; }

    static boolean contains (final ControllerPageRef page) { return PARAMETERS.contains (page) || CHAINS.equals (page) || LAYERS.contains (page); }
}
