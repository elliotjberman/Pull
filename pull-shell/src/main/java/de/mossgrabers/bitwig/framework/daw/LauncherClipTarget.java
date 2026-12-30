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
 * track whose clip is shown. A second cursor that ignores every selection stays on the same clip,
 * and keeps it within reach while the clip has a temporary range. Create it during extension
 * initialization.
 */
public final class LauncherClipTarget
{
    /** How long Bitwig may take to show what it was asked for. */
    private static final long    READ_BACK_NANOS = 500_000_000L;

    private final Cursor         shown;
    private final Cursor         held;
    private final BooleanValue   playing;
    private final DoubleValue    progress;
    private final IntegerValue   loopCount;
    private final LongSupplier   clock;

    /** The clip's own range while it has a temporary one. */
    private Range                own;
    /** The last range asked for. It counts until Bitwig had time to show it. */
    private Range                requested;
    private long                 requestedNanos;
    /** The last step asked of the second cursor. */
    private String               aim             = "";
    private long                 aimNanos;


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
        this.shown = new Cursor (host, track);
        this.held = new Cursor (host, host.getControllerHost ().createCursorTrack ("PULL_HELD_CLIP", "Pull Held Clip", 0, 0, false));
        this.playing = this.shown.clip.getClip ().clipLauncherSlot ().isPlaying ();
        this.progress = track.launcherClipProgress ();
        this.loopCount = track.launcherClipLoopCount ();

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
        this.aimHeldCursor ();
        final CursorClipImpl clip = this.shown.clip;
        final ColorEx color = clip.getColor ();
        return new LauncherClipSnapshot (this.shown.trackId.get (), this.shown.sceneIndex.get (), RgbColor.ofNormalized (color.getRed (), color.getGreen (), color.getBlue ()),
            clip.isLoopEnabled (), clip.getLoopStart (), clip.getLoopLength (), clip.getPlayStart (), clip.getPlayEnd (),
            this.playing.get (), Math.clamp (this.progress.get (), 0.0, 1.0), Math.max (0, this.loopCount.get ()));
    }


    /**
     * Make the clip loop and play exactly one range, unless another clip is shown by now.
     *
     * @param channelId The channel UUID of the track holding the clip
     * @param scene The launcher slot of the clip
     * @param start The start of the range in quarter notes
     * @param length The length of the range in quarter notes
     * @param temporary Whether {@link #restoreRange()} brings the clip's own range back. Nothing
     *            happens while the second cursor is not on the clip, because that could fail then.
     */
    public void setRange (final String channelId, final int scene, final double start, final double length, final boolean temporary)
    {
        if (!this.isAvailable () || !this.shown.isOn (channelId, scene) || temporary && !this.held.isOn (channelId, scene))
            return;
        if (!temporary)
            this.own = null;
        else if (this.own == null)
            this.own = this.currentRange (this.shown);
        this.write (this.shown, new Range (channelId, scene, start, length, start, start + length));
    }


    /**
     * Give the clip with a temporary range its own range back, whatever is selected by now.
     *
     * @return False if the clip can no longer be reached
     */
    public boolean restoreRange ()
    {
        if (this.own == null)
            return true;
        final Range range = this.own;
        this.own = null;
        final boolean reachable = this.held.isOn (range.channelId (), range.scene ());
        if (reachable)
            this.write (this.held, range);
        return reachable;
    }


    /** Bring the second cursor to the clip shown, one confirmed step at a time. */
    private void aimHeldCursor ()
    {
        final String channelId = this.shown.trackId.get ();
        final int scene = this.shown.sceneIndex.get ();
        if (this.own != null || this.held.isOn (channelId, scene))
            return;
        final boolean onTrack = channelId.equals (this.held.trackId.get ());
        final String step = channelId + "/" + (onTrack ? Integer.toString (scene) : "");
        if (step.equals (this.aim) && this.clock.getAsLong () - this.aimNanos < READ_BACK_NANOS)
            return;
        this.aim = step;
        this.aimNanos = this.clock.getAsLong ();
        if (onTrack)
        {
            this.held.clip.getClip ().selectClip (this.shown.clip.getClip ());
            this.held.clip.getClip ().isPinned ().set (true);
        }
        else
        {
            this.held.track.selectChannel (this.shown.track);
            this.held.track.isPinned ().set (true);
        }
    }


    private void write (final Cursor cursor, final Range range)
    {
        // The end moves first when the range moves right: the start can never pass it.
        final boolean right = this.currentRange (cursor).playStart () < range.playStart ();
        cursor.clip.setLoopStart (range.loopStart ());
        cursor.clip.setLoopLength (range.loopLength ());
        if (right)
            cursor.clip.setPlayEnd (range.playStop ());
        cursor.clip.setPlayStart (range.playStart ());
        if (!right)
            cursor.clip.setPlayEnd (range.playStop ());
        this.requested = range;
        this.requestedNanos = this.clock.getAsLong ();
    }


    /** The range the clip is about to have. Bitwig still shows the previous one right after a change. */
    private Range currentRange (final Cursor cursor)
    {
        final boolean pending = this.requested != null && cursor.isOn (this.requested.channelId (), this.requested.scene ()) && this.clock.getAsLong () - this.requestedNanos < READ_BACK_NANOS;
        return pending ? this.requested : cursor.range ();
    }


    private boolean isAvailable ()
    {
        final String id = this.shown.trackId.get ();
        return id != null && !id.isBlank () && this.shown.sceneIndex.get () >= 0 && this.shown.isOn (id, this.shown.sceneIndex.get ());
    }


    /** A track cursor and its launcher clip. */
    private static final class Cursor
    {
        private final CursorTrack    track;
        private final CursorClipImpl clip;
        private final StringValue    trackId;
        private final StringValue    clipTrackId;
        private final IntegerValue   sceneIndex;


        private Cursor (final HostImpl host, final CursorTrack track)
        {
            this.track = track;
            // Without a step grid the clip needs no copy cursors and no relative value changes.
            this.clip = new CursorClipImpl (host, host.getControllerHost (), track, null, 0, 0, () -> "");
            this.trackId = track.channelId ();
            this.clipTrackId = this.clip.getClip ().getTrack ().channelId ();
            this.sceneIndex = this.clip.getClip ().clipLauncherSlot ().sceneIndex ();
            this.trackId.markInterested ();
        }


        private boolean isOn (final String channelId, final int scene)
        {
            return this.clip.doesExist () && channelId.equals (this.trackId.get ()) && channelId.equals (this.clipTrackId.get ()) && scene == this.sceneIndex.get ();
        }


        private Range range ()
        {
            return new Range (this.clipTrackId.get (), this.sceneIndex.get (), this.clip.getLoopStart (), this.clip.getLoopLength (), this.clip.getPlayStart (), this.clip.getPlayEnd ());
        }
    }


    private record Range (String channelId, int scene, double loopStart, double loopLength, double playStart, double playStop)
    {
        // A clip and its complete range
    }
}
