// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw.data;

import com.bitwig.extension.controller.api.PinnableCursorDevice;

import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.ModelSetup;
import de.mossgrabers.framework.daw.data.ICursorDevice;


/**
 * Proxy to the Bitwig Cursor device.
 *
 * @author Jürgen Moßgraber
 */
public class CursorDeviceImpl extends SpecificDeviceImpl implements ICursorDevice
{
    private final PinnableCursorDevice cursorDevice;


    /**
     * Constructor.
     *
     * @param host The host
     * @param valueChanger The value changer
     * @param cursorDevice The cursor device
     * @param modelSetup The model setup
     */
    public CursorDeviceImpl (final IHost host, final IValueChanger valueChanger, final PinnableCursorDevice cursorDevice, final ModelSetup modelSetup)
    {
        super (host, valueChanger, cursorDevice, modelSetup);

        this.cursorDevice = cursorDevice;
    }


    /** {@inheritDoc} */
    @Override
    public void selectChannel ()
    {
        this.cursorDevice.channel ().selectInEditor ();
    }


    /**
     * Get the Bitwig cursor device.
     *
     * @return The cursor device
     */
    public PinnableCursorDevice getCursorDevice ()
    {
        return this.cursorDevice;
    }


    /** {@inheritDoc} */
    @Override
    public void selectParent ()
    {
        this.cursorDevice.selectParent ();
    }
}
