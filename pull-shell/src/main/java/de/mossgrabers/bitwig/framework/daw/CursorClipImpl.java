// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import java.util.function.Supplier;

import com.bitwig.extension.controller.api.ControllerHost;
import com.bitwig.extension.controller.api.Clip;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.NoteStep;
import com.bitwig.extension.controller.api.PinnableCursorClip;
import com.bitwig.extension.controller.api.SettableColorValue;

import de.mossgrabers.bitwig.framework.daw.data.Util;
import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.clip.INoteClip;
import de.mossgrabers.framework.daw.clip.IStepInfo;
import de.mossgrabers.framework.daw.clip.NotePosition;
import de.mossgrabers.framework.daw.clip.StepState;
import de.mossgrabers.framework.daw.constants.TransportConstants;
import de.mossgrabers.framework.daw.data.empty.EmptyStepInfo;


/**
 * Proxy to the Bitwig Cursor clip.
 *
 * @author Jürgen Moßgraber
 */
public class CursorClipImpl implements INoteClip
{
    /** The range of the transpose attribute. */
    private static final double      TRANSPOSE_RANGE = 96.0;

    private final IHost              host;
    private final IValueChanger      valueChanger;
    private final int                numSteps;
    private final int                numRows;

    private final IStepInfo [] [] [] launcherData;
    // Preserve the last host value only where a legacy edit has changed its working copy.
    private final java.util.Map<Integer, IStepInfo> observedBeforeEdits = new java.util.LinkedHashMap<> ();

    private final NoteCopyHost noteCopies;
    private final PinnableCursorClip launcherClip;
    private int                      editPage        = 0;
    private double                   stepLength;
    private long targetRevision;



    /**
     * Constructor.
     *
     * @param host The host
     * @param controllerHost The native host for initialization-owned copy cursors
     * @param cursorTrack The cursor track
     * @param valueChanger The value changer
     * @param numSteps The number of steps of the clip to monitor
     * @param numRows The number of note rows of the clip to monitor
     * @param projectIdentity The observed document identity for pending-copy validation
     */
    public CursorClipImpl (final IHost host, final ControllerHost controllerHost, final CursorTrack cursorTrack, final IValueChanger valueChanger, final int numSteps, final int numRows, final Supplier<String> projectIdentity)
    {
        this.host = host;
        this.valueChanger = valueChanger;

        this.numSteps = numSteps;
        this.numRows = numRows;
        this.stepLength = 1.0 / 4.0; // 16th

        this.launcherData = new IStepInfo [16] [this.numSteps] [];

        // TODO Bugfix required: https://github.com/teotigraphix/Framework4Bitwig/issues/140
        this.launcherClip = cursorTrack.createLauncherCursorClip (this.numSteps, this.numRows);

        this.noteCopies = numSteps > 0 && numRows > 0 ? new NoteCopyHost (host, controllerHost, this.launcherClip, "Pull.NoteCopy." + numSteps + "." + numRows, numSteps, numRows, projectIdentity) : null;
        this.launcherClip.getTrack ().channelId ().markInterested ();
        this.launcherClip.clipLauncherSlot ().sceneIndex ().markInterested ();
        this.launcherClip.addNoteStepObserver (this::handleStepData);

        this.launcherClip.exists ().markInterested ();
        this.launcherClip.playingStep ().markInterested ();
        this.launcherClip.getPlayStart ().markInterested ();
        this.launcherClip.getPlayStop ().markInterested ();
        this.launcherClip.getLoopStart ().markInterested ();
        this.launcherClip.getLoopLength ().markInterested ();
        this.launcherClip.isLoopEnabled ().markInterested ();
        this.launcherClip.getShuffle ().markInterested ();
        this.launcherClip.getAccent ().markInterested ();
        this.launcherClip.canScrollStepsBackwards ().markInterested ();
        this.launcherClip.canScrollStepsForwards ().markInterested ();
        this.launcherClip.color ().markInterested ();
        this.launcherClip.isPinned ().markInterested ();

        this.launcherClip.getTrack ().canHoldNoteData ().markInterested ();
        this.launcherClip.getTrack ().channelId ().addValueObserver (value -> this.targetRevision++);
        this.launcherClip.clipLauncherSlot ().sceneIndex ().addValueObserver (value -> this.targetRevision++);
        this.launcherClip.exists ().addValueObserver (value -> this.targetRevision++);
    }


    /** Cancel retained asynchronous copies before the controller exits. */
    public void close ()
    {
        this.targetRevision++;
        if (this.noteCopies != null)
            this.noteCopies.close ();
    }

    /** {@inheritDoc} */
    @Override
    public void enableObservers (final boolean enable)
    {
        Util.setIsSubscribed (this.launcherClip.exists (), enable);
        Util.setIsSubscribed (this.launcherClip.playingStep (), enable);
        Util.setIsSubscribed (this.launcherClip.getPlayStart (), enable);
        Util.setIsSubscribed (this.launcherClip.getPlayStop (), enable);
        Util.setIsSubscribed (this.launcherClip.getLoopStart (), enable);
        Util.setIsSubscribed (this.launcherClip.getLoopLength (), enable);
        Util.setIsSubscribed (this.launcherClip.isLoopEnabled (), enable);
        Util.setIsSubscribed (this.launcherClip.getShuffle (), enable);
        Util.setIsSubscribed (this.launcherClip.getAccent (), enable);
        Util.setIsSubscribed (this.launcherClip.canScrollStepsBackwards (), enable);
        Util.setIsSubscribed (this.launcherClip.canScrollStepsForwards (), enable);
        Util.setIsSubscribed (this.launcherClip.color (), enable);
        Util.setIsSubscribed (this.launcherClip.isPinned (), enable);
        Util.setIsSubscribed (this.launcherClip.getTrack ().canHoldNoteData (), enable);
    }


    /** {@inheritDoc} */
    @Override
    public boolean doesExist ()
    {
        return this.getClip ().exists ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setColor (final ColorEx color)
    {
        this.getClip ().color ().set ((float) color.getRed (), (float) color.getGreen (), (float) color.getBlue ());
    }


    /** {@inheritDoc} */
    @Override
    public ColorEx getColor ()
    {
        final SettableColorValue color = this.getClip ().color ();
        return new ColorEx (color.red (), color.green (), color.blue ());
    }


    /** {@inheritDoc} */
    @Override
    public boolean isPinned ()
    {
        return this.launcherClip.isPinned ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void togglePinned ()
    {
        this.launcherClip.isPinned ().toggle ();
    }


    /** {@inheritDoc} */
    @Override
    public double getPlayStart ()
    {
        return this.getClip ().getPlayStart ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setPlayStart (final double start)
    {
        this.getClip ().getPlayStart ().set (start);
    }


    /** {@inheritDoc} */
    @Override
    public void changePlayStart (final int control, final boolean slow)
    {
        final boolean increase = this.valueChanger.isIncrease (control);
        final double frac = slow ? TransportConstants.INC_FRACTION_TIME_SLOW : TransportConstants.INC_FRACTION_TIME;
        this.getClip ().getPlayStart ().inc (increase ? frac : -frac);
    }


    /** {@inheritDoc} */
    @Override
    public double getPlayEnd ()
    {
        return this.getClip ().getPlayStop ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setPlayEnd (final double end)
    {
        this.getClip ().getPlayStop ().set (end);
    }


    /** {@inheritDoc} */
    @Override
    public void changePlayEnd (final int control, final boolean slow)
    {
        final boolean increase = this.valueChanger.isIncrease (control);
        final double frac = slow ? TransportConstants.INC_FRACTION_TIME_SLOW : TransportConstants.INC_FRACTION_TIME;
        this.getClip ().getPlayStop ().inc (increase ? frac : -frac);
    }


    /** {@inheritDoc} */
    @Override
    public void setPlayRange (final double start, final double end)
    {
        // Need to distinguish if we move left or right since the start and
        // end cannot be the same value
        if (this.getPlayStart () < start)
        {
            this.setPlayEnd (end);
            this.setPlayStart (start);
        }
        else
        {
            this.setPlayStart (start);
            this.setPlayEnd (end);
        }
    }


    /** {@inheritDoc} */
    @Override
    public double getLoopStart ()
    {
        return this.getClip ().getLoopStart ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setLoopStart (final double start)
    {
        this.getClip ().getLoopStart ().set (start);
    }


    /** {@inheritDoc} */
    @Override
    public void changeLoopStart (final int control, final boolean slow)
    {
        final boolean increase = this.valueChanger.isIncrease (control);
        final double frac = slow ? TransportConstants.INC_FRACTION_TIME_SLOW : TransportConstants.INC_FRACTION_TIME;
        this.getClip ().getLoopStart ().inc (increase ? frac : -frac);
    }


    /** {@inheritDoc} */
    @Override
    public double getLoopLength ()
    {
        return this.getClip ().getLoopLength ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setLoopLength (final double length)
    {
        this.getClip ().getLoopLength ().set (length);
    }


    /** {@inheritDoc} */
    @Override
    public void changeLoopLength (final int control, final boolean slow)
    {
        final boolean increase = this.valueChanger.isIncrease (control);
        final double frac = slow ? TransportConstants.INC_FRACTION_TIME_SLOW : TransportConstants.INC_FRACTION_TIME;
        this.getClip ().getLoopLength ().inc (increase ? frac : -frac);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isLoopEnabled ()
    {
        return this.getClip ().isLoopEnabled ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setLoopEnabled (final boolean enable)
    {
        this.getClip ().isLoopEnabled ().set (enable);
    }


    /** {@inheritDoc} */
    @Override
    public boolean isShuffleEnabled ()
    {
        return this.getClip ().getShuffle ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setShuffleEnabled (final boolean enable)
    {
        this.getClip ().getShuffle ().set (enable);
    }


    /** {@inheritDoc} */
    @Override
    public double getAccent ()
    {
        return this.getClip ().getAccent ().get () * 200 - 100;
    }


    /** {@inheritDoc} */
    @Override
    public void resetAccent ()
    {
        this.getClip ().getAccent ().setImmediately (0.5);
    }


    /** {@inheritDoc} */
    @Override
    public void changeAccent (final int control, final boolean slow)
    {
        final double offset = slow ? 1 : 10;
        final double value = this.valueChanger.isIncrease (control) ? this.getAccent () + offset : this.getAccent () - offset;
        this.getClip ().getAccent ().set (Math.max (0, Math.min (1, (value + 100) / 200)));
    }


    /** {@inheritDoc} */
    @Override
    public int getNumSteps ()
    {
        return this.numSteps;
    }


    /** {@inheritDoc} */
    @Override
    public int getNumRows ()
    {
        return this.numRows;
    }


    /** {@inheritDoc} */
    @Override
    public int getCurrentStep ()
    {
        return this.getClip ().playingStep ().get ();
    }


    /** {@inheritDoc} */
    @Override
    public void setStepLength (final double length)
    {
        if (Double.compare (this.stepLength, length) != 0)
            this.targetRevision++;
        this.stepLength = length;
        this.launcherClip.setStepSize (length);
    }


    /** {@inheritDoc} */
    @Override
    public double getStepLength ()
    {
        return this.stepLength;
    }


    /** {@inheritDoc} */
    @Override
    public IStepInfo getStep (final NotePosition notePosition)
    {
        final IStepInfo [] [] [] stepInfos = this.getStepInfos ();
        final int channel = notePosition.getChannel ();
        final int step = notePosition.getStep ();
        final int row = notePosition.getNote ();
        try
        {
            if (stepInfos[channel][step] == null || stepInfos[channel][step][row] == null)
                return EmptyStepInfo.INSTANCE;
            return stepInfos[channel][step][row];
        }
        catch (final ArrayIndexOutOfBoundsException ex)
        {
            this.host.error ("Illegal index accessing step info array.", ex);
            return EmptyStepInfo.INSTANCE;
        }
    }


    @Override
    public IStepInfo getObservedStep (final NotePosition position)
    {
        if (position.getChannel () < 0 || position.getChannel () >= 16 || position.getStep () < 0 || position.getStep () >= this.numSteps || position.getNote () < 0 || position.getNote () >= this.numRows)
            return EmptyStepInfo.INSTANCE;
        final IStepInfo value = this.observedBeforeEdits.get (observedKey (position));
        return value == null ? this.getStep (position) : value;
    }

    /** {@inheritDoc} */
    @Override
    public void toggleStep (final NotePosition notePosition, final int velocity)
    {
        this.getClip ().toggleStep (notePosition.getChannel (), notePosition.getStep (), notePosition.getNote (), velocity);
    }


    /** {@inheritDoc} */
    @Override
    public void setStep (final NotePosition notePosition, final int velocity, final double duration)
    {
        this.getClip ().setStep (notePosition.getChannel (), notePosition.getStep (), notePosition.getNote (), velocity, duration);
    }


    /** {@inheritDoc} */
    @Override
    public void setStep (final NotePosition notePosition, final IStepInfo noteStep)
    {
        if (this.noteCopies != null)
            this.noteCopies.copy (notePosition, this.editPage, this.stepLength, noteStep);
    }


    /** {@inheritDoc} */
    @Override
    public void clearStep (final NotePosition notePosition)
    {
        this.getClip ().clearStep (notePosition.getChannel (), notePosition.getStep (), notePosition.getNote ());
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepMuteState (final NotePosition notePosition, final boolean isMuted)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setMuted (isMuted);
        this.getNoteStep (notePosition).setIsMuted (isMuted);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepDuration (final NotePosition notePosition, final double duration)
    {
        final double d = Math.max (0, duration);
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setDuration (d);
        this.getNoteStep (notePosition).setDuration (d);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepVelocity (final NotePosition notePosition, final double velocity)
    {
        final double v = Math.min (1.0, Math.max (0, velocity));
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setVelocity (v);
        this.getNoteStep (notePosition).setVelocity (v);
    }


    /** {@inheritDoc} */
    @Override
    public double getStepTransposeRange ()
    {
        return TRANSPOSE_RANGE;
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepGain (final NotePosition notePosition, final double gain)
    {
        final double g = Math.min (1.0, Math.max (0, gain));
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setGain (g);
        this.getNoteStep (notePosition).setGain (g);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepIsChanceEnabled (final NotePosition notePosition, final boolean isEnabled)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setIsChanceEnabled (isEnabled);
        this.getNoteStep (notePosition).setIsChanceEnabled (isEnabled);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepIsOccurrenceEnabled (final NotePosition notePosition, final boolean isEnabled)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setIsOccurrenceEnabled (isEnabled);
        this.getNoteStep (notePosition).setIsOccurrenceEnabled (isEnabled);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepIsRecurrenceEnabled (final NotePosition notePosition, final boolean isEnabled)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setIsRecurrenceEnabled (isEnabled);
        this.getNoteStep (notePosition).setIsRecurrenceEnabled (isEnabled);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepRecurrenceMask (final NotePosition notePosition, final int mask)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setRecurrenceMask (mask);
        final NoteStep noteStep = this.getNoteStep (notePosition);
        noteStep.setRecurrence (noteStep.recurrenceLength (), mask);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepIsRepeatEnabled (final NotePosition notePosition, final boolean isEnabled)
    {
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setIsRepeatEnabled (isEnabled);
        this.getNoteStep (notePosition).setIsRepeatEnabled (isEnabled);
    }


    /** {@inheritDoc} */
    @Override
    public void updateStepRepeatCount (final NotePosition notePosition, final int value)
    {
        final int v = Math.min (127, Math.max (-127, value));
        final StepInfoImpl stepInfo = this.getUpdateableStep (notePosition);
        stepInfo.setRepeatCount (v);
        this.getNoteStep (notePosition).setRepeatCount (v);
    }


    /** {@inheritDoc} */
    @Override
    public void clearRow (final int channel, final int row)
    {
        this.getClip ().clearStepsAtY (channel, row);
    }


    /** {@inheritDoc} */
    @Override
    public void clearColumn (final int channel, final int column)
    {
        this.getClip ().clearStepsAtX (channel, column);
    }


    /** {@inheritDoc} */
    @Override
    public boolean hasRowData (final int channel, final int row)
    {
        final IStepInfo [] [] [] data = this.getStepInfos ();
        for (int step = 0; step < this.numSteps; step++)
        {
            if (data[channel] != null && data[channel][step] != null && data[channel][step][row] != null && data[channel][step][row].getState () != StepState.OFF)
                return true;
        }
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public boolean hasColumnData (final int channel, final int column)
    {
        final IStepInfo [] [] [] data = this.getStepInfos ();
        for (int row = 0; row < 128; row++)
        {
            if (data[channel] != null && data[channel][column] != null && data[channel][column][row] != null && data[channel][column][row].getState () != StepState.OFF)
                return true;
        }
        return false;
    }


    /** {@inheritDoc} */
    @Override
    public int getLowestRowWithData ()
    {
        int min = 128;
        for (int channel = 0; channel < 16; channel++)
        {
            final int lower = this.getLowestRowWithData (channel);
            if (lower >= 0 && lower < min)
                min = lower;
        }
        return min == 128 ? -1 : min;
    }


    /** {@inheritDoc} */
    @Override
    public int getHighestRowWithData ()
    {
        int max = -1;
        for (int channel = 0; channel < 16; channel++)
        {
            final int upper = this.getHighestRowWithData (channel);
            if (upper >= 0 && upper > max)
                max = upper;
        }
        return max;
    }


    /** {@inheritDoc} */
    @Override
    public int getLowestRowWithData (final int channel)
    {
        for (int row = 0; row < this.numRows; row++)
            if (this.hasRowData (channel, row))
                return row;
        return -1;
    }


    /** {@inheritDoc} */
    @Override
    public int getHighestRowWithData (final int channel)
    {
        for (int row = this.numRows - 1; row >= 0; row--)
            if (this.hasRowData (channel, row))
                return row;
        return -1;
    }


    /** {@inheritDoc} */
    @Override
    public void scrollToPage (final int page)
    {
        if (this.editPage != page)
            this.targetRevision++;
        this.getClip ().scrollToStep (page * this.numSteps);
        this.editPage = page;
    }


    /** {@inheritDoc} */
    @Override
    public int getEditPage ()
    {
        return this.editPage;
    }


    /** {@inheritDoc} */
    @Override
    public void scrollStepsPageBackwards ()
    {
        if (this.editPage <= 0)
            return;
        this.getClip ().scrollStepsPageBackwards ();
        this.targetRevision++;
        this.editPage--;
    }


    /** {@inheritDoc} */
    @Override
    public void scrollStepsPageForward ()
    {
        this.getClip ().scrollStepsPageForward ();
        this.targetRevision++;
        this.editPage++;
    }


    /** {@inheritDoc} */
    @Override
    public boolean canScrollStepsBackwards ()
    {
        return this.getEditPage () > 0;
    }


    /** {@inheritDoc} */
    @Override
    public boolean canScrollStepsForwards ()
    {
        return true;
    }


    /** {@inheritDoc} */
    @Override
    public void duplicateContent ()
    {
        this.getClip ().duplicateContent ();
    }


    /** {@inheritDoc} */
    @Override
    public void quantize (final double amount)
    {
        if (amount < 0.000001 || amount > 1)
            return;
        this.getClip ().quantize (amount);
    }


    /** {@inheritDoc} */
    @Override
    public void transpose (final int semitones)
    {
        final Clip clip = this.getClip ();
        // Workaround Bitwig crashing when it is not a MIDI clip
        if (clip.getTrack ().canHoldNoteData ().get ())
            clip.transpose (semitones);
    }


    /**
     * Update the step info with the incoming data from Bitwig if the note is not currently edited.
     *
     * @param noteStep The new data
     */
    private void handleStepData (final NoteStep noteStep)
    {
        final int channel = noteStep.channel ();
        final int step = noteStep.x ();
        final int note = noteStep.y ();
        if (channel < 0 || channel >= 16 || step < 0 || step >= this.numSteps || note < 0 || note >= this.numRows)
            return;
        de.mossgrabers.pull.shell.NoteStepDebug.recordObserved ("editor", this.launcherClip.getTrack ().channelId ().get (), this.launcherClip.clipLauncherSlot ().sceneIndex ().get (), noteStep);
        final int observedKey = (step * 128 + note) * 16 + channel;
        this.getWorkingStep (new NotePosition (channel, step, note)).updateData (noteStep);
        this.observedBeforeEdits.remove (observedKey);
    }


    /** Observed target and submitted grid changes invalidate captured note coordinates. */
    public long getTargetRevision () { return this.targetRevision; }

    private static int observedKey (final NotePosition position)
    {
        return (position.getStep () * 128 + position.getNote ()) * 16 + position.getChannel ();
    }

    private StepInfoImpl getUpdateableStep (final NotePosition position)
    {
        if (position.getChannel () >= 0 && position.getChannel () < 16 && position.getStep () >= 0 && position.getStep () < this.numSteps && position.getNote () >= 0 && position.getNote () < this.numRows)
            this.observedBeforeEdits.computeIfAbsent (observedKey (position), key -> this.getStep (position).createCopy ());
        return this.getWorkingStep (position);
    }

    /**
     * Get the step at the given position. If the position still contains the Empty Step Info object
     * an updatable one is created.
     *
     * @param notePosition The position of the note
     * @return The updatable step info
     */
    private StepInfoImpl getWorkingStep (final NotePosition notePosition)
    {
        final int channel = notePosition.getChannel ();
        final int step = notePosition.getStep ();
        final int row = notePosition.getNote ();

        final IStepInfo [] [] [] stepInfos = this.getStepInfos ();
        synchronized (stepInfos)
        {
            try
            {
                // Lazily create an updatable object and keep it
                if (stepInfos[channel][step] == null)
                    stepInfos[channel][step] = new IStepInfo [this.numRows];
                if (row >= this.numRows)
                {
                    this.host.error ("Requested row (" + row + " is outside of the range of the number of rows (" + this.numRows + ").");
                    return new StepInfoImpl ();
                }
                if (stepInfos[channel][step][row] == null)
                    stepInfos[channel][step][row] = new StepInfoImpl ();
                return (StepInfoImpl) stepInfos[channel][step][row];
            }
            catch (final ArrayIndexOutOfBoundsException ex)
            {
                this.host.error ("Illegal index accessing step info array.", ex);
                return new StepInfoImpl ();
            }
        }
    }


    /**
     * Get the step at the given position.
     *
     * @param notePosition The position
     * @return The note step info
     */
    private NoteStep getNoteStep (final NotePosition notePosition)
    {
        return this.getClip ().getStep (notePosition.getChannel (), notePosition.getStep (), notePosition.getNote ());
    }


    /**
     * Get the launcher or arranger clip. Depending on which is active.
     *
     * @return The clip
     */
    public Clip getClip ()
    {
        return this.launcherClip;
    }


    /**
     * Get the launcher or arranger step information. Depending on which is active.
     *
     * @return The step information
     */
    private IStepInfo [] [] [] getStepInfos ()
    {
        // Note: Keep this in a function in case the issue with arranger clips gets ever fixed
        return this.launcherData;
    }
}
