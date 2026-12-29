// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw;

import de.mossgrabers.framework.observer.IObserverManagement;
import de.mossgrabers.framework.parameter.IParameter;


/**
 * Interface to the application.
 *
 * @author Jürgen Moßgraber
 */
public interface IApplication extends IObserverManagement
{
    /** The panel layout Arrange. */
    String PANEL_LAYOUT_ARRANGE = "ARRANGE";
    /** The panel layout Mix. */
    String PANEL_LAYOUT_MIX     = "MIX";
    /** The panel layout Edit. */
    String PANEL_LAYOUT_EDIT    = "EDIT";


    /**
     * Creates a new audio track.
     */
    void addAudioTrack ();


    /**
     * Creates a new effect track.
     */
    void addEffectTrack ();


    /**
     * Creates a new instrument track.
     */
    void addInstrumentTrack ();


    /**
     * Switches the user interface to the panel layout with the given name.
     *
     * @param panelLayout The name of the new panel layout (ARRANGE, MIX, EDIT)
     */
    void setPanelLayout (final String panelLayout);


    /**
     * Returns the active panel layout (ARRANGE, MIX or EDIT).
     *
     * @return (ARRANGE, MIX or EDIT)
     */
    String getPanelLayout ();


    /**
     * Check if there is an action to undo.
     *
     * @return True if there is an action to undo
     */
    boolean canUndo ();


    /**
     * Sends an undo command to the DAW.
     */
    void undo ();


    /**
     * Check if there is an action to redo.
     *
     * @return True if there is an action to redo
     */
    boolean canRedo ();


    /**
     * Sends a redo command to the DAW.
     */
    void redo ();


    /**
     * Deletes the selected items in the DAW if applicable.
     */
    void deleteSelection ();


    /**
     * Toggles the visibility of the note editor panel.
     */
    void toggleNoteEditor ();


    /**
     * Toggles the visibility of the automation editor panel.
     */
    void toggleAutomationEditor ();


    /**
     * Toggles the visibility of the device chain panel.
     */
    void toggleDevices ();


    /**
     * Toggles the visibility of the inspector panel.
     */
    void toggleInspector ();


    /**
     * Toggles the visibility of the mixer panel.
     */
    void toggleMixer ();


    /**
     * Toggles between full screen and windowed user interface.
     */
    void toggleFullScreen ();


    /**
     * Returns whether the current project's audio engine is active.
     *
     * @return True if active
     */
    boolean isEngineActive ();


    /**
     * Sets whether the active project's audio engine is active.
     *
     * @param active Current project's engine active.
     */
    void setEngineActive (final boolean active);


    /**
     * Zoom out in the arranger.
     */
    void zoomOut ();


    /**
     * Zoom in in the arranger.
     */
    void zoomIn ();


    /**
     * Get the zoom parameter.
     *
     * @return The parameter
     */
    IParameter getZoomParameter ();


    /**
     * Decrease the track height.
     */
    void decTrackHeight ();


    /**
     * Increase the track height.
     */
    void incTrackHeight ();


    /**
     * Slices the currently selected audio clip to a new sampler instance.
     */
    void sliceToSampler ();


    /**
     * Slices the currently selected audio clip to a new drum machine instance.
     */
    void sliceToDrumMachine ();


    /**
     * Invokes the action for the given action identifier.
     *
     * @param id the action identifier string, must not be `null`
     */
    void invokeAction (String id);
}