// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.data.ICursorDevice;
import de.mossgrabers.framework.daw.data.IItem;
import de.mossgrabers.framework.daw.data.ILayer;
import de.mossgrabers.framework.daw.data.bank.ILayerBank;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot.Layer;
import de.mossgrabers.pull.core.api.TrackMeterSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The layers or drum pads of the selected device, as the installed banks of the model show them. */
final class DeviceLayersHost
{
    private final ICursorDevice device;
    private final IValueChanger valueChanger;
    private final BooleanSupplier metersEnabled;

    DeviceLayersHost (final ICursorDevice device, final IValueChanger valueChanger, final BooleanSupplier metersEnabled)
    {
        this.device = Objects.requireNonNull (device, "device");
        this.valueChanger = Objects.requireNonNull (valueChanger, "valueChanger");
        this.metersEnabled = Objects.requireNonNull (metersEnabled, "metersEnabled");
    }

    DeviceLayersSnapshot snapshot ()
    {
        final ILayerBank bank = this.bank ();
        final List<String> sends = this.existing ().findFirst ().map (layer -> IntStream.range (0, layer.getSendBank ().getPageSize ())
            .mapToObj (layer.getSendBank ()::getItem).filter (IItem::doesExist).map (IItem::getName).toList ()).orElse (List.of ());
        return new DeviceLayersSnapshot (this.device.hasDrumPads (), Math.max (0, bank.getScrollPosition ()), bank.getItemCount (),
            IntStream.range (0, bank.getPageSize ()).mapToObj (bank::getItem).map (this::layer).toList (), sends);
    }

    /** Select a layer, if it is still there. */
    void select (final String id) { this.existing ().filter (layer -> id.equals (layer.getChannelID ())).forEach (ILayer::select); }

    /** Select the first device in a layer, if both are still there. */
    void enter (final String id) { this.existing ().filter (layer -> id.equals (layer.getChannelID ()) && layer.hasDevices ()).forEach (ILayer::enter); }

    /** Select the first layer, unless one is selected. */
    void selectAny ()
    {
        if (this.existing ().noneMatch (ILayer::isSelected))
            this.existing ().findFirst ().ifPresent (ILayer::select);
    }

    void scroll (final int first) { this.bank ().scrollTo (first, false); }

    private ILayerBank bank () { return this.device.hasDrumPads () ? this.device.getDrumPadBank () : this.device.getLayerBank (); }

    private Stream<ILayer> existing ()
    {
        final ILayerBank bank = this.bank ();
        return IntStream.range (0, bank.getPageSize ()).mapToObj (bank::getItem).filter (IItem::doesExist);
    }

    private Layer layer (final ILayer layer)
    {
        if (!layer.doesExist ())
            return Layer.EMPTY;
        final int [] color = layer.getColor ().toIntRGB255 ();
        return new Layer (layer.getChannelID (), layer.getName (), new RgbColor (color[0], color[1], color[2]), layer.isSelected (), layer.isActivated (), layer.hasDevices (),
            this.metersEnabled.getAsBoolean () ? new TrackMeterSnapshot (this.level (layer.getVuLeft ()), this.level (layer.getVuRight ())) : TrackMeterSnapshot.silent ());
    }

    private double level (final int value) { return Math.max (0, Math.min (1, this.valueChanger.toNormalizedValue (value))); }
}
