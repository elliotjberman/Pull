// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw.data;

import java.util.ArrayList;
import java.util.List;

import com.bitwig.extension.controller.api.CursorRemoteControlsPage;
import com.bitwig.extension.controller.api.Device;

import de.mossgrabers.bitwig.framework.daw.data.bank.DrumPadBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.LayerBankImpl;
import de.mossgrabers.bitwig.framework.daw.data.bank.ParameterBankImpl;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.ModelSetup;
import de.mossgrabers.framework.daw.data.AbstractItemImpl;
import de.mossgrabers.framework.daw.data.ISpecificDevice;
import de.mossgrabers.framework.daw.data.bank.IDrumPadBank;
import de.mossgrabers.framework.daw.data.bank.ILayerBank;
import de.mossgrabers.framework.daw.data.bank.IParameterBank;
import de.mossgrabers.framework.observer.IValueObserver;


/**
 * Encapsulates the data of a drum machine device.
 *
 * @author Jürgen Moßgraber
 */
public class SpecificDeviceImpl extends AbstractItemImpl implements ISpecificDevice
{
    protected final Device                      device;
    private final IParameterBank                parameterBank;
    private final ILayerBank                    layerBank;
    private final IDrumPadBank                  drumPadBank;
    private final List<IValueObserver<Boolean>> hasDrumPadsObservers = new ArrayList<> ();


    /**
     * Constructor.
     *
     * @param host The host
     * @param valueChanger The value changer
     * @param device The device to encapsulate
     * @param modelSetup The model setup
     */
    public SpecificDeviceImpl (final IHost host, final IValueChanger valueChanger, final Device device, final ModelSetup modelSetup)
    {
        this (host, valueChanger, device, modelSetup.getNumSends (), modelSetup.getNumParamPages (), modelSetup.getNumParams (), modelSetup.getNumDeviceLayers (), modelSetup.getNumDrumPadLayers ());
    }


    /**
     * Constructor.
     *
     * @param host The host
     * @param valueChanger The value changer
     * @param device The device to encapsulate
     * @param numSends The number of sends
     * @param numParamPages The number of parameter pages
     * @param numParams The number of parameters
     * @param numDeviceLayers The number of layers
     * @param numDrumPadLayers The number of drum pad layers
     */
    public SpecificDeviceImpl (final IHost host, final IValueChanger valueChanger, final Device device, final int numSends, final int numParamPages, final int numParams, final int numDeviceLayers, final int numDrumPadLayers)
    {
        super (-1);

        this.device = device;
        this.device.exists ().markInterested ();
        this.device.position ().markInterested ();
        this.device.name ().markInterested ();
        this.device.isNested ().markInterested ();
        this.device.hasDrumPads ().markInterested ();
        this.device.hasLayers ().markInterested ();

        final int checkedNumParamPages = numParamPages >= 0 ? numParamPages : 8;
        final int checkedNumParams = numParams >= 0 ? numParams : 8;
        final int checkedNumDeviceLayers = numDeviceLayers >= 0 ? numDeviceLayers : 8;
        final int checkedNumDrumPadLayers = numDrumPadLayers >= 0 ? numDrumPadLayers : 16;

        if (checkedNumParams > 0)
        {
            final CursorRemoteControlsPage remoteControlsPage = this.device.createCursorRemoteControlsPage (checkedNumParams);
            this.parameterBank = new ParameterBankImpl (host, valueChanger, remoteControlsPage, checkedNumParamPages, checkedNumParams);
        }
        else
            this.parameterBank = null;

        // Monitor the layers of a container device (if any)
        this.layerBank = new LayerBankImpl (host, valueChanger, checkedNumDeviceLayers > 0 ? this.device.createLayerBank (checkedNumDeviceLayers) : null, this.device.createCursorLayer (), checkedNumDeviceLayers, numSends);

        // Monitor the drum pad layers of a container device (if any)
        this.drumPadBank = new DrumPadBankImpl (host, valueChanger, checkedNumDrumPadLayers > 0 ? this.device.createDrumPadBank (checkedNumDrumPadLayers) : null, checkedNumDrumPadLayers, numSends);
        this.drumPadBank.setIndication (false);

        this.device.hasDrumPads ().addValueObserver (this::callbackHasDrumPads);
    }


    /** {@inheritDoc} */
    @Override
    public void enableObservers (final boolean enable)
    {
        Util.setIsSubscribed (this.device.exists (), enable);
        Util.setIsSubscribed (this.device.position (), enable);
        Util.setIsSubscribed (this.device.name (), enable);
        Util.setIsSubscribed (this.device.isNested (), enable);
        Util.setIsSubscribed (this.device.hasDrumPads (), enable);
        Util.setIsSubscribed (this.device.hasLayers (), enable);

        if (this.parameterBank != null)
            this.parameterBank.enableObservers (enable);
        this.layerBank.enableObservers (enable);
        this.drumPadBank.enableObservers (enable);
    }


    /** {@inheritDoc} */
    @Override
    public boolean doesExist ()
    {
        return this.device.exists ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public int getPosition ()
    {
        return this.device.position ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public String getName ()
    {
        return this.device.name ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public String getName (final int limit)
    {
        return this.device.name ().getLimited (limit);
    }


    /** {@inheritDoc} */
    @Override
    public void addNameObserver (final IValueObserver<String> observer)
    {
        this.device.name ().addValueObserver (observer::update);
    }


    /** {@inheritDoc} */
    @Override
    public void select ()
    {
        this.device.selectInEditor ();
    }


    /** {@inheritDoc} */
    @Override
    public String getID ()
    {
        return "";
    }


    /** {@inheritDoc} */
    @Override
    public boolean isNested ()
    {
        return this.device.isNested ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public boolean hasDrumPads ()
    {
        return this.device.hasDrumPads ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void addHasDrumPadsObserver (final IValueObserver<Boolean> observer)
    {
        this.hasDrumPadsObservers.add (observer);
    }


    /** {@inheritDoc} */
    @Override
    public boolean hasLayers ()
    {
        return this.device.hasLayers ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public IParameterBank getParameterBank ()
    {
        return this.parameterBank;
    }


    /** {@inheritDoc} */
    @Override
    public ILayerBank getLayerBank ()
    {
        return this.layerBank;
    }


    /** {@inheritDoc} */
    @Override
    public IDrumPadBank getDrumPadBank ()
    {
        return this.drumPadBank;
    }


    private void callbackHasDrumPads (final boolean hasDrumPads)
    {
        final Boolean v = Boolean.valueOf (hasDrumPads);
        this.hasDrumPadsObservers.forEach (observer -> observer.update (v));
    }
}
