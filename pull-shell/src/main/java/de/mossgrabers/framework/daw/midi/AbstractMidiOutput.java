// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.midi;

/**
 * An abstract implementation for a MIDI output
 *
 * @author Jürgen Moßgraber
 */
public abstract class AbstractMidiOutput implements IMidiOutput
{
    /** {@inheritDoc} */
    @Override
    public void sendCCEx (final int channel, final int cc, final int value)
    {
        this.sendMidiShort (MidiConstants.CMD_CC + channel, cc, value);
    }


    /** {@inheritDoc} */
    @Override
    public void sendNoteEx (final int channel, final int note, final int velocity)
    {
        this.sendMidiShort (MidiConstants.CMD_NOTE_ON + channel, note, velocity);
    }


    /** {@inheritDoc} */
    @Override
    public void sendPitchbend (final int data1, final int data2)
    {
        this.sendMidiShort (MidiConstants.CMD_PITCHBEND, data1, data2);
    }


    /**
     * Sends a MIDI message to the hardware device.
     *
     * @param status the status byte of the MIDI message
     * @param data1 the data1 part of the MIDI message
     * @param data2 the data2 part of the MIDI message
     */
    protected abstract void sendMidiShort (final int status, final int data1, final int data2);


    /**
     * Concatenates all given arrays.
     * 
     * @param data The arrays to concatenate
     * @return The array
     */
    protected static byte [] concatArrays (final byte []... data)
    {
        if (data.length == 1)
            return data[0];
        int totalLength = 0;
        for (final byte [] arr: data)
            totalLength += arr.length;
        final byte [] result = new byte [totalLength];
        int offset = 0;
        for (final byte [] arr: data)
        {
            System.arraycopy (arr, 0, result, offset, arr.length);
            offset += arr.length;
        }
        return result;
    }
}