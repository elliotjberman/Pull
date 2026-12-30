// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.DevicePageState;
import de.mossgrabers.pull.core.api.DevicePageState.*;
import de.mossgrabers.pull.core.api.MixerControlSnapshot;
import de.mossgrabers.pull.core.api.output.DisplayIcon;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.component.TextContent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Chooses labels and menu state from bounded observations of frozen handlers. */
public final class DevicePageProjector
{
    private DevicePageProjector () { }

    static DevicePagePresentation project (final DevicePageState state, final List<MixerControlSnapshot> controls, final boolean trackSettingsObserved)
    {
        final List<ChoiceCell> upper = new ArrayList<> (Collections.nCopies (8, choice ("", false)));
        final List<ChoiceCell> lower = new ArrayList<> (Collections.nCopies (8, choice ("", false)));
        final List<TrackFooterPresentation.Cell> footer = new ArrayList<> (8);
        final List<DevicePagePresentation.ToggleCell> toggles = new ArrayList<> (8);
        String heading = "";
        String message = "";
        final Selection selection = state.selection ();
        if (state.kind () == Kind.TRACK_DETAILS || state.kind () == Kind.LAYER_DETAILS)
        {
            final Channel channel = state.selectedChannel ();
            final boolean track = state.kind () == Kind.TRACK_DETAILS;
            if (!channel.exists ()) message = track ? "Please select a track..." : "Please select a layer...";
            else
            {
                heading = (track ? trackType (channel.type ()) + " Track: " : "Layer: ") + channel.name ();
                option (lower, toggles, 0, "Active", channel.active ());
                option (lower, toggles, 2, "Mute", channel.muted ());
                option (lower, toggles, 3, "Solo", channel.soloed ());
                if (track)
                {
                    option (lower, toggles, 1, "Rec Arm", channel.armed ());
                    option (lower, toggles, 4, "Monitor", channel.monitor ());
                    option (lower, toggles, 5, "Auto Monitor", channel.autoMonitor ());
                    if (trackSettingsObserved)
                    {
                        option (lower, toggles, 6, "Pin Track", selection.trackPinned ());
                        upper.set (5, choice ("MIDI Edit Channel", false));
                        upper.set (7, choice (Integer.toString (selection.midiEditChannel () + 1), false));
                    }
                }
                else if (selection.drumPadBank ())
                {
                    upper.set (6, choice ("Clear Mute", false));
                    upper.set (7, choice ("Clear Solo", false));
                }
                if (track || selection.drumPadBank ()) lower.set (7, choice ("Select Color", false));
            }
        }
        else if (state.kind () == Kind.CROSSFADE)
        {
            crossfadeMenu (state, upper);
            footer.addAll (footer (state));
        }
        return new DevicePagePresentation (upper, lower, new TrackFooterPresentation (footer), controls, heading, message, toggles);
    }

    private static void crossfadeMenu (final DevicePageState state, final List<ChoiceCell> menu)
    {
        menu.set (0, choice ("Volume", false)); menu.set (1, choice ("Pan", false)); menu.set (7, choice ("Crossfader", true));
        final boolean extra = state.sends ().size () > 5 && state.sends ().get (5).exists ();
        final int offset = extra ? state.selection ().mixSendOffset () : 0;
        if (extra) menu.set (offset == 0 ? 6 : 2, choice (offset == 0 ? ">" : "<", false));
        for (int index = 0; index < (extra ? 4 : 5); index++)
            if (offset + index < state.sends ().size () && state.sends ().get (offset + index).exists ())
                menu.set (index + (offset == 0 ? 2 : 3), choice (state.sends ().get (offset + index).name (), false));
    }

    private static List<TrackFooterPresentation.Cell> footer (final DevicePageState state)
    {
        final List<TrackFooterPresentation.Cell> cells = new ArrayList<> (8);
        for (int index = 0; index < state.channels ().size (); index++)
        {
            final Channel channel = state.channels ().get (index);
            if (channel.exists ()) cells.add (new TrackFooterPresentation.Cell (index, TextContent.candidate (channel.name (), 128),
                channel.selected () && state.selection ().trackPinned () ? DisplayIcon.PIN : icon (channel),
                channel.color (), channel.selected (), channel.active (), channel.armed ()));
        }
        return cells;
    }

    private static DisplayIcon icon (final Channel channel)
    {
        return switch (channel.type ())
        {
            case "AUDIO" -> DisplayIcon.AUDIO_TRACK;
            case "INSTRUMENT" -> DisplayIcon.INSTRUMENT_TRACK;
            case "HYBRID" -> DisplayIcon.HYBRID_TRACK;
            case "GROUP" -> channel.groupExpanded () ? DisplayIcon.GROUP_TRACK_OPEN : DisplayIcon.GROUP_TRACK;
            case "EFFECT" -> DisplayIcon.RETURN_TRACK;
            case "MASTER" -> DisplayIcon.MASTER;
            default -> null;
        };
    }
    private static String trackType (final String type)
    {
        return switch (type) { case "AUDIO" -> "Audio"; case "INSTRUMENT" -> "Instrument"; case "HYBRID" -> "Hybrid"; case "GROUP" -> "Group"; case "EFFECT" -> "Effect"; case "MASTER" -> "Master"; default -> ""; };
    }
    private static ChoiceCell choice (final String text, final boolean selected) { return new ChoiceCell (TextContent.candidate (text, 24), true, selected); }
    private static void option (final List<ChoiceCell> lower, final List<DevicePagePresentation.ToggleCell> toggles, final int column, final String label, final boolean on)
    {
        lower.set (column, choice (label, on)); toggles.add (new DevicePagePresentation.ToggleCell (column, on));
    }
}
