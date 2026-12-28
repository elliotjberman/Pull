// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.shell.runtime;

import com.bitwig.extension.controller.api.Clip;
import com.bitwig.extension.controller.api.ClipLauncherSlot;
import com.bitwig.extension.controller.api.Track;
import de.mossgrabers.bitwig.framework.daw.CursorClipImpl;
import de.mossgrabers.framework.daw.clip.INoteClip;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot.Progress;
import de.mossgrabers.pull.core.api.LauncherClipSnapshot.Target;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.effect.SetLauncherClipRangeEffect;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** One existing launcher editor cursor. Never select or scroll to obtain a match. */
final class LauncherClipHost
{
    private final INoteClip editor;
    private final Track track;
    private final ClipLauncherSlot slot;
    private final LongSupplier revision;
    private final Supplier<String> project;
    private long generation;
    private long observedRevision;
    private Target target;

    static LauncherClipHost observe (final INoteClip editor, final Supplier<String> project)
    {
        return editor instanceof final CursorClipImpl cursor ? new LauncherClipHost (editor, cursor.getClip (), cursor::getTargetRevision, project) : null;
    }

    LauncherClipHost (final INoteClip editor, final Clip clip, final LongSupplier revision, final Supplier<String> project)
    {
        this.editor = editor;
        this.track = clip.getTrack ();
        this.slot = clip.clipLauncherSlot ();
        this.revision = revision;
        this.project = project;
        // CursorClipImpl already subscribes to channel ID, scene, pinning, color and geometry.
        this.track.isGroup ().markInterested ();
        this.track.isStopped ().markInterested ();
        this.track.launcherClipProgress ().markInterested ();
        this.track.launcherClipLoopCount ().markInterested ();
        this.slot.isPlaying ().markInterested ();
        this.slot.isRecording ().markInterested ();
        this.slot.isSelected ().markInterested ();
        this.slot.hasContent ().markInterested ();
        // Loss and reacquisition between two shell refreshes must also revoke a held edit.
        this.slot.isSelected ().addValueObserver (ignored -> this.target = null);
        this.slot.hasContent ().addValueObserver (ignored -> this.target = null);
    }

    LauncherClipSnapshot sample (final TrackSnapshot selected)
    {
        if (selected == null || !selected.exists () || !selected.canHoldAudio () || selected.group () || !this.aligned (selected.channelId ()))
            return this.clear ();
        final String document = this.project.get ();
        final int scene = this.slot.sceneIndex ().get ();
        final double start = this.editor.getPlayStart ();
        final double stop = this.editor.getPlayEnd ();
        final double loop = this.editor.getLoopStart ();
        final double length = this.editor.getLoopLength ();
        if (document == null || document.isBlank () || scene < 0 || !Double.isFinite (start) || !Double.isFinite (stop) || stop <= start ||
            !Double.isFinite (loop) || !Double.isFinite (length) || length <= 0 || !Double.isFinite (loop + length))
            return this.clear ();
        if (!this.matches (document, selected.channelId (), scene))
        {
            this.target = new Target (document, selected.channelId (), scene, ++this.generation);
            this.observedRevision = this.revision.getAsLong ();
        }
        final var color = this.editor.getColor ();
        return new LauncherClipSnapshot (Optional.of (this.target), start, stop, this.editor.isLoopEnabled (), loop, length,
            RgbColor.ofNormalized (color.getRed (), color.getGreen (), color.getBlue ()), this.progress (selected));
    }

    private Optional<Progress> progress (final TrackSnapshot selected)
    {
        // Progress is per track. Zero by itself means neither playing nor stopped.
        if (!selected.clipPlaying () || this.track.isStopped ().get () || !this.slot.isPlaying ().get () || this.slot.isRecording ().get ())
            return Optional.empty ();
        final double step = this.track.launcherClipProgress ().get () * 64;
        final int loops = this.track.launcherClipLoopCount ().get ();
        return step >= 0 && step < 64 && step == Math.rint (step) && loops >= 0 ? Optional.of (new Progress ((int) step, loops)) : Optional.empty ();
    }

    private LauncherClipSnapshot clear ()
    {
        this.target = null;
        return LauncherClipSnapshot.empty ();
    }

    private boolean aligned (final String channel)
    {
        return this.editor.doesExist () && !this.editor.isPinned () && channel.equals (this.track.channelId ().get ()) &&
            !this.track.isGroup ().get () && this.slot.isSelected ().get () && this.slot.hasContent ().get ();
    }

    private boolean matches (final String document, final String channel, final int scene)
    {
        return this.target != null && this.target.project ().equals (document) && this.target.channelId ().equals (channel) &&
            this.target.scene () == scene && this.observedRevision == this.revision.getAsLong ();
    }

    record Range (SetLauncherClipRangeEffect effect) implements ControllerBridge.PreparedAction {}

    void apply (final Range range, final String selectedChannel)
    {
        final var effect = range.effect ();
        if (!effect.target ().equals (this.target) || !this.aligned (selectedChannel) ||
            !this.matches (this.project.get (), selectedChannel, this.slot.sceneIndex ().get ()))
            return;
        this.editor.setLoopStart (effect.start ());
        this.editor.setLoopLength (effect.length ());
        this.editor.setPlayRange (effect.start (), effect.start () + effect.length ());
    }
}
