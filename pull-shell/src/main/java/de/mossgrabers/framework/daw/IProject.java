// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw;

import de.mossgrabers.framework.daw.data.bank.IParameterBank;
import de.mossgrabers.framework.observer.IObserverManagement;
import de.mossgrabers.framework.parameter.IParameter;


/**
 * Interface to a DAW project.
 *
 * @author Jürgen Moßgraber
 */
public interface IProject extends IObserverManagement
{
    /**
     * Get the name of the active project.
     *
     * @return The name
     */
    String getName ();


    /**
     * Get a stable identity for the currently selected project tab when available.
     *
     * @return Stable identity, or an empty string
     */
    default String getIdentity ()
    {
        return "";
    }


    /**
     * Switch to the previous open project.
     */
    void previous ();


    /**
     * Switch to the next open project.
     */
    void next ();


    /**
     * Creates a new empty scene as the last scene in the project.
     *
     * @since API version 13
     */
    void createScene ();


    /**
     * Creates a new scene (using an existing empty scene if possible) from the clips that are
     * currently playing in the clip launcher.
     */
    void createSceneFromPlayingLauncherClips ();


    /**
     * Returns true if the project was modified and needs to be saved.
     *
     * @return True if it needs to be saved
     */
    boolean isDirty ();


    /**
     * Save the current project.
     */
    void save ();


    /**
     * Show the load project dialog.
     */
    void load ();


    /**
     * Get the cue mix parameter.
     *
     * @return The cue mix parameter
     */
    IParameter getCueMixParameter ();


    /**
     * Get the cue volume parameter.
     *
     * @return The cue volume parameter
     */
    IParameter getCueVolumeParameter ();


    /**
     * Get the project wide parameter bank.
     *
     * @return The bank
     */
    IParameterBank getParameterBank ();
}
