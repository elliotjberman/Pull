// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.bitwig.framework.daw;

import java.util.function.LongSupplier;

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
    /** How long Bitwig may take to show a range it was given. */
    private static final long    READ_BACK_NANOS = 500_000_000L;

    private final CursorClipImpl clip;
    private final StringValue    trackId;
    private final StringValue    clipTrackId;
    private final IntegerValue   sceneIndex;
    private final BooleanValue   playing;
    private final DoubleValue    progress;
    private final IntegerValue   loopCount;
    private final LongSupplier   clock;

    /** The clip's own range while it has a temporary one. */
    private Range                own;
    /** The last range asked for. It counts until Bitwig had time to show it. */
    private Range                requested;
    private long                 requestedNanos;


    /**
     * Constructor.
     *
     * @param host The host
     */
    public LauncherClipTarget (final HostImpl host)
    {
        this (host, System::nanoTime);
    }


    LauncherClipTarget (final HostImpl host, final LongSupplier clock)
    {
        this.clock = clock;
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
     * @param temporary Whether {@link #restoreRange()} brings the clip's own range back. The target
     *            stays on the clip until then, whatever is selected.
     */
    public void setRange (final String channelId, final int scene, final double start, final double length, final boolean temporary)
    {
        if (!this.isAvailable () || !channelId.equals (this.trackId.get ()) || scene != this.sceneIndex.get ())
            return;
        if (!temporary)
            this.release ();
        else if (this.own == null)
        {
            this.own = this.currentRange ();
            this.clip.getClip ().isPinned ().set (true);
        }
        this.write (new Range (channelId, scene, start, length, start, start + length));
    }


    /**
     * Give the clip with a temporary range its own range back.
     *
     * @return False if the clip can no longer be reached
     */
    public boolean restoreRange ()
    {
        if (this.own == null)
            return true;
        final boolean reachable = this.shows (this.own);
        if (reachable)
            this.write (this.own);
        this.release ();
        return reachable;
    }


    private void release ()
    {
        if (this.own == null)
            return;
        this.own = null;
        this.clip.getClip ().isPinned ().set (false);
    }


    private void write (final Range range)
    {
        // The end moves first when the range moves right: the start can never pass it.
        final boolean right = this.currentRange ().playStart () < range.playStart ();
        this.clip.setLoopStart (range.loopStart ());
        this.clip.setLoopLength (range.loopLength ());
        if (right)
            this.clip.setPlayEnd (range.playStop ());
        this.clip.setPlayStart (range.playStart ());
        if (!right)
            this.clip.setPlayEnd (range.playStop ());
        this.requested = range;
        this.requestedNanos = this.clock.getAsLong ();
    }


    /** The range the clip is about to have. Bitwig still shows the previous one right after a change. */
    private Range currentRange ()
    {
        final boolean pending = this.requested != null && this.shows (this.requested) && this.clock.getAsLong () - this.requestedNanos < READ_BACK_NANOS;
        return pending ? this.requested : this.shownRange ();
    }


    private Range shownRange ()
    {
        return new Range (this.clipTrackId.get (), this.sceneIndex.get (), this.clip.getLoopStart (), this.clip.getLoopLength (), this.clip.getPlayStart (), this.clip.getPlayEnd ());
    }


    private boolean shows (final Range range)
    {
        return this.clip.doesExist () && range.channelId ().equals (this.clipTrackId.get ()) && range.scene () == this.sceneIndex.get ();
    }


    private boolean isAvailable ()
    {
        final String id = this.trackId.get ();
        return this.clip.doesExist () && id != null && !id.isBlank () && id.equals (this.clipTrackId.get ()) && this.sceneIndex.get () >= 0;
    }


    private record Range (String channelId, int scene, double loopStart, double loopLength, double playStart, double playStop)
    {
        // A clip and its complete range
    }
}
