// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw;

import de.mossgrabers.framework.observer.IObserverManagement;


/**
 * Interface to the Arranger.
 *
 * @author Jürgen Moßgraber
 */
public interface IArranger extends IObserverManagement
{
    /**
     * Are the cue markers visible?
     *
     * @return True if cue markers are visible
     */
    boolean areCueMarkersVisible ();


    /**
     * Is playback follow enabled?.
     *
     * @return True if playback follows
     */
    boolean isPlaybackFollowEnabled ();


    /**
     * Are double track heights enabled?.
     *
     * @return True if double row track height is enabled
     */
    boolean hasDoubleRowTrackHeight ();


    /**
     * Is the clip launcher visible?
     *
     * @return True if the clip launcher is visible
     */
    boolean isClipLauncherVisible ();


    /**
     * Is the timeline visible?
     *
     * @return True if the timeline is visible?
     */
    boolean isTimelineVisible ();


    /**
     * Is the IO section visible?
     *
     * @return True if the IO section is visible
     */
    boolean isIoSectionVisible ();


    /**
     * Are effect tracks visible?
     *
     * @return True if effect tracks are visible
     */
    boolean areEffectTracksVisible ();


    /** Submit an absolute native isClipLauncherVisible value. */
    void setClipLauncherVisible (boolean enabled);


    /** Submit an absolute native isIoSectionVisible value. */
    void setIoSectionVisible (boolean enabled);


    /** Submit an absolute native areCueMarkersVisible value. */
    void setCueMarkersVisible (boolean enabled);


    /** Submit an absolute native isTimelineVisible value. */
    void setTimelineVisible (boolean enabled);


    /** Submit an absolute native areEffectTracksVisible value. */
    void setEffectTracksVisible (boolean enabled);


    /** Submit an absolute native isPlaybackFollowEnabled value. */
    void setPlaybackFollowEnabled (boolean enabled);


    /** Submit an absolute native hasDoubleRowTrackHeight value. */
    void setDoubleRowTrackHeight (boolean enabled);
}