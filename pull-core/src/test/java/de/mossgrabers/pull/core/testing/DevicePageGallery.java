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
        Example (final String id, final String title, final String description, final DevicePageState state) { this (id, title, description, state, DevicePageRenderer.render (state)); }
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
        final DevicePageState layer = sample (Kind.LAYER_SEND);
        result.add (new Example ("device-layer-shift", "Layer · fourth send with Shift", "Shift or touched knob eight reveals the fourth send in place of Up.",
            selection (layer, new Selection (true, true, true, 8, 3, 0, true, false, false, 0))));
        result.add (new Example ("device-bank-unavailable", "Device · bank propagation", "A bank mismatch renders a waiting state instead of pairing new parameters with old channel labels.",
            selection (layer, new Selection (true, true, false, 8, 3, 0, false, false, false, 0))));
        final DevicePageState details = sample (Kind.TRACK_DETAILS);
        result.add (new Example ("track-details-no-selection", "Track · no selection", "Track actions are unavailable while there is no selected track.",
            new DevicePageState (Kind.TRACK_DETAILS, Device.empty (), List.of (), Channel.empty (), List.of (), List.of (), details.selection ())));
        result.add (new Example ("device-absent", "Device · absent", "No device state invents parameters or chain names; the existing Up affordance remains visible.",
            new DevicePageState (Kind.LAYER, Device.empty (), List.of (), Channel.empty (), List.of (), List.of (), Selection.empty ())));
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
        final boolean layer = kind == Kind.LAYER || kind == Kind.LAYER_VOLUME || kind == Kind.LAYER_PAN || kind == Kind.LAYER_SEND || kind == Kind.LAYER_DETAILS;
        final List<Channel> channels = IntStream.range (0, 8).mapToObj (index -> new Channel (index != 6, "channel-" + index,
            (layer ? "Layer " : "Track ") + (index + 1), layer ? "LAYER" : index == 0 ? "GROUP" : "INSTRUMENT",
            new RgbColor (40 + index * 20, 160, 220 - index * 15), index == 1, index != 3, index == 3, index == 1, index == 1,
            false, true, index == 0, index / 8.0, (7 - index) / 8.0)).toList ();
        final List<Parameter> parameters = IntStream.range (0, 8).mapToObj (index -> new Parameter (index != 6 && !(kind == Kind.LAYER && (index == 2 || index == 3)),
            "Parameter " + (index + 1), index / 7.0, index == 2 ? 0.8 : -1, kind == Kind.CROSSFADE ? List.of ("A", "AB", "B").get (index % 3) : index * 12 + " %", index != 3, index == 2)).toList ();
        final List<Send> sends = IntStream.range (0, 8).mapToObj (index -> new Send (true, List.of ("Reverb", "Delay", "Chorus", "Echo", "Hall", "Space", "Slap", "Room").get (index), index, index != 2)).toList ();
        final Device device = new Device (true, true, layer);
        return new DevicePageState (kind, device, channels, channels.get (1), parameters, sends,
            new Selection (layer, true, true, layer ? 8 : 0, 2, 4, false, false, !layer, 9));
    }

    private static DevicePageState selection (final DevicePageState state, final Selection selection)
    { return new DevicePageState (state.kind (), state.device (), state.channels (), state.selectedChannel (), state.parameters (), state.sends (), selection); }
    private static String title (final Kind kind)
    {
        return switch (kind) { case LAYER -> "Layer · selected channel"; case LAYER_VOLUME -> "Layers · volume"; case LAYER_PAN -> "Layers · pan"; case LAYER_SEND -> "Layers · send";
            case TRACK_DETAILS -> "Track · details"; case LAYER_DETAILS -> "Layer · details"; case CROSSFADE -> "Tracks · crossfade"; default -> "Device"; };
    }
}
