// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import com.bitwig.extension.controller.api.CursorRemoteControlsPage;
import com.bitwig.extension.controller.api.Device;
import com.bitwig.extension.controller.api.DeviceBank;
import com.bitwig.extension.controller.api.InsertionPoint;
import com.bitwig.extension.controller.api.PinnableCursorDevice;
import com.bitwig.extension.controller.api.SettableBooleanValue;
import de.mossgrabers.framework.daw.data.bank.ILayerBank;
import de.mossgrabers.pull.core.api.DeviceLocation;
import de.mossgrabers.pull.core.api.SelectedDeviceSnapshot;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Property;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The selected device and up to {@link DeviceLocation#MAX_DEVICES} devices of its chain. Bitwig has no
 * device IDs, so a change is dropped unless the same track still shows the same chain.
 */
final class SelectedDeviceHost
{
    private final PinnableCursorDevice selected;
    private final CursorRemoteControlsPage pages;
    private final ILayerBank layers;
    private final DeviceBank chain;


    /** Only during initialization: this creates the device bank and all observers. */
    SelectedDeviceHost (final PinnableCursorDevice selected, final CursorRemoteControlsPage pages, final ILayerBank layers)
    {
        this.selected = Objects.requireNonNull (selected, "selected");
        this.pages = Objects.requireNonNull (pages, "pages");
        this.layers = Objects.requireNonNull (layers, "layers");
        this.chain = selected.createSiblingsDeviceBank (DeviceLocation.MAX_DEVICES);
        for (int index = 0; index < DeviceLocation.MAX_DEVICES; index++)
        {
            final Device device = this.chain.getItemAt (index);
            device.exists ().markInterested ();
            device.name ().markInterested ();
            device.position ().markInterested ();
        }
        selected.exists ().markInterested ();
        selected.position ().markInterested ();
        selected.channel ().channelId ().markInterested ();
        selected.isEnabled ().markInterested ();
        selected.isExpanded ().markInterested ();
        selected.isRemoteControlsSectionVisible ().markInterested ();
        selected.isPinned ().markInterested ();
        selected.isWindowOpen ().markInterested ();
        selected.isNested ().markInterested ();
        selected.hasLayers ().markInterested ();
        selected.slotNames ().markInterested ();
        pages.pageNames ().markInterested ();
        pages.selectedPageIndex ().markInterested ();
    }


    /** Leave deactivated devices out of the chain, as the user's setting asks. */
    void setSkipDeactivated (final boolean skip)
    {
        this.chain.setSkipDisabledItems (skip);
    }


    SelectedDeviceSnapshot snapshot (final String parameterOwnerId)
    {
        final DeviceLocation location = this.location ();
        if (location.index () < 0)
            return new SelectedDeviceSnapshot (location, Set.of (), false, false, List.of (), -1, List.of (), "");
        final Set<Property> on = EnumSet.noneOf (Property.class);
        for (final Property property: Property.values ())
        {
            if (this.value (this.selected, property).get ())
                on.add (property);
        }
        return new SelectedDeviceSnapshot (location, on, this.selected.isNested ().get (), this.selected.hasLayers ().get (), Arrays.asList (this.pages.pageNames ().get ()),
            this.pages.selectedPageIndex ().get (), Arrays.asList (this.selected.slotNames ().get ()), parameterOwnerId);
    }


    void apply (final DeviceEffect effect)
    {
        final DeviceLocation now = this.location ();
        final DeviceLocation target = effect.device ();
        if (!now.sameChain (target) || needsSelection (effect.change ()) && now.index () != target.index ())
            return;
        final Device device = this.chain.getItemAt (target.index ());
        switch (effect.change ())
        {
            case DeviceEffect.Switch (final Property property, final boolean on) -> this.value (device, property).set (on);
            case DeviceEffect.SelectPage (final int page) -> this.pages.selectedPageIndex ().set (page);
            case DeviceEffect.EnterChain (final String name) -> this.selected.selectFirstInSlot (name);
            case final DeviceEffect.Action action -> this.perform (action, device, target);
        }
    }


    /** A bank slot can hold another device by now, so the position decides which one is selected. */
    private DeviceLocation location ()
    {
        final String trackId = this.selected.channel ().channelId ().get ();
        final boolean exists = this.selected.exists ().get ();
        final int position = this.selected.position ().get ();
        final List<String> names = new ArrayList<> ();
        int index = -1;
        for (int slot = 0; slot < DeviceLocation.MAX_DEVICES; slot++)
        {
            final Device device = this.chain.getItemAt (slot);
            if (!device.exists ().get ())
                break;
            if (exists && device.position ().get () == position)
                index = slot;
            names.add (device.name ().get ());
        }
        return new DeviceLocation (trackId == null ? "" : trackId, names, index);
    }


    /** Bitwig offers these only for the device it follows, not for the ones beside it. */
    private static boolean needsSelection (final DeviceEffect.Change change)
    {
        return switch (change)
        {
            case DeviceEffect.Switch (final Property property, final boolean on) -> property == Property.PINNED;
            case final DeviceEffect.Action action -> action == DeviceEffect.Action.SELECT_PARENT || action == DeviceEffect.Action.SELECT_LAYER;
            case final DeviceEffect.SelectPage page -> true;
            case final DeviceEffect.EnterChain enter -> true;
        };
    }


    private SettableBooleanValue value (final Device device, final Property property)
    {
        return switch (property)
        {
            case ENABLED -> device.isEnabled ();
            case EXPANDED -> device.isExpanded ();
            case PARAMETERS_VISIBLE -> device.isRemoteControlsSectionVisible ();
            case PINNED -> this.selected.isPinned ();
            case WINDOW_OPEN -> device.isWindowOpen ();
        };
    }


    private void perform (final DeviceEffect.Action action, final Device device, final DeviceLocation target)
    {
        switch (action)
        {
            case SELECT -> device.selectInEditor ();
            case DUPLICATE -> device.afterDeviceInsertionPoint ().copyDevices (device);
            case REMOVE -> device.deleteObject ();
            case MOVE_LEFT ->
            {
                if (target.index () > 0)
                    this.swap (target.index () - 1, device.afterDeviceInsertionPoint ());
            }
            case MOVE_RIGHT ->
            {
                if (target.index () + 1 < target.chain ().size ())
                    this.swap (target.index () + 1, device.beforeDeviceInsertionPoint ());
            }
            case SELECT_PARENT -> this.selected.selectParent ();
            case SELECT_LAYER ->
            {
                if (this.layers.getSelectedItem ().isEmpty ())
                    this.layers.getItem (0).select ();
            }
        }
    }


    /** The neighbour moves to the other side, so its old slot then holds the device that was asked to move. */
    private void swap (final int neighbour, final InsertionPoint otherSide)
    {
        final Device slot = this.chain.getItemAt (neighbour);
        otherSide.moveDevices (slot);
        slot.selectInEditor ();
    }
}
