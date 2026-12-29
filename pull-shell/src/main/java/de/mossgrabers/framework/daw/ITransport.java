// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw;

import de.mossgrabers.framework.observer.IObserverManagement;
import de.mossgrabers.framework.parameter.IParameter;


/**
 * Interface to the Transport instance.
 *
 * @author Jürgen Moßgraber
 */
public interface ITransport extends IObserverManagement
{
    /**
     * Start the playback.
     */
    void play ();


    /**
     * Returns true if playing.
     *
     * @return True if playing
     */
    boolean isPlaying ();


    /**
     * Stop the playback.
     */
    void stop ();


    /**
     * Stops the playback and moves the play position to the start of the arrangement.
     */
    void stopAndRewind ();


    /**
     * Toggle arranger recording.
     */
    void toggleRecording ();


    /**
     * Set arranger recording absolutely.
     *
     * @param enabled True to enable arranger recording
     */
    void setRecording (boolean enabled);


    /**
     * Returns true if arranger recording is enabled.
     *
     * @return True if arranger recording is enabled
     */
    boolean isRecording ();


    /**
     * Returns true if arranger overdub is enabled.
     *
     * @return True if arranger overdub is enabled
     */
    boolean isArrangerOverdub ();


    /**
     * Set arranger overdub absolutely.
     *
     * @param enabled True to enable arranger overdub
     */
    void setArrangerOverdub (boolean enabled);


    /**
     * Returns true if clip launcher overdub is enabled.
     *
     * @return True if clip launcher overdub is enabled
     */
    boolean isLauncherOverdub ();


    /**
     * Set if the clip launcher overdub is enabled.
     *
     * @param on True if clip launcher overdub is enabled
     */
    void setLauncherOverdub (boolean on);


    /**
     * Toggle if the clip launcher overdub is enabled.
     */
    void toggleLauncherOverdub ();


    /**
     * Returns true if the metronome is on.
     *
     * @return True if the metronome is on
     */
    boolean isMetronomeOn ();


    /**
     * Toggle the metronome on/off.
     */
    void toggleMetronome ();


    /**
     * Disable/enables the metronome.
     *
     * @param on Turn on if true
     */
    void setMetronome (boolean on);


    /**
     * Get the metronome volume parameter.
     *
     * @return The metronome volume parameter
     */
    IParameter getMetronomeVolumeParameter ();


    /**
     * Dis-/enable the arranger loop.
     *
     * @param on True if on
     */
    void setLoop (boolean on);


    /**
     * Toggle the arranger loop.
     */
    void toggleLoop ();


    /**
     * Returns true if the arranger loop is on.
     *
     * @return True if on
     */
    boolean isLoop ();


    /**
     * Returns true if writing arranger automation is on.
     *
     * @return True if writing arranger automation is on
     */
    boolean isWritingArrangerAutomation ();


    /**
     * Toggles the arranger automation write enabled state of the transport.
     */
    void toggleWriteArrangerAutomation ();


    /**
     * Get the default formatted play position (Minutes, Seconds, ...).
     *
     * @return The formatted text
     */
    String getPositionText ();


    /**
     * Get the play position formatted as measures and beats.
     *
     * @return The formatted text
     */
    String getBeatText ();


    /**
     * Set the transport playback position to the given beat time value.
     *
     * @param beats The new playback position in beats
     */
    void setPosition (double beats);


    /**
     * Get the transport playback position.
     *
     * @return The playback position in beats
     */
    double getPosition ();


    /**
     * Changes the play position.
     *
     * @param increase If true move to the right otherwise left
     * @param slow Change slowly
     */
    void changePosition (boolean increase, boolean slow);


    /**
     * Get the loop start position formatted as measures and beats.
     *
     * @return The formatted text
     */
    String getLoopStartBeatText ();


    /**
     * Changes the loop start position.
     *
     * @param increase If true move to the right otherwise left
     * @param slow Change slowly
     */
    void changeLoopStart (boolean increase, boolean slow);


    /**
     * Get the loop length formatted as measures and beats.
     *
     * @return The formatted text
     */
    String getLoopLengthBeatText ();


    /**
     * Changes the loop length position.
     *
     * @param increase If true move to the right otherwise left
     * @param slow Change slowly
     */
    void changeLoopLength (boolean increase, boolean slow);


    /**
     * Toggle punch-in enabled in the transport.
     */
    void togglePunchIn ();


    /**
     * Is punch-out enabled in the transport?
     */
    void togglePunchOut ();


    /**
     * Tap the tempo.
     */
    void tapTempo ();


    /**
     * Changes the tempo.
     *
     * @param increase True to increase otherwise decrease
     * @param slow Change slowly
     */
    void changeTempo (boolean increase, boolean slow);


    /**
     * Set the tempo.
     *
     * @param tempo The tempo in BPM
     */
    void setTempo (double tempo);


    /**
     * Get the tempo.
     *
     * @return The tempo in BPM
     */
    double getTempo ();


    /**
     * Format the tempo with 2 fractions.
     *
     * @param tempo The tempo to format
     * @return The formatted tempo
     */
    String formatTempo (double tempo);


    /**
     * Specifies if this value should be indicated as mapped.
     *
     * @param isTouched True if touched
     */
    void setTempoIndication (boolean isTouched);


    /**
     * Get the numerator of the time signature.
     *
     * @return The numerator
     */
    int getNumerator ();


    /**
     * Get the denominator of the time signature.
     *
     * @return The denominator
     */
    int getDenominator ();


    /**
     * Get the quarters per measure calculated from the numerator and denominator.
     *
     * @return The quarters per measure.
     */
    int getQuartersPerMeasure ();


    /**
     * Is the fill mode active?
     *
     * @return True if active
     */
    boolean isFillModeActive ();


    /**
     * Set the fill mode active.
     *
     * @param isActive True to activate
     */
    void setFillModeActive (boolean isActive);


    /**
     * Toggle the fill mode.
     */
    void toggleFillModeActive ();
}
