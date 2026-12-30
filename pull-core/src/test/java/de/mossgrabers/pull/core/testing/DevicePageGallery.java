// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.DevicePageState;
import de.mossgrabers.pull.core.api.DevicePageState.*;
import de.mossgrabers.pull.core.api.MixerControlKind;
import de.mossgrabers.pull.core.api.MixerControlRole;
import de.mossgrabers.pull.core.api.MixerControlSnapshot;
import de.mossgrabers.pull.core.api.output.ControllerDisplayScene;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.component.ChoiceCell;
import de.mossgrabers.pull.core.ui.page.DevicePageRenderer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Offline values for every remaining device/channel image, replayed by the production renderer. */
public final class DevicePageGallery
{
    private DevicePageGallery () { }
    public record Example (String id, String title, String description, DevicePageState state, ControllerDisplayScene display)
    {
        Example (final String id, final String title, final String description, final DevicePageState state) { this (id, title, description, state, DevicePageRenderer.render (state, state.kind () == Kind.CROSSFADE ? knobs (false) : List.of ())); }
        Example (final String id, final String title, final String description, final ControllerDisplayScene display) { this (id, title, description, null, display); }
    }

    private static ControllerDisplayScene banks (final List<MixerControlSnapshot> knobs, final String message)
    {
        final List<String> menu = List.of ("On", "Parameters", "Expanded", "Chains", "Banks", "Pin Device", "Window", "Up");
        final List<String> pages = List.of ("Oscillator", "Filter", "Envelope", "Modulation", "FX", "Macros", "", "");
        return DevicePageRenderer.selectedDevice (DevicePageRenderer.row (index -> new ChoiceCell (menu.get (index), true, index == 0 || index == 4 || index == 7)),
            DevicePageRenderer.row (index -> new ChoiceCell (pages.get (index), true, index == 2)), knobs, message).display ();
    }

    private static List<MixerControlSnapshot> knobs (final boolean longNames)
    {
        return IntStream.range (0, 8).filter (index -> index != 6).mapToObj (index -> new MixerControlSnapshot (index, MixerControlKind.KNOB,
            longNames ? "Unusually descriptive mod" : "Parameter " + (index + 1), index / 7.0, index == 2 ? 0.8 : -1, longNames ? "A very long host-formatted value and unit" : index * 12 + " %",
            MixerControlRole.HOST_COLORED, index != 3, index == 2, Optional.of (new RgbColor (60, 160, 205)), 0, 0)).toList ();
    }

    public static List<Example> examples ()
    {
        final List<Example> result = new ArrayList<> ();
        for (final Kind kind: Kind.values ())
            if (kind != Kind.NONE)
                result.add (new Example ("device-" + kind.name ().toLowerCase (java.util.Locale.ROOT).replace ('_', '-'), title (kind),
                    "Observed values through the core component library.", sample (kind)));
        final DevicePageState details = sample (Kind.TRACK_DETAILS);
        result.add (new Example ("track-details-no-selection", "Track · no selection", "Track actions are unavailable while there is no selected track.",
            new DevicePageState (Kind.TRACK_DETAILS, List.of (), Channel.empty (), List.of (), details.selection ())));
        result.add (new Example ("device-layers", "Device · layers", "The first layer page: the knobs of the selected layer under the keys for the other layer pages; the row of layers is composed below.",
            DevicePageRenderer.selectedDevice (DevicePageRenderer.row (index -> new ChoiceCell (List.of ("Volume", "Pan", "", "Sends 1–4", "Reverb", "Delay", "Chorus", "Up").get (index), true, index == 7)),
                List.of (), knobs (false), "").display ()));
        result.add (new Example ("device-list", "Device · device list", "The devices beside the selected one over its knobs; the track footer is composed below.",
            DevicePageRenderer.selectedDevice (DevicePageRenderer.row (index -> new ChoiceCell (List.of ("Note Grid", "Polymer", "EQ+", "Delay+", "Tool", "", "", "").get (index), true, index == 1)),
                List.of (), knobs (false), "").display ()));
        result.add (new Example ("device-parameter-banks", "Device · parameter pages", "The menu of the selected device over its parameter pages.", banks (knobs (false), "")));
        result.add (new Example ("device-long-names", "Device · long names and values", "Transport-bounded strings reach core intact; shared text fitting bounds the visible content.", banks (knobs (true), "")));
        result.add (new Example ("device-missing", "Device · none on the track", "Only the message is left.", banks (List.of (), "Please select a device or press 'Add Device'...")));
        return List.copyOf (result);
    }

    public static DevicePageState sample (final Kind kind)
    {
        final boolean layer = kind == Kind.LAYER_DETAILS;
        final List<Channel> channels = IntStream.range (0, 8).mapToObj (index -> new Channel (index != 6, "channel-" + index,
            (layer ? "Layer " : "Track ") + (index + 1), layer ? "LAYER" : index == 0 ? "GROUP" : "INSTRUMENT",
            new RgbColor (40 + index * 20, 160, 220 - index * 15), index == 1, index != 3, index == 3, index == 1, index == 1,
            false, true, index == 0, index / 8.0, (7 - index) / 8.0)).toList ();
        final List<Send> sends = IntStream.range (0, 8).mapToObj (index -> new Send (true, List.of ("Reverb", "Delay", "Chorus", "Echo", "Hall", "Space", "Slap", "Room").get (index), index, index != 2)).toList ();
        return new DevicePageState (kind, channels, channels.get (1), sends, new Selection (layer, 4, !layer, 9));
    }

    private static String title (final Kind kind)
    {
        return switch (kind) { case TRACK_DETAILS -> "Track · details"; case LAYER_DETAILS -> "Layer · details"; case CROSSFADE -> "Tracks · crossfade"; default -> "Device"; };
    }
}
