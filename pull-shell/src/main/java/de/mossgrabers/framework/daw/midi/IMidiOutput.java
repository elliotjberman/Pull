// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.midi;

/**
 * Interface to a MIDI output
 *
 * @author Jürgen Moßgraber
 */
public interface IMidiOutput
{
    /**
     * Send a MIDI CC to the output.
     *
     * @param channel The MIDI channel
     * @param cc The CC
     * @param value The value
     */
    void sendCCEx (int channel, int cc, int value);


    /**
     * Send a MIDI note to the output.
     *
     * @param channel The MIDI channel
     * @param note The note
     * @param velocity The velocity
     */
    void sendNoteEx (int channel, int note, int velocity);


    /**
     * Send pitchbend to the output on MIDI channel 1.
     *
     * @param data1 First data byte
     * @param data2 Second data byte
     */
    void sendPitchbend (int data1, int data2);


    /**
     * Send a system exclusive message to the output.
     *
     * @param data The data to send
     */
    void sendSysex (byte []... data);


    /**
     * Send a system exclusive message to the output.
     *
     * @param data The data to send, formatted as a hex string, e.g. F0 7E 7F 06 01 F7
     */
    void sendSysex (String data);
}