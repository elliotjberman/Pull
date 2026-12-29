// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw;

import de.mossgrabers.framework.observer.IObserverManagement;


/**
 * Encapsulates the Mixer instance.
 *
 * @author Jürgen Moßgraber
 */
public interface IMixer extends IObserverManagement
{
    /**
     * Is the clip launcher section visible?
     *
     * @return True if the clip launcher section is visible
     */
    boolean isClipLauncherSectionVisible ();


    /**
     * Is the crossfade section visible?
     *
     * @return True if the crossfade section is visible
     */
    boolean isCrossFadeSectionVisible ();


    /**
     * Is the device section visible?
     *
     * @return True if the device section is visible
     */
    boolean isDeviceSectionVisible ();


    /**
     * Is the IO section visible?
     *
     * @return True if the IO section is visible
     */
    boolean isIoSectionVisible ();


    /**
     * Is the meter section visible?
     *
     * @return True if the meter section is visible
     */
    boolean isMeterSectionVisible ();


    /**
     * Is the send section visible?
     *
     * @return True if the send section is visible
     */
    boolean isSendSectionVisible ();


    /** Submit an absolute native isClipLauncherSectionVisible value. */
    void setClipLauncherSectionVisible (boolean enabled);


    /** Submit an absolute native isIoSectionVisible value. */
    void setIoSectionVisible (boolean enabled);


    /** Submit an absolute native isCrossFadeSectionVisible value. */
    void setCrossFadeSectionVisible (boolean enabled);


    /** Submit an absolute native isDeviceSectionVisible value. */
    void setDeviceSectionVisible (boolean enabled);


    /** Submit an absolute native isMeterSectionVisible value. */
    void setMeterSectionVisible (boolean enabled);


    /** Submit an absolute native isSendSectionVisible value. */
    void setSendSectionVisible (boolean enabled);
}