// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw.data.bank;

import com.bitwig.extension.controller.api.DeviceLayer;
import com.bitwig.extension.controller.api.DeviceLayerBank;

import de.mossgrabers.bitwig.framework.daw.data.LayerImpl;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.data.ILayer;
import de.mossgrabers.framework.daw.data.bank.ILayerBank;


/**
 * Encapsulates the data of a layer bank.
 *
 * @author Jürgen Moßgraber
 */
public class LayerBankImpl extends AbstractChannelBankImpl<DeviceLayerBank, ILayer> implements ILayerBank
{
    /**
     * Constructor.
     *
     * @param host The DAW host
     * @param valueChanger The value changer
     * @param layerBank The layer bank
     * @param numLayers The number of layers in the page of the bank
     * @param numSends The number of sends
     */
    public LayerBankImpl (final IHost host, final IValueChanger valueChanger, final DeviceLayerBank layerBank, final int numLayers, final int numSends)
    {
        super (host, valueChanger, layerBank, numLayers, 0, numSends);

        if (this.bank.isEmpty ())
            return;

        final DeviceLayerBank deviceLayerBank = this.bank.get ();
        for (int i = 0; i < this.getPageSize (); i++)
        {
            final DeviceLayer deviceLayer = deviceLayerBank.getItemAt (i);
            final LayerImpl layerImpl = new LayerImpl (this, this.host, this.valueChanger, deviceLayer, i, this.numSends);
            this.items.add (layerImpl);

            final int index = i;
            layerImpl.getDeviceChain ().addIsSelectedInEditorObserver (isSelected -> this.notifySelectionObservers (index, isSelected));
        }
    }


    /** {@inheritDoc} */
    @Override
    public void enableObservers (final boolean enable)
    {
        super.enableObservers (enable);

        for (int i = 0; i < this.getPageSize (); i++)
            this.getItem (i).enableObservers (enable);
    }


    /** {@inheritDoc} */
    @Override
    public void setIndication (final boolean enable)
    {
        // Not supported
    }
}
