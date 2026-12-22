// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.daw.midi;

import de.mossgrabers.pull.core.api.TrackSnapshot;

/**
 * A track the pads can address: its identity, what it is playing, and the permanent controller
 * note input's route to it.
 *
 * <p>It has no track controls on purpose. The pads may address a child of the selected group,
 * while mute, arm, stop, volume and the rest always act on the selected track itself.</p>
 */
public interface IPadsNoteTarget
{
    /**
     * Submit the permanent controller note input's direct route to this track. Bitwig provides no
     * attachment read-back, so callers must not treat return from this void operation as proof that
     * the musical path is audible.
     *
     * @param active True to attach directly to this track's private proxy
     */
    void submitNoteInputRoute (boolean active);


    /**
     * Capture the bounded authoritative state of the track.
     *
     * @return The current target snapshot
     */
    TrackSnapshot snapshot ();


    /**
     * Get the identity generation of the target. It changes whenever the target resolves to a
     * different track or its existence changes.
     *
     * @return The target generation
     */
    long getGeneration ();


    /**
     * Get the stable Bitwig channel ID of the track.
     *
     * @return The channel UUID, or an empty string while no track is resolved
     */
    String getChannelID ();


    /**
     * Test whether the track exists.
     *
     * @return True if a track exists
     */
    boolean doesExist ();


    /**
     * Test whether the track can hold note data.
     *
     * @return True if the track can hold notes
     */
    boolean canHoldNotes ();


    /**
     * Get the current velocity for a playing MIDI note on the track.
     *
     * @param note MIDI note number in the range 0..127
     * @return The current velocity, or zero when the note is not playing
     */
    int getPlayingVelocity (int note);
}
