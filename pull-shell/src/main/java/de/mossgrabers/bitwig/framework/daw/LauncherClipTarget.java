// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import com.bitwig.extension.controller.api.BooleanValue;
import com.bitwig.extension.controller.api.CursorTrack;
import com.bitwig.extension.controller.api.DoubleValue;
import com.bitwig.extension.controller.api.IntegerValue;
import com.bitwig.extension.controller.api.StringValue;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;


/**
 * The launcher clip Bitwig shows for the private selection-following track. The clip and the
 * track's playback values come from the same track proxy, so the position always belongs to the
 * track whose clip is shown. Create it during extension initialization.
 */
public final class LauncherClipTarget
{
    private final CursorClipImpl clip;
    private final StringValue    trackId;
    private final StringValue    clipTrackId;
    private final IntegerValue   sceneIndex;
    private final BooleanValue   playing;
    private final DoubleValue    progress;
    private final IntegerValue   loopCount;


    /**
     * Constructor.
     *
     * @param host The host
     */
    public LauncherClipTarget (final HostImpl host)
    {
        final CursorTrack track = host.selectionTargetTrack ();
        // Without a step grid the clip needs no copy cursors and no relative value changes.
        this.clip = new CursorClipImpl (host, host.getControllerHost (), track, null, 0, 0, () -> "");
        this.trackId = track.channelId ();
        this.clipTrackId = this.clip.getClip ().getTrack ().channelId ();
        this.sceneIndex = this.clip.getClip ().clipLauncherSlot ().sceneIndex ();
        this.playing = this.clip.getClip ().clipLauncherSlot ().isPlaying ();
        this.progress = track.launcherClipProgress ();
        this.loopCount = track.launcherClipLoopCount ();

        this.trackId.markInterested ();
        this.playing.markInterested ();
        this.progress.markInterested ();
        this.loopCount.markInterested ();
    }


    /**
     * Read the clip.
     *
     * @return The clip, or empty while the selected track shows none
     */
    public LauncherClipSnapshot snapshot ()
    {
        if (!this.isAvailable ())
            return LauncherClipSnapshot.empty ();
        final ColorEx color = this.clip.getColor ();
        return new LauncherClipSnapshot (this.trackId.get (), this.sceneIndex.get (), RgbColor.ofNormalized (color.getRed (), color.getGreen (), color.getBlue ()),
            this.clip.isLoopEnabled (), this.clip.getLoopStart (), this.clip.getLoopLength (), this.clip.getPlayStart (), this.clip.getPlayEnd (),
            this.playing.get (), Math.clamp (this.progress.get (), 0.0, 1.0), Math.max (0, this.loopCount.get ()));
    }


    /**
     * Make the clip loop and play exactly one range, unless another clip is shown by now.
     *
     * @param channelId The channel UUID of the track holding the clip
     * @param scene The launcher slot of the clip
     * @param start The start of the range in quarter notes
     * @param length The length of the range in quarter notes
     */
    public void setRange (final String channelId, final int scene, final double start, final double length)
    {
        if (!this.isAvailable () || !channelId.equals (this.trackId.get ()) || scene != this.sceneIndex.get ())
            return;
        this.clip.setLoopStart (start);
        this.clip.setLoopLength (length);
        this.clip.setPlayRange (start, start + length);
    }


    private boolean isAvailable ()
    {
        final String id = this.trackId.get ();
        return this.clip.doesExist () && id != null && !id.isBlank () && id.equals (this.clipTrackId.get ()) && this.sceneIndex.get () >= 0;
    }
}
