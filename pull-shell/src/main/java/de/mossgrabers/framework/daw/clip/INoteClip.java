// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.clip;


import de.mossgrabers.framework.daw.data.IPinnable;


/**
 * Interface to a clip, which contains note data.
 *
 * @author Jürgen Moßgraber
 */
public interface INoteClip extends IClip, IPinnable
{
    /**
     * Get the row of notes.
     *
     * @return The row of notes
     */
    int getNumRows ();


    /**
     * Get the index of the current step
     *
     * @return The index of the current step
     */
    int getCurrentStep ();


    /**
     * Set the length of a step.
     *
     * @param length The length
     */
    void setStepLength (double length);


    /**
     * Get the length of a step.
     *
     * @return The length
     */
    double getStepLength ();


    /**
     * Get the state of a step.
     *
     * @param position The position of the note
     * @return The step info
     */
    IStepInfo getStep (NotePosition position);

    /** Last subscribed host read-back, independent of the legacy editable working copy. */
    default IStepInfo getObservedStep (final NotePosition position)
    {
        return de.mossgrabers.framework.daw.data.empty.EmptyStepInfo.INSTANCE;
    }

    /**
     * Toggle a note at a step.
     *
     * @param position The position of the note
     * @param velocity The velocity of the note
     */
    void toggleStep (NotePosition position, int velocity);


    /**
     * Set a note at a step.
     *
     * @param position The position of the note
     * @param velocity The velocity of the note
     * @param duration The length of the note
     */
    void setStep (NotePosition position, int velocity, double duration);


    /**
     * Set a step and copy all data from the given note step.
     *
     * @param position The position of the note
     * @param noteStep The note step
     */
    void setStep (NotePosition position, IStepInfo noteStep);


    /**
     * Clear a note at a step.
     *
     * @param position The position of the note
     */
    void clearStep (NotePosition position);


    /**
     * If there is a note started at this position, it will update the mute state of the note.
     *
     * @param position The position of the note
     * @param isMuted Is the note muted?
     */
    void updateStepMuteState (NotePosition position, boolean isMuted);


    /**
     * If there is a note started at this position, it will update the duration of the note.
     *
     * @param position The position of the note
     * @param duration The new length of the note
     */
    void updateStepDuration (NotePosition position, double duration);


    /**
     * If there is a note started at this position, it will update the velocity of the note.
     *
     * @param position The position of the note
     * @param velocity The velocity of the note
     */
    void updateStepVelocity (NotePosition position, double velocity);


    /**
     * If there is a note started at this position, it will update the gain of the note.
     *
     * @param position The position of the note
     * @param gain The gain to set
     */
    void updateStepGain (NotePosition position, double gain);


    /**
     * If there is a note started at this position, it will update the on/off state of the chance of
     * the note.
     *
     * @param position The position of the note
     * @param isEnabled True to enabled
     */
    void updateStepIsChanceEnabled (NotePosition position, boolean isEnabled);


    /**
     * If there is a note started at this position, it will update the on/off state of occurrence of
     * the note.
     *
     * @param position The position of the note
     * @param isEnabled True to enabled
     */
    void updateStepIsOccurrenceEnabled (NotePosition position, boolean isEnabled);


    /**
     * If there is a note started at this position, it will update the on/off state of the
     * recurrence of the note.
     *
     * @param position The position of the note
     * @param isEnabled True to enabled
     */
    void updateStepIsRecurrenceEnabled (NotePosition position, boolean isEnabled);


    /**
     * If there is a note started at this position, it will update the recurrence mask of the note.
     *
     * @param position The position of the note
     * @param mask The recurrence mask to set
     */
    void updateStepRecurrenceMask (NotePosition position, int mask);


    /**
     * If there is a note started at this position, it will update the given step of recurrence mask
     * of the note by toggling it on/off.
     *
     * @param position The position of the note
     * @param step The step to set (0-7)
     */
    default void updateStepRecurrenceMaskToggleBit (final NotePosition position, final int step)
    {
        final IStepInfo stepInfo = this.getStep (position);
        if (stepInfo.getState () == StepState.OFF)
            return;
        int mask = stepInfo.getRecurrenceMask ();
        final int bitVal = 1 << step;
        if ((mask & bitVal) > 0)
            mask &= ~bitVal;
        else
            mask |= bitVal;
        this.updateStepRecurrenceMask (position, mask);
    }


    /**
     * If there is a note started at this position, it will update the on/off state of repeat of the
     * note.
     *
     * @param position The position of the note
     * @param isEnabled True to enabled
     */
    void updateStepIsRepeatEnabled (NotePosition position, boolean isEnabled);


    /**
     * If there is a note started at this position, it will update the repeat count of the note.
     *
     * @param position The position of the note
     * @param value The value
     */
    void updateStepRepeatCount (NotePosition position, int value);


    /**
     * Clear a row (note).
     *
     * @param channel The MIDI channel
     * @param row The row to clear
     */
    void clearRow (int channel, int row);


    /**
     * Clear a column (all notes at a step).
     *
     * @param channel The MIDI channel
     * @param column The column to clear
     */
    void clearColumn (int channel, int column);


    /**
     * Does the row contain any notes?
     *
     * @param channel The MIDI channel
     * @param row The row
     * @return True if it contains at least one note
     */
    boolean hasRowData (int channel, int row);


    /**
     * Does the step contain any notes?
     *
     * @param channel The MIDI channel
     * @param column The column
     * @return True if it contains at least one note
     */
    boolean hasColumnData (int channel, int column);


    /**
     * Get the lowest row (note) which contains data, ignores the MIDI channel.
     *
     * @return The lowest row or -1 if all rows are empty
     */
    int getLowestRowWithData ();


    /**
     * Get the highest row (note) which contains data, ignores the MIDI channel.
     *
     * @return The highest row or -1 if all rows are empty
     */
    int getHighestRowWithData ();


    /**
     * Get the lowest row (note) which contains data.
     *
     * @param channel The MIDI channel
     * @return The lowest row or -1 if all rows are empty
     */
    int getLowestRowWithData (int channel);


    /**
     * Get the highest row (note) which contains data.
     *
     * @param channel The MIDI channel
     * @return The highest row or -1 if all rows are empty
     */
    int getHighestRowWithData (int channel);


    /**
     * Scroll the clip view to the given page. Depends on the number of the steps of a page.
     *
     * @param page The page to select
     */
    void scrollToPage (int page);


    /**
     * Get the edit page.
     *
     * @return The edit page
     */
    int getEditPage ();


    /**
     * Scroll the steps one page backwards.
     */
    void scrollStepsPageBackwards ();


    /**
     * Scroll the steps one page forwards.
     */
    void scrollStepsPageForward ();


    /**
     * Value that reports if the note grid steps can be scrolled backwards.
     *
     * @return True if it can be scrolled
     */
    boolean canScrollStepsBackwards ();


    /**
     * Value that reports if the note grid steps can be scrolled forwards.
     *
     * @return True if it can be scrolled
     */
    boolean canScrollStepsForwards ();


    /**
     * Get the range of the transpose attribute.
     *
     * @return The range of the transpose attribute e.g. 96.0 for [-96,96]
     */
    double getStepTransposeRange ();
}
