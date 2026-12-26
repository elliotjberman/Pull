// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.daw.data.ICursorTrack;
import de.mossgrabers.framework.daw.data.ITrackControls;
import de.mossgrabers.framework.daw.midi.ISelectedTrackNoteTarget;
import de.mossgrabers.pull.core.api.TrackMonitorMode;
import de.mossgrabers.pull.core.api.effect.TrackEffect;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.util.Objects;
import java.util.function.Supplier;


/**
 * Applies any change to any track. The track is looked up by its permanent ID at the moment of the
 * change, so a bank that scrolled or a selection that moved can never send it to another track. A
 * track that is no longer shown anywhere is left alone.
 */
final class TrackChanges
{
    private final CurrentTrackBankHost     banks;
    private final ISelectedTrackNoteTarget selected;
    private final Supplier<ICursorTrack>   cursor;
    private final Runnable                 createClipAtCursor;


    TrackChanges (final CurrentTrackBankHost banks, final ISelectedTrackNoteTarget selected, final Supplier<ICursorTrack> cursor, final Runnable createClipAtCursor)
    {
        this.banks = Objects.requireNonNull (banks, "banks");
        this.selected = Objects.requireNonNull (selected, "selected");
        this.cursor = Objects.requireNonNull (cursor, "cursor");
        this.createClipAtCursor = Objects.requireNonNull (createClipAtCursor, "createClipAtCursor");
    }


    void apply (final TrackEffect effect)
    {
        final ITrackControls track = this.find (effect.channelId ());
        if (track == null)
            return;
        switch (effect.change ())
        {
            case TrackEffect.Color (final RgbColor color) -> track.setColor (ColorEx.fromRGB (color.red (), color.green (), color.blue ()));
            case TrackEffect.Switch (final TrackEffect.Property property, final boolean on) -> set (track, property, on);
            case final TrackEffect.Action action -> this.perform (track, effect.channelId (), action);
        }
    }


    /** A bank slot stays on its track when the selection changes, so it is preferred. The cursor can be pinned. */
    private ITrackControls find (final String channelId)
    {
        final ITrackControls visible = this.banks.find (channelId);
        if (visible != null)
            return visible;
        if (this.isAtCursor (channelId))
            return this.cursor.get ();
        return this.selected.doesExist () && channelId.equals (this.selected.getChannelID ()) ? this.selected : null;
    }


    private boolean isAtCursor (final String channelId)
    {
        final ICursorTrack track = this.cursor.get ();
        return track.doesExist () && channelId.equals (track.getChannelID ());
    }


    private static void set (final ITrackControls track, final TrackEffect.Property property, final boolean on)
    {
        switch (property)
        {
            case ACTIVATED -> track.setIsActivated (on);
            case GROUP_EXPANDED -> track.setGroupExpanded (on);
            case RECORD_ARMED -> track.setRecArm (on);
            case MONITORING -> track.setMonitorMode (on ? TrackMonitorMode.ON : TrackMonitorMode.OFF);
            case MUTED -> track.setMute (on);
            case SOLOED -> track.setSolo (on);
        }
    }


    private void perform (final ITrackControls track, final String channelId, final TrackEffect.Action action)
    {
        switch (action)
        {
            case SELECT -> track.select ();
            case DUPLICATE -> track.duplicate ();
            case REMOVE -> track.remove ();
            case MONITOR_AUTOMATICALLY -> track.setMonitorMode (TrackMonitorMode.AUTO);
            case STOP -> track.stop (false);
            case STOP_IMMEDIATELY -> track.stop (true);
            case RETURN_TO_ARRANGEMENT -> track.returnToArrangement ();
            case ENTER_GROUP -> track.enter ();
            case CREATE_NEW_CLIP ->
            {
                if (this.isAtCursor (channelId))
                    this.createClipAtCursor.run ();
            }
        }
    }
}
