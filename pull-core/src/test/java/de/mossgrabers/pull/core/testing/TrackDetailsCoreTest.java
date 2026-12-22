// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import de.mossgrabers.pull.core.runtime.view.ControllerPages;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TrackDetailsCoreTest
{
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor COLOR = new RgbColor (31, 145, 210);
    private static final ControlId MUTE = PushControlIds.button ("ROW1_3");
    private static final ControlId PICKER = PushControlIds.button ("ROW1_8");
    private static final ControlId PAD = PushControlIds.pad (1);
    private static final DesiredNoteInputTranslation SILENT = DesiredNoteInputTranslation.silent ();

    @Test
    void detailsUseSelectedTrackWhileAnotherTrackIsPinnedAndWaitForMuteReadback ()
    {
        final FakeCoreHost host = openDetails (selected (12, "Bass", false));
        assertTrue (shows (host, "Instrument Track: Bass"));
        assertFalse (shows (host, "Instrument Track: Track 2"));
        final RgbColor before = host.effects ().desiredOutput ().lights ().get (MUTE);
        click (host, MUTE);
        assertEquals (new SetSelectedTrackBooleanEffect (12, "Bass", SelectedTrackBoolean.MUTED, true), host.effects ().executionOrder ().getLast ());
        assertEquals (before, host.effects ().desiredOutput ().lights ().get (MUTE));

        host.bridge (bridge (selected (12, "Bass", true), DesiredNoteInputTranslation.unowned ()));
        assertNotEquals (before, host.effects ().desiredOutput ().lights ().get (MUTE));

        host.controllerButton (MUTE, true);
        host.bridge (bridge (SelectedTrackSnapshot.empty (), DesiredNoteInputTranslation.unowned ()));
        host.controllerButton (MUTE, false);
        click (host, PICKER);
        assertEquals (1, host.effects ().executionOrder ().size ());
        assertEquals (OFF, host.effects ().desiredOutput ().lights ().get (MUTE));
        assertEquals (OFF, host.effects ().desiredOutput ().lights ().get (PICKER));
        assertTrue (shows (host, "Please select a track..."));
    }

    @Test
    void trackColorWaitsForNativeSilenceAndCancelsOnSelectionChange ()
    {
        final SelectedTrackSnapshot bass = selected (12, "Bass", false);
        final FakeCoreHost host = openDetails (bass);
        final DesiredControllerWorkspace original = host.effects ().desiredControllerWorkspace ();
        final DesiredNotePerformance bassPerformance = host.effects ().desiredNotePerformance ();
        assertEquals (ControllerPages.VS_LIVE_BANK, original.sessionBankShape ());
        assertEquals (DesiredNoteInputRoute.selectedTrack (12, "Bass"), bassPerformance.inputRoute ());
        click (host, PICKER);
        assertEquals (original, host.effects ().desiredControllerWorkspace ());
        assertEquals (SILENT, host.effects ().desiredNotePerformance ().translation ());
        assertEquals (DesiredNoteInputRoute.disabled (), host.effects ().desiredNotePerformance ().inputRoute ());
        assertEquals (OFF, host.effects ().desiredOutput ().lights ().get (PAD));
        host.controllerPad (PAD, true);
        host.controllerPad (PAD, false);
        assertTrue (host.effects ().executionOrder ().isEmpty ());

        host.bridge (bridge (bass, SILENT));
        assertEquals (original, host.effects ().desiredControllerWorkspace ());
        assertEquals (COLOR, host.effects ().desiredOutput ().lights ().get (PAD));
        host.controllerPad (PAD, true);
        final SelectedTrackSnapshot synth = selected (13, "Synth 1", false);
        host.bridge (bridge (synth, SILENT));
        host.controllerPad (PAD, false);
        assertTrue (host.effects ().executionOrder ().isEmpty ());
        assertEquals (original, host.effects ().desiredControllerWorkspace ());
        final DesiredNotePerformance synthPerformance = host.effects ().desiredNotePerformance ();
        assertEquals (DesiredNoteInputRoute.selectedTrack (13, "Synth 1"), synthPerformance.inputRoute ());
        assertTrue (shows (host, "Instrument Track: Synth 1"));

        click (host, PICKER);
        host.controllerPad (PAD, true);
        host.controllerPad (PAD, false);
        assertEquals (List.of (new SetSelectedTrackColorEffect (13, "Synth 1", COLOR)), host.effects ().executionOrder ());
        assertEquals (original, host.effects ().desiredControllerWorkspace ());
        assertEquals (synthPerformance, host.effects ().desiredNotePerformance ());
    }

    @Test
    void detailsWaitForTheSelectedTrackCursorWhenMasterIsSelected ()
    {
        final MasterSnapshot master = new MasterSnapshot (true, "Project", "Project", true, false, false, false, false, "Main", COLOR, true, true, false, 0, 0);
        final FakeCoreHost host = openDetails (bridge (selected (12, "Bass", false), DesiredNoteInputTranslation.unowned (), master));
        assertTrue (shows (host, "Please select a track..."));
        assertEquals (OFF, host.effects ().desiredOutput ().lights ().get (MUTE));
        click (host, MUTE);
        click (host, PICKER);
        assertTrue (host.effects ().executionOrder ().isEmpty ());

        final var selectedMaster = new SelectedTrackSnapshot (13, "master-id", "Main", 0, "Master", true, false, false, false, true, true,
            false, TrackMonitorMode.OFF, false, false, false, false, 0.5, 0.5, COLOR, false);
        host.bridge (bridge (selectedMaster, DesiredNoteInputTranslation.unowned (), master));
        assertTrue (shows (host, "Master Track: Main"));
        click (host, MUTE);
        assertEquals (List.of (new SetSelectedTrackBooleanEffect (13, "master-id", SelectedTrackBoolean.MUTED, true)), host.effects ().executionOrder ());
    }

    private static FakeCoreHost openDetails (final SelectedTrackSnapshot selected)
    {
        return openDetails (bridge (selected, DesiredNoteInputTranslation.unowned ()));
    }

    private static FakeCoreHost openDetails (final ControllerBridgeSnapshot bridge)
    {
        final PullCoreProvider provider = new PullCoreProvider ();
        final FakeCoreHost host = new FakeCoreHost (provider.create (), provider.descriptor ().requiredCapabilities ());
        host.initialBridge (bridge);
        host.start (Optional.empty ());
        host.requestPage (LegacyControllerPageRequest.Operation.TOGGLE_TEMPORARY, "TRACK_DETAILS");
        return host;
    }

    private static ControllerBridgeSnapshot bridge (final SelectedTrackSnapshot selected, final DesiredNoteInputTranslation translation)
    {
        return bridge (selected, translation, MasterSnapshot.empty ());
    }

    private static ControllerBridgeSnapshot bridge (final SelectedTrackSnapshot selected, final DesiredNoteInputTranslation translation, final MasterSnapshot master)
    {
        final var settings = new ControllerSettingsSnapshot (true, false, "VOLUME", 0, CursorSendBankSnapshot.empty (), false, 127,
            SessionSettingsSnapshot.empty (), ControllerHardwareSettingsSnapshot.empty (), RibbonSettingsSnapshot.empty (), 0, "Linear", List.of (COLOR), ScaleSettingsSnapshot.empty ());
        final var layout = new ControllerLayoutSnapshot (1, "WORKSPACE", "TRACK_DETAILS", false, false, 36, GridPressureConfiguration.OFF, translation);
        final var pinned = DevicePageGallery.sample (DevicePageState.Kind.TRACK_DETAILS);
        final var note = selected.exists () ? new NoteViewSnapshot (selected.generation (), selected.channelId (), selected.position (), ControllerNoteView.DRUM_PAD, true) : NoteViewSnapshot.empty ();
        return new ControllerBridgeSnapshot (TransportSnapshot.empty (), selected, SessionBankSnapshot.empty (), layout, note,
            NoteRepeatSnapshot.empty (), DrumContextSnapshot.empty (), ParameterBridgeSnapshot.empty (), ControllerMappingFeedbackSnapshot.empty (),
            master, ProjectSnapshot.empty (), AutomationSnapshot.empty (), EncoderConfigurationSnapshot.empty (), CurrentTrackBankSnapshot.empty (),
            TransportSettingsSnapshot.empty (), settings, ApplicationUiSnapshot.empty (), LegacyControllerPageRequests.empty (), BrowserSnapshot.empty (),
            ControllerHardwareSnapshot.empty (), new ControllerPageDisplaySnapshot ("TRACK_DETAILS", pinned));
    }

    private static SelectedTrackSnapshot selected (final long generation, final String name, final boolean muted)
    {
        return new SelectedTrackSnapshot (generation, name, name, 0, "Instrument", true, false, false, true, false, true,
            false, TrackMonitorMode.AUTO, muted, false, false, false, 0.5, 0.5, COLOR, false);
    }

    private static void click (final FakeCoreHost host, final ControlId button)
    {
        host.controllerButton (button, true);
        host.controllerButton (button, false);
    }

    private static boolean shows (final FakeCoreHost host, final String message)
    {
        return host.effects ().desiredOutput ().display ().commands ().stream ()
            .anyMatch (command -> command instanceof final DisplayCommand.TextBox text && message.equals (text.text ()));
    }
}
