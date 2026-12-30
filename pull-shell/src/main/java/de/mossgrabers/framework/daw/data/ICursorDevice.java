// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.data;

/**
 * Interface to the Cursor device.
 *
 * @author Jürgen Moßgraber
 */
public interface ICursorDevice extends ISpecificDevice
{
    /**
     * Select the parent of the device.
     */
    void selectParent ();
}
