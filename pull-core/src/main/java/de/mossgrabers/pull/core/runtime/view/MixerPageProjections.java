// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.CurrentTrackBankSnapshot;
import de.mossgrabers.pull.core.api.DeviceLayersSnapshot;
import de.mossgrabers.pull.core.api.DevicePageState;
import de.mossgrabers.pull.core.api.MasterSnapshot;
import de.mossgrabers.pull.core.api.ParameterBankId;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.TrackSnapshot;
import de.mossgrabers.pull.core.api.output.DisplayIcon;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.project.SavedMacroColors;
import de.mossgrabers.pull.core.ui.PageStyle;
import de.mossgrabers.pull.core.ui.component.TextContent;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import de.mossgrabers.pull.core.ui.page.GlobalMixerPagePresentation;
import de.mossgrabers.pull.core.ui.page.MacroPagePresentation;
import de.mossgrabers.pull.core.ui.page.MasterPagePresentation;
import de.mossgrabers.pull.core.ui.page.MixerControl;
import de.mossgrabers.pull.core.ui.page.TrackMixerPagePresentation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Projects subscribed host values into immutable page data. Renderers never resolve host targets. */
final class MixerPageProjections
{
    private static final double PARAMETER_MAXIMUM = 1023.0;

    private MixerPageProjections () { }

    static MacroPagePresentation macros (final ControllerSnapshot snapshot, final AutomationOverrides overrides, final SavedMacroColors colors)
    {
        final Map<ParameterSlot, ParameterTargetSnapshot> parameters = ParameterAlignment.targets (snapshot);
        final List<MacroPagePresentation.Control> controls = new ArrayList<> (8);
        for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
        {
            final ParameterTargetSnapshot target = parameters.get (ParameterSlot.projectRemote (index));
            if (target == null || target.name ().isBlank ()) continue;
            final String displayed = target.displayedValue ();
            final MacroPagePresentation.Widget widget = "On".equalsIgnoreCase (displayed.trim ()) ? MacroPagePresentation.Widget.TOGGLE_ON : "Off".equalsIgnoreCase (displayed.trim ()) ? MacroPagePresentation.Widget.TOGGLE_OFF : MacroPagePresentation.Widget.RING;
            controls.add (new MacroPagePresentation.Control (index, target.name (), displayed,
                ratio ((target.modulatedValue () == -1 ? target.value () : target.modulatedValue ()) / PARAMETER_MAXIMUM), widget, touched (snapshot, target), overrides.of (target, snapshot), colors.of (snapshot.bridge ().master ().projectName (), target)));
        }
        return new MacroPagePresentation (controls);
    }

    static TrackMixerPagePresentation track (final ControllerSnapshot snapshot, final TrackMixerPageState page, final boolean normalProfile, final AutomationOverrides overrides, final MeterPeaks peaks)
    {
        final TrackSnapshot selected = snapshot.bridge ().selectedTrack ();
        final boolean io = page.inputOutputSelected ();
        final boolean left = !io && page.sendOffset () > 0;
        final boolean right = !io && !left && TrackMixerControlsView.hasAdditionalSends (snapshot);
        final List<TrackMixerPagePresentation.Metadata> metadata = new ArrayList<> (2);
        final List<MixerControl> controls = new ArrayList<> (8);
        if (selected.exists () && io)
        {
            metadata.add (new TrackMixerPagePresentation.Metadata (0, "Track Type", trackType (selected), selected.activated ()));
            metadata.add (new TrackMixerPagePresentation.Metadata (1, "Monitor", switch (selected.monitorMode ()) { case AUTO -> "Auto"; case ON -> "On"; case OFF -> "Off"; }, selected.activated ()));
        }
        else if (selected.exists ())
        {
            final Map<ParameterSlot, ParameterTargetSnapshot> parameters = ParameterAlignment.targets (snapshot);
            final CurrentTrackBankSnapshot bank = snapshot.bridge ().currentTrackBank ();
            final int meterIndex = bank.indexOf (selected.channelId ());
            final VerticalMeter.Stereo meter = meterIndex < 0 ? VerticalMeter.Stereo.SILENT : peaks.of (selected.channelId (), bank.meters ().get (meterIndex), snapshot);
            final double range = normalProfile && snapshot.bridge ().encoderConfiguration ().available () ? snapshot.bridge ().encoderConfiguration ().valueUpperBound () - 1.0 : PARAMETER_MAXIMUM;
            for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
            {
                final int send = page.sendOffset () + index - 2;
                final ParameterSlot slot = index == 0 ? ParameterSlot.SELECTED_TRACK_VOLUME : index == 1 ? ParameterSlot.SELECTED_TRACK_PAN : send < ParameterSlot.BANK_SIZE ? ParameterSlot.selectedTrackSend (send) : null;
                final ParameterTargetSnapshot parameter = slot == null ? null : parameters.get (slot);
                if (parameter == null) continue;
                final MixerControl.Kind kind = index == 0 ? MixerControl.Kind.VOLUME : index == 1 ? MixerControl.Kind.PAN : MixerControl.Kind.KNOB;
                final String label = kind == MixerControl.Kind.KNOB ? parameter.name ().isBlank () ? "Send " + (send + 1) : parameter.name () : "";
                controls.add (new MixerControl (index, kind, label,
                    ratio (parameter.value () / range),
                    parameter.modulatedValue () == -1 ? -1 : ratio (parameter.modulatedValue () / range),
                    parameter.displayedValue (),
                    selected.activated () && parameter.enabled ().orElse (Boolean.TRUE).booleanValue (), overrides.of (parameter, snapshot), selected.color (), index == 0 ? meter : VerticalMeter.Stereo.SILENT));
            }
        }
        return new TrackMixerPagePresentation (io, left, right, normalProfile && selected.exists () ? Optional.of (selected.color ()) : Optional.empty (), metadata, controls);
    }

    /** The knobs of the selected device, in the color of its track. */
    static List<MixerControl> device (final ControllerSnapshot snapshot, final AutomationOverrides overrides)
    {
        final TrackSnapshot track = snapshot.bridge ().selectedTrack ();
        final Map<ParameterSlot, ParameterTargetSnapshot> parameters = snapshot.bridge ().encoderConfiguration ().available () ? ParameterAlignment.targets (snapshot) : Map.of ();
        final List<MixerControl> controls = new ArrayList<> (ParameterSlot.BANK_SIZE);
        for (int index = 0; index < ParameterSlot.BANK_SIZE; index++)
        {
            final ParameterTargetSnapshot parameter = parameters.get (ParameterSlot.selectedDeviceRemote (index));
            if (parameter == null) continue;
            controls.add (knob (snapshot, overrides, index, MixerControl.Kind.KNOB, parameter.name (), parameter, true, track.exists () ? track.color () : PageStyle.WHITE, VerticalMeter.Stereo.SILENT));
        }
        return controls;
    }

    /** What the knobs of a layer page control, in the color of each layer; null leaves a knob out. */
    static List<MixerControl> layers (final ControllerSnapshot snapshot, final AutomationOverrides overrides, final MeterPeaks peaks, final List<ParameterSlot> knobs)
    {
        final DeviceLayersSnapshot layers = snapshot.bridge ().deviceLayers ();
        final List<MixerControl> controls = new ArrayList<> (knobs.size ());
        for (int index = 0; index < knobs.size (); index++)
        {
            final ParameterSlot slot = knobs.get (index);
            final ParameterTargetSnapshot parameter = snapshot.bridge ().encoderConfiguration ().available () ? ParameterAlignment.target (snapshot, slot) : null;
            if (parameter == null) continue;
            final boolean selected = slot.bank () == ParameterBankId.SELECTED_LAYER || slot.bank () == ParameterBankId.SELECTED_LAYER_SENDS;
            final DeviceLayersSnapshot.Layer layer = layers.layer (selected ? layers.selected () : slot.index ());
            controls.add (knob (snapshot, overrides, index, kind (slot), parameter.name (), parameter, layer.activated (), layer.color (), peaks.of (layer.id (), layer.meter (), snapshot)));
        }
        return controls;
    }

    /** The side of the crossfader each track is on. */
    static List<MixerControl> crossfade (final ControllerSnapshot snapshot, final AutomationOverrides overrides, final List<DevicePageState.Channel> tracks)
    {
        final List<MixerControl> controls = new ArrayList<> (tracks.size ());
        for (int index = 0; index < tracks.size (); index++)
        {
            final ParameterTargetSnapshot parameter = snapshot.bridge ().encoderConfiguration ().available () ? ParameterAlignment.target (snapshot, new ParameterSlot (ParameterBankId.TRACK_CROSSFADE, index)) : null;
            if (parameter == null) continue;
            final DevicePageState.Channel track = tracks.get (index);
            controls.add (knob (snapshot, overrides, index, MixerControl.Kind.KNOB, "Crossfader", parameter, track.active (), track.color (), VerticalMeter.Stereo.SILENT));
        }
        return controls;
    }

    /** What a knob of a layer page looks like. */
    static MixerControl.Kind kind (final ParameterSlot slot)
    {
        return switch (slot.bank ())
        {
            case LAYER_VOLUME -> MixerControl.Kind.VOLUME;
            case LAYER_PAN -> MixerControl.Kind.PAN;
            case SELECTED_LAYER -> slot.index () == 0 ? MixerControl.Kind.VOLUME : MixerControl.Kind.PAN;
            default -> MixerControl.Kind.KNOB;
        };
    }

    private static MixerControl knob (final ControllerSnapshot snapshot, final AutomationOverrides overrides, final int index, final MixerControl.Kind kind, final String name, final ParameterTargetSnapshot parameter, final boolean active, final RgbColor color, final VerticalMeter.Stereo meter)
    {
        final double range = snapshot.bridge ().encoderConfiguration ().valueUpperBound () - 1.0;
        final String label = TextContent.candidate (name, 24);
        return new MixerControl (index, kind, label.isBlank () ? "Parameter" : label,
            ratio (parameter.value () / range), parameter.modulatedValue () < 0 ? -1 : ratio (parameter.modulatedValue () / range),
            TextContent.candidate (parameter.displayedValue (), 48), active && parameter.enabled ().orElse (Boolean.TRUE).booleanValue (),
            overrides.of (parameter, snapshot), color, meter);
    }


    static MasterPagePresentation master (final ControllerSnapshot snapshot, final AutomationOverrides overrides, final MeterPeaks peaks)
    {
        final MasterSnapshot master = snapshot.bridge ().master ();
        final Map<ParameterSlot, ParameterTargetSnapshot> parameters = ParameterAlignment.targets (snapshot);
        final List<MixerControl> controls = new ArrayList<> (4);
        final List<ParameterSlot> slots = List.of (ParameterSlot.MASTER_MIX_VOLUME, ParameterSlot.MASTER_MIX_PAN, ParameterSlot.CUE_VOLUME, ParameterSlot.CUE_MIX);
        final List<String> labels = List.of ("Volume", "Pan", "Cue Volume", "Cue Mix");
        for (int index = 0; index < slots.size (); index++)
        {
            final ParameterTargetSnapshot parameter = parameters.get (slots.get (index));
            if (parameter == null) continue;
            controls.add (new MixerControl (index, index == 0 ? MixerControl.Kind.VOLUME : index == 1 ? MixerControl.Kind.PAN : MixerControl.Kind.KNOB, labels.get (index),
                ratio (parameter.value () / PARAMETER_MAXIMUM), parameter.modulatedValue () == -1 ? -1 : ratio (parameter.modulatedValue () / PARAMETER_MAXIMUM),
                parameter.displayedValue (), index >= 2 || master.trackActive (), overrides.of (parameter, snapshot), master.trackColor (),
                index == 0 ? peaks.master (snapshot) : VerticalMeter.Stereo.SILENT));
        }
        return new MasterPagePresentation (controls, new MasterPagePresentation.TrackFooter (master.trackName (), master.cursorPinned () ? DisplayIcon.PIN : DisplayIcon.MASTER,
            master.trackColor (), master.trackSelected (), master.trackActive ()), master.engineActive (), master.projectName (), master.canPrevious (), master.canNext (), master.projectDirty ());
    }

    static GlobalMixerPagePresentation global (final ControllerSnapshot snapshot, final GlobalMixerControlsView.Role role, final int sendIndex, final List<GlobalMixerMenu.Entry> menu, final AutomationOverrides overrides, final MeterPeaks peaks)
    {
        final List<GlobalMixerPagePresentation.Control> controls = new ArrayList<> (8);
        if (snapshot.bridge ().encoderConfiguration ().available ())
        {
            final double upper = snapshot.bridge ().encoderConfiguration ().valueUpperBound ();
            final List<TrackSnapshot> tracks = snapshot.bridge ().currentTrackBank ().tracks ();
            for (int index = 0; index < tracks.size (); index++)
            {
                final TrackSnapshot track = tracks.get (index);
                final ParameterTargetSnapshot parameter = GlobalMixerControlsView.alignedTarget (snapshot, role, sendIndex, index);
                if (!track.exists () || parameter == null || role == GlobalMixerControlsView.Role.SEND && parameter.name ().isBlank ()) continue;
                final boolean active = track.activated () && (role != GlobalMixerControlsView.Role.SEND || parameter.enabled ().orElse (Boolean.FALSE).booleanValue ());
                final GlobalMixerPagePresentation.Widget widget;
                final String displayed;
                if (role == GlobalMixerControlsView.Role.VOLUME)
                {
                    widget = GlobalMixerPagePresentation.Widget.VOLUME;
                    displayed = parameter.displayedValue ();
                }
                else if (role == GlobalMixerControlsView.Role.PAN)
                {
                    widget = GlobalMixerPagePresentation.Widget.PAN;
                    displayed = formatPan (parameter.value () / (upper - 1));
                }
                else
                {
                    // Preserve the inherited name-selected Send widget until a deliberate UI change.
                    widget = parameter.name ().contains ("Volume") ? GlobalMixerPagePresentation.Widget.SEND_VOLUME : "Pan".equals (parameter.name ()) || parameter.name ().contains ("Panning") ? GlobalMixerPagePresentation.Widget.PAN : GlobalMixerPagePresentation.Widget.RING;
                    displayed = parameter.displayedValue ().substring (0, Math.min (8, parameter.displayedValue ().length ()));
                }
                controls.add (new GlobalMixerPagePresentation.Control (index, widget, displayed,
                    ratio ((parameter.modulatedValue () == -1 ? parameter.value () : parameter.modulatedValue ()) / upper), active, overrides.of (parameter, snapshot), track.color (),
                    peaks.of (track.channelId (), snapshot.bridge ().currentTrackBank ().meters ().get (index), snapshot)));
            }
        }
        return new GlobalMixerPagePresentation (menu.stream ().map (entry -> new GlobalMixerPagePresentation.MenuItem (entry.text (), entry.selected (), entry.arrow ())).toList (), controls);
    }

    private static boolean touched (final ControllerSnapshot snapshot, final ParameterTargetSnapshot target) { return snapshot.bridge ().parameters ().touchLeases ().contains (target.target ()); }
    private static double ratio (final double value) { return Math.max (0, Math.min (1, value)); }

    private static String formatPan (final double normalized)
    {
        final double bipolar = 2 * normalized - 1;
        final int amount = (int) Math.round (100 * Math.abs (bipolar));
        return amount == 0 ? "C" : (bipolar < 0 ? "L " : "R ") + amount;
    }

    private static String trackType (final TrackSnapshot track)
    {
        if (track.canHoldNotes () && track.canHoldAudio ()) return "Hybrid";
        if (track.canHoldNotes ()) return "Instrument";
        if (track.canHoldAudio ()) return "Audio";
        return track.group () ? "Group" : "Track";
    }
}
