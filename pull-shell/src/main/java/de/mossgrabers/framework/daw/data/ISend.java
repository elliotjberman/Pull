// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.data;

import de.mossgrabers.framework.parameter.IParameter;


/**
 * Interface to a send.
 *
 * @author Jürgen Moßgraber
 */
public interface ISend extends IParameter
{
    /**
     * Returns true if the send is enabled.
     *
     * @return True if enabled
     */
    boolean isEnabled ();


    /** Set the absolute enabled state. */
    void setEnabled (boolean enabled);
}