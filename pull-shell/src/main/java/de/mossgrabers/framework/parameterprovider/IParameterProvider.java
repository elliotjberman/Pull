// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.parameterprovider;

import de.mossgrabers.framework.observer.IParametersAdjustObserver;
import de.mossgrabers.framework.parameter.IParameter;


/**
 * Interface to get a number of parameters.
 *
 * @author Jürgen Moßgraber
 */
public interface IParameterProvider
{
    /**
     * Get the number of available parameters.
     *
     * @return The number of available parameters
     */
    int size ();


    /**
     * Get a parameter
     *
     * @param index The index of the parameter
     * @return The parameter
     */
    IParameter get (int index);


    /**
     * Registers a parameters adjustment observer.
     *
     * @param observer The observer to register
     */
    void addParametersObserver (IParametersAdjustObserver observer);


    /**
     * Unregisters a parameters adjustment observer.
     *
     * @param observer The observer to unregister
     */
    void removeParametersObserver (IParametersAdjustObserver observer);
}
