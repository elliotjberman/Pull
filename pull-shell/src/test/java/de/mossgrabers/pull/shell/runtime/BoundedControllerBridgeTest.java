// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.runtime;

import de.mossgrabers.pull.shell.testing.TestProxies;
import de.mossgrabers.controller.ableton.push.PushConfiguration;
import de.mossgrabers.controller.ableton.push.controller.PushColorManager;
import de.mossgrabers.controller.ableton.push.controller.PushControlSurface;
import de.mossgrabers.controller.ableton.push.workspace.SessionBankRegistry;
import de.mossgrabers.framework.command.core.TriggerCommand;
import de.mossgrabers.framework.command.trigger.application.DeleteCommand;
import de.mossgrabers.framework.controller.ButtonID;
import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.controller.hardware.AbstractHwButton;
import de.mossgrabers.framework.controller.hardware.BindType;
import de.mossgrabers.framework.controller.hardware.IHwButton;
import de.mossgrabers.framework.controller.hardware.IHwLight;
import de.mossgrabers.framework.controller.hardware.IHwSurfaceFactory;
import de.mossgrabers.framework.controller.valuechanger.IValueChanger;
import de.mossgrabers.framework.controller.valuechanger.TwosComplementValueChanger;
import de.mossgrabers.framework.daw.IHost;
import de.mossgrabers.framework.daw.IApplication;
import de.mossgrabers.framework.daw.IModel;
import de.mossgrabers.framework.daw.IProject;
import de.mossgrabers.framework.daw.ITransport;
import de.mossgrabers.framework.daw.data.ICursorTrack;
import de.mossgrabers.framework.daw.data.IDrumDevice;
import de.mossgrabers.framework.daw.data.IDrumPad;
import de.mossgrabers.framework.daw.data.ISlot;
import de.mossgrabers.framework.daw.data.ITrack;
import de.mossgrabers.framework.daw.data.IMasterTrack;
import de.mossgrabers.framework.daw.data.bank.IDrumPadBank;
import de.mossgrabers.framework.daw.data.bank.ISlotBank;
import de.mossgrabers.framework.daw.data.bank.ITrackBank;
import de.mossgrabers.framework.daw.midi.IMidiInput;
import de.mossgrabers.framework.daw.midi.IMidiOutput;
import de.mossgrabers.framework.daw.midi.MidiSysExCallback;
import de.mossgrabers.framework.daw.midi.INoteInput;
import de.mossgrabers.framework.daw.midi.INoteRepeat;
import de.mossgrabers.framework.daw.midi.ArpeggiatorMode;
import de.mossgrabers.framework.daw.constants.Resolution;
import de.mossgrabers.framework.daw.midi.ISelectedTrackNoteTarget;
import de.mossgrabers.framework.daw.midi.SelectedTrackMonitorMode;
import de.mossgrabers.framework.daw.midi.SelectedTrackNoteTargetSnapshot;
import de.mossgrabers.framework.featuregroup.IMode;
import de.mossgrabers.framework.featuregroup.IView;
import de.mossgrabers.framework.mode.Modes;
import de.mossgrabers.framework.scale.Scales;
import de.mossgrabers.framework.utils.ButtonEvent;
import de.mossgrabers.framework.view.Views;
import de.mossgrabers.pull.core.api.BridgeSubscription;
import de.mossgrabers.pull.core.api.BrowserSnapshot;
import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ControllerHardwareSnapshot;
import de.mossgrabers.pull.core.api.ControllerMappingContext;
import de.mossgrabers.pull.core.api.ControllerMappingId;
import de.mossgrabers.pull.core.api.CoreControllerMappings;
import de.mossgrabers.pull.core.api.ControllerNoteView;
import de.mossgrabers.pull.core.api.DesiredBridgeSubscriptions;
import de.mossgrabers.pull.core.api.DesiredNoteRepeat;
import de.mossgrabers.pull.core.api.NoteRepeatMode;
import de.mossgrabers.pull.core.api.DesiredParameterBanks;
import de.mossgrabers.pull.core.api.DesiredParameterInteraction;
import de.mossgrabers.pull.core.api.DrumContextSnapshot;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterBankId;
import de.mossgrabers.pull.core.api.ParameterTargetRef;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.SessionBankShape;
import de.mossgrabers.pull.core.api.effect.SetSelectedTrackColorEffect;
import de.mossgrabers.pull.core.api.effect.SelectDrumPadEffect;
import de.mossgrabers.pull.core.api.effect.TapTempoEffect;
import de.mossgrabers.pull.core.api.effect.ProjectHistoryEffect;
import de.mossgrabers.pull.core.api.effect.ProjectHistoryAction;
import de.mossgrabers.pull.core.api.effect.SetDrumBankPositionEffect;
import de.mossgrabers.pull.core.api.effect.ShowHostNotificationEffect;
import de.mossgrabers.pull.core.api.effect.SetControllerMappingStorageEffect;
import de.mossgrabers.pull.core.api.effect.ConsumeControllerButtonEffect;
import de.mossgrabers.pull.core.api.effect.NavigateProjectEffect;
import de.mossgrabers.pull.core.api.effect.ProjectNavigationDirection;
import de.mossgrabers.pull.core.api.effect.SetProjectEngineEffect;
import de.mossgrabers.pull.core.api.effect.SetProjectTransportStateEffect;
import de.mossgrabers.pull.core.api.effect.SetNoteViewPreferenceEffect;
import de.mossgrabers.pull.core.api.effect.SelectedTrackAction;
import de.mossgrabers.pull.core.api.effect.SelectedTrackActionEffect;
import de.mossgrabers.pull.core.api.effect.SelectedTrackBoolean;
import de.mossgrabers.pull.core.api.effect.SendNoteInputMidiEffect;
import de.mossgrabers.pull.core.api.effect.SetSelectedTrackBooleanEffect;
import de.mossgrabers.pull.core.api.effect.SetParameterValueEffect;
import de.mossgrabers.pull.core.api.effect.SetTransportStateEffect;
import de.mossgrabers.pull.core.api.effect.TransportState;
import de.mossgrabers.pull.core.api.output.RgbColor;

import org.junit.jupiter.api.Test;

import com.bitwig.extension.callback.StringValueChangedCallback;
import com.bitwig.extension.controller.api.DocumentState;
import com.bitwig.extension.controller.api.SettableStringValue;
import com.bitwig.extension.controller.api.Setting;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import static de.mossgrabers.pull.shell.testing.TestProxies.proxy;
import static de.mossgrabers.pull.shell.testing.TestProxies.relaxedProxy;
import static de.mossgrabers.pull.shell.testing.TestProxies.relaxedValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * Safety-boundary tests for the permanent bounded controller bridge.
 */
class BoundedControllerBridgeTest
{
    @Test
    void hardwareIdentityWaitsForThePermanentInquiryResponseAndLaterSubscribedReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var requested = subscriptions (BridgeSubscription.CONTROLLER_HARDWARE);
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        assertEquals (ControllerHardwareSnapshot.empty (), fixture.bridge.snapshot ().controllerHardware ());

        // A standard short identity reply does not contain the Push-specific identity fields.
        fixture.hardwareInquiry.reply.handleMidi ("F07E7F060200211D0101000001020304F7");
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().controllerHardware ().available ());

        fixture.hardwareInquiry.reply.handleMidi ("F07E7F060200211D0101000001020301010000000802F7");
        assertFalse (fixture.bridge.snapshot ().controllerHardware ().available (), "incoming identity is not a published snapshot until later capture");
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        final var observed = new ControllerHardwareSnapshot (1, 1, 2, 131, 2, Integer.MIN_VALUE + 1);
        assertEquals (observed, fixture.bridge.snapshot ().controllerHardware (), "the raw signed serial is valid identity data");

        fixture.bridge.applyParameterLeases (Map.of (), DesiredParameterBanks.empty ());
        assertEquals (observed, fixture.bridge.snapshot ().controllerHardware (), "parameter read-back preserves other published domains");
        fixture.bridge.activateCoreGeneration (1);
        fixture.bridge.activateCoreGeneration (2);
        fixture.bridge.refresh (4, requested, DesiredParameterBanks.empty ());
        assertEquals (observed, fixture.bridge.snapshot ().controllerHardware (), "core replacement does not change observed hardware revision");
    }


    @Test
    void hardwareSubscriptionGatesSamplingAndObservesOnlyTheLatestCompleteTuple ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var requested = subscriptions (BridgeSubscription.CONTROLLER_HARDWARE);
        fixture.hardwareInquiry.reply.handleMidi ("F07E7F060200211D01010000010203017F7F7F7F0F02F7");
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        final var original = new ControllerHardwareSnapshot (1, 1, 2, 131, 2, -1);
        assertEquals (original, fixture.bridge.snapshot ().controllerHardware (), "serial -1 remains valid when the identity fields are observed");

        fixture.hardwareInquiry.allowSampling = false;
        fixture.bridge.refresh (2, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertEquals (ControllerHardwareSnapshot.empty (), fixture.bridge.snapshot ().controllerHardware ());
        fixture.hardwareInquiry.allowSampling = true;
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        assertEquals (original, fixture.bridge.snapshot ().controllerHardware (), "unchanged resubscription retains the observed revision");

        fixture.hardwareInquiry.allowSampling = false;
        fixture.hardwareInquiry.reply.handleMidi ("F07E7F060200211D0101000001030301010000000002F7");
        fixture.bridge.refresh (4, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        fixture.hardwareInquiry.reply.handleMidi ("F07E7F060200211D0101000001040301020000000003F7");
        fixture.bridge.refresh (5, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        fixture.hardwareInquiry.allowSampling = true;
        fixture.bridge.refresh (6, requested, DesiredParameterBanks.empty ());
        assertEquals (new ControllerHardwareSnapshot (2, 1, 4, 131, 3, 2), fixture.bridge.snapshot ().controllerHardware (), "generation counts observed tuples, not all physical replies");
    }


    @Test
    void rawBrowserObservationStartsFromAnAlreadyOpenBrowserWithoutAnObserverReplay ()
    {
        final BridgeFixture fixture = new BridgeFixture (true, null, true);
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.BROWSER), DesiredParameterBanks.empty ());
        assertEquals (new de.mossgrabers.pull.core.api.BrowserSnapshot (1, true), fixture.bridge.snapshot ().browser ());
        assertTrue (fixture.surface.getModeManager ().requests (true).requests ().isEmpty ());
    }

    @Test
    void rawBrowserObservationKeepsTheLatestActivityGenerationWithoutSelectingAPage ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.browserObserver.update (Boolean.FALSE);
        fixture.browserObserver.update (Boolean.TRUE);
        fixture.browserObserver.update (Boolean.FALSE);
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.BROWSER), DesiredParameterBanks.empty ());
        assertEquals (new de.mossgrabers.pull.core.api.BrowserSnapshot (3, false), fixture.bridge.snapshot ().browser ());
        assertTrue (fixture.surface.getModeManager ().requests (true).requests ().isEmpty ());
        fixture.bridge.refresh (2, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertEquals (de.mossgrabers.pull.core.api.BrowserSnapshot.empty (), fixture.bridge.snapshot ().browser ());
        fixture.bridge.refresh (3, subscriptions (BridgeSubscription.BROWSER), DesiredParameterBanks.empty ());
        assertEquals (new de.mossgrabers.pull.core.api.BrowserSnapshot (3, false), fixture.bridge.snapshot ().browser ());
    }

    @Test
    void admitsOnlyTheInstalledStableButtonConsumptionTargets ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("SELECT"))));
        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("DUPLICATE"))));
        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("RECORD"))));
        for (int index = 1; index <= 8; index++)
            fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("ROW1_" + index))));

        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("BROWSE"))));
        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("STOP_CLIP"))));
        assertThrows (IllegalArgumentException.class, () -> fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("ROW2_1"))));
    }


    @Test
    void coreConsumedDeleteChordSuppressesTheRealLegacyReleaseWithoutDisablingTheNextPress ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.surface.getViewManager ().register (Views.SESSION, relaxedProxy (IView.class));
        fixture.surface.getViewManager ().setActive (Views.SESSION);
        fixture.surface.addGraphicsDisplay (relaxedProxy (de.mossgrabers.framework.controller.display.IGraphicDisplay.class));
        final IModel model = proxy (IModel.class, (ignored, method, arguments) -> method.getName ().equals ("getApplication") ? fixture.application.proxy () : relaxedValue (method.getReturnType ()));
        final IHwButton delete = fixture.surface.createButton (ButtonID.DELETE, "Delete");
        delete.bind (new DeleteCommand<> (model, fixture.surface));

        delete.trigger (ButtonEvent.DOWN);
        fixture.bridge.apply (fixture.bridge.prepare (new ConsumeControllerButtonEffect (PushControlIds.button ("DELETE"))));
        delete.trigger (ButtonEvent.UP);
        assertEquals (0, fixture.application.deleteRequests, "a Device reset chord must not fall through to deleting the DAW selection");

        delete.trigger ();
        assertEquals (1, fixture.application.deleteRequests, "a fresh standalone press still runs the unchanged Delete command");
    }


    @Test
    void opaqueCorePageProjectionDoesNotNeedAnInstalledModeWhileLegacyPagesDo ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var page = pageState (1, de.mossgrabers.pull.core.api.ControllerPageRef.core ("new-page-with-no-enum"), 0);
        final var state = new de.mossgrabers.pull.core.api.DesiredControllerState (de.mossgrabers.pull.core.api.DesiredControllerWorkspace.empty (), de.mossgrabers.pull.core.api.DesiredNotePerformance.inactive (), page);
        assertEquals (state, fixture.bridge.prepareControllerState (state));
        fixture.bridge.applyControllerState (state);
        assertEquals (page, fixture.surface.getModeManager ().pageState ());
        assertNull (fixture.surface.getModeManager ().getActiveID ());
        assertFalse (fixture.bridge.supportsPageInput (page, PushControlIds.pad (1), de.mossgrabers.pull.core.api.event.InputKind.PAD), "a new page cannot acquire the retained grid");
        assertFalse (fixture.bridge.supportsPageLight (page, PushControlIds.button ("PLAY")), "page projection cannot acquire controller-level output");
        assertThrows (IllegalArgumentException.class, () -> fixture.surface.getModeManager ().prepare (
            pageState (2, de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("DEVICE_PARAMS"), 0)));
    }


    @Test
    void coreAndRetainedPagesAdmitOnlyTheirInstalledInputAndLightFootprints ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var page = pageState (1, de.mossgrabers.pull.core.api.ControllerPageRef.core ("test-page"), 0);
        final var device = pageState (1, de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("DEVICE_PARAMS"), 0);
        final var chains = pageState (2, de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("DEVICE_CHAINS"), 0);
        final var details = pageState (3, de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("TRACK_DETAILS"), 0);
        for (int index = 1; index <= 8; index++)
        {
            final var knob = PushControlIds.continuous ("KNOB" + index);
            for (final var kind: List.of (de.mossgrabers.pull.core.api.event.InputKind.RELATIVE, de.mossgrabers.pull.core.api.event.InputKind.TOUCH))
            {
                assertTrue (fixture.bridge.supportsPageInput (device, knob, kind));
                assertTrue (fixture.bridge.supportsPageInput (chains, knob, kind));
                assertTrue (fixture.bridge.supportsPageInput (page, knob, kind));
            }
            assertFalse (fixture.bridge.supportsPageInput (page, knob, de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
            assertFalse (fixture.bridge.supportsPageLight (page, knob));
            for (final String row: List.of ("ROW1_", "ROW2_"))
            {
                final var button = PushControlIds.button (row + index);
                assertTrue (fixture.bridge.supportsPageInput (page, button, de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
                assertTrue (fixture.bridge.supportsPageLight (page, button));
                assertFalse (fixture.bridge.supportsPageInput (page, button, de.mossgrabers.pull.core.api.event.InputKind.TOUCH));
                final boolean trackAction = "ROW1_".equals (row) && index != 7;
                assertEquals (trackAction, fixture.bridge.supportsPageInput (details, button, de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
                assertEquals (trackAction, fixture.bridge.supportsPageLight (details, button));
            }
            assertFalse (fixture.bridge.supportsPageInput (details, knob, de.mossgrabers.pull.core.api.event.InputKind.RELATIVE));
            assertFalse (fixture.bridge.supportsPageInput (device, PushControlIds.button ("ROW1_" + index), de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
            assertFalse (fixture.bridge.supportsPageInput (device, PushControlIds.button ("ROW2_" + index), de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
        }
        assertFalse (fixture.bridge.supportsPageInput (device, PushControlIds.button ("ARROW_RIGHT"), de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
        assertFalse (fixture.bridge.supportsPageLight (device, PushControlIds.button ("ROW1_1")));
        for (final String arrow: List.of ("ARROW_LEFT", "ARROW_RIGHT", "ARROW_UP", "ARROW_DOWN"))
            assertTrue (fixture.bridge.supportsPageInput (page, PushControlIds.button (arrow), de.mossgrabers.pull.core.api.event.InputKind.BUTTON));
    }


    @Test
    void pendingMusicalWorkspaceKeepsSessionGenerationUntilPhysicalReleaseAdmitsTheBank ()
    {
        final BridgeFixture fixture = new BridgeFixture (true, new MutableMixWindow ());
        fixture.surface.getViewManager ().register (Views.SESSION, relaxedProxy (IView.class));
        fixture.surface.getViewManager ().register (Views.WORKSPACE, (IView) Proxy.newProxyInstance (IView.class.getClassLoader (),
            new Class<?>[] { IView.class, de.mossgrabers.controller.ableton.push.workspace.WorkspaceFacetAdapter.class },
            (ignored, method, args) -> relaxedValue (method.getReturnType ())));
        final var fullShape = new SessionBankShape (8, 8);
        final var upperShape = new SessionBankShape (8, 4);
        final var inactive = de.mossgrabers.pull.core.api.DesiredNotePerformance.inactive ();
        final var full = new de.mossgrabers.pull.core.api.DesiredControllerState (
            new de.mossgrabers.pull.core.api.DesiredControllerWorkspace ("Session", Set.of (de.mossgrabers.pull.core.api.ControllerViewFacet.SESSION_GRID_FULL), fullShape), inactive);
        fixture.bridge.applyControllerState (fixture.bridge.prepareControllerState (full));
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SESSION_BANK), DesiredParameterBanks.empty ());
        final long originalGeneration = fixture.bridge.snapshot ().sessionBank ().generation ();

        final List<Integer> keys = new ArrayList<> (de.mossgrabers.pull.core.api.DesiredNoteInputTranslation.silent ().keyTranslation ());
        keys.set (36, Integer.valueOf (48));
        final var translation = new de.mossgrabers.pull.core.api.DesiredNoteInputTranslation (true, keys, de.mossgrabers.pull.core.api.DesiredNoteInputTranslation.silent ().velocityTranslation ());
        final var upper = new de.mossgrabers.pull.core.api.DesiredControllerState (
            new de.mossgrabers.pull.core.api.DesiredControllerWorkspace ("Upper", Set.of (de.mossgrabers.pull.core.api.ControllerViewFacet.SESSION_CLIP_GRID_UPPER, de.mossgrabers.pull.core.api.ControllerViewFacet.DRUM_CONTROLLER_LOWER), upperShape),
            new de.mossgrabers.pull.core.api.DesiredNotePerformance (inactive.layout (), de.mossgrabers.pull.core.api.DesiredNoteInputRoute.selectedTrack (fixture.selected.getGeneration (), fixture.selected.getChannelID ()), translation));
        final var idle = new java.util.concurrent.atomic.AtomicBoolean (false);
        fixture.bridge.setNoteInputLifecycleIdle (idle::get);
        for (int tick = 2; tick <= 4; tick++)
        {
            fixture.bridge.applyControllerState (fixture.bridge.prepareControllerState (upper));
            fixture.bridge.refresh (tick, subscriptions (BridgeSubscription.SESSION_BANK), DesiredParameterBanks.empty ());
            assertEquals (fullShape, fixture.bridge.snapshot ().sessionBank ().shape ());
            assertEquals (originalGeneration, fixture.bridge.snapshot ().sessionBank ().generation (), "a queued translation change cannot invalidate an unchanged bank on every replay");
        }

        idle.set (true);
        fixture.bridge.refresh (5, subscriptions (BridgeSubscription.SESSION_BANK), DesiredParameterBanks.empty ());
        assertEquals (upperShape, fixture.bridge.snapshot ().sessionBank ().shape ());
        assertEquals (originalGeneration + 1, fixture.bridge.snapshot ().sessionBank ().generation ());
        fixture.bridge.applyControllerState (fixture.bridge.prepareControllerState (upper));
        fixture.bridge.refresh (6, subscriptions (BridgeSubscription.SESSION_BANK), DesiredParameterBanks.empty ());
        assertEquals (originalGeneration + 1, fixture.bridge.snapshot ().sessionBank ().generation ());
    }


    @Test
    void trackColorWritesOnlyTheStillSelectedTrackAndReflectsLaterReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var subscriptions = subscriptions (BridgeSubscription.SELECTED_TRACK);
        final var color = new RgbColor (31, 145, 210);
        fixture.bridge.refresh (1, subscriptions, DesiredParameterBanks.empty ());
        final var stale = fixture.bridge.prepare (new SetSelectedTrackColorEffect (1, "track-a", color));
        fixture.selected.switchTo (2, "track-b");
        fixture.bridge.apply (stale);
        assertTrue (fixture.selected.colorWrites.isEmpty ());

        fixture.bridge.refresh (2, subscriptions, DesiredParameterBanks.empty ());
        final var original = fixture.bridge.snapshot ().selectedTrack ().color ();
        fixture.bridge.apply (fixture.bridge.prepare (new SetSelectedTrackColorEffect (2, "track-b", color)));
        assertEquals (List.of ("track-b:" + color), fixture.selected.colorWrites);
        assertEquals (original, fixture.bridge.snapshot ().selectedTrack ().color ());

        fixture.selected.observedColor = color;
        fixture.bridge.refresh (3, subscriptions, DesiredParameterBanks.empty ());
        assertEquals (color, fixture.bridge.snapshot ().selectedTrack ().color ());
    }


    @Test
    void pageInboxIsSubscriptionGatedReplayableAndFencesReplacementUntilAcknowledged ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var pages = fixture.surface.getModeManager ();
        pages.register (Modes.DEVICE_PARAMS, relaxedProxy (IMode.class));
        pages.apply (pageState (1, de.mossgrabers.pull.core.api.ControllerPageRef.core ("track", "TRACK"), 0));
        fixture.bridge.activateCoreGeneration (1);
        pages.setActive (Modes.DEVICE_PARAMS);
        assertFalse (fixture.bridge.canReplaceActiveCore ());
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.CONTROLLER_PAGES), DesiredParameterBanks.empty ());
        final var inbox = fixture.bridge.snapshot ().controllerPages ();
        assertEquals (1, inbox.requests ().size ());
        assertEquals (1, inbox.requests ().get (0).originPageRevision ());
        fixture.bridge.refresh (2, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().controllerPages ().requests ().isEmpty ());
        fixture.bridge.refresh (3, subscriptions (BridgeSubscription.CONTROLLER_PAGES), DesiredParameterBanks.empty ());
        assertEquals (inbox, fixture.bridge.snapshot ().controllerPages ());
        fixture.bridge.applyParameterLeases (Map.of (), new DesiredParameterBanks (Set.of (ParameterBankId.TRACK_VOLUME)));
        assertEquals (inbox, fixture.bridge.snapshot ().controllerPages ());
        pages.apply (pageState (2, de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("DEVICE_PARAMS"), 1));
        assertFalse (fixture.bridge.canReplaceActiveCore (), "an idle inbox still needs a bootstrap snapshot with its latest retired prefix");
        fixture.bridge.refresh (4, subscriptions (BridgeSubscription.CONTROLLER_PAGES), DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.canReplaceActiveCore ());
        assertEquals (1, fixture.bridge.snapshot ().controllerPages ().retiredSequence ());
        assertTrue (fixture.bridge.snapshot ().controllerPages ().requests ().isEmpty ());
    }


    private static de.mossgrabers.pull.core.api.DesiredControllerPageState pageState (final long revision, final de.mossgrabers.pull.core.api.ControllerPageRef page, final long acknowledged)
    {
        return new de.mossgrabers.pull.core.api.DesiredControllerPageState (revision, page, de.mossgrabers.pull.core.api.ControllerPageRef.none (), java.util.Optional.empty (), acknowledged);
    }


    @Test
    void layoutGenerationAdvancesOnlyWithAuthoritativeLayoutChanges ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.surface.getModeManager ().register (Modes.TRACK, relaxedProxy (IMode.class));
        fixture.surface.getViewManager ().register (Views.PLAY, relaxedProxy (IView.class));
        fixture.surface.getViewManager ().register (Views.SESSION, relaxedProxy (IView.class));
        fixture.surface.getModeManager ().setActive (Modes.TRACK);
        fixture.surface.getViewManager ().setActive (Views.PLAY);

        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.CONTROLLER_LAYOUT), DesiredParameterBanks.empty ());
        fixture.bridge.refresh (2, subscriptions (BridgeSubscription.CONTROLLER_LAYOUT), DesiredParameterBanks.empty ());
        final long playGeneration = fixture.bridge.snapshot ().layout ().generation ();
        fixture.bridge.refresh (3, subscriptions (BridgeSubscription.CONTROLLER_LAYOUT), DesiredParameterBanks.empty ());
        assertEquals (playGeneration, fixture.bridge.snapshot ().layout ().generation ());

        fixture.surface.getViewManager ().setActive (Views.SESSION);
        fixture.bridge.refresh (4, subscriptions (BridgeSubscription.CONTROLLER_LAYOUT), DesiredParameterBanks.empty ());
        assertEquals (playGeneration + 1, fixture.bridge.snapshot ().layout ().generation ());
    }


    @Test
    void noteViewPreferenceIsSelectedTargetFencedAtPrepareAndApply ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());
        final ControllerBridge.PreparedAction prepared = fixture.bridge.prepare (new SetNoteViewPreferenceEffect (1, "track-a", 2, ControllerNoteView.DRUM_PAD));

        fixture.selected.switchTo (2, "track-b");
        fixture.bridge.apply (prepared);
        assertNull (fixture.surface.getViewManager ().getPreferredView (2));

        fixture.bridge.refresh (2, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetNoteViewPreferenceEffect (2, "track-b", 2, ControllerNoteView.DRUM_PAD)));
        assertEquals (Views.DRUM_PAD, fixture.surface.getViewManager ().getPreferredView (2));
    }


    @Test
    void automaticRollRetiresActiveStateAndRestoresManualSettingsAfterLaterReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredNoteRepeat automatic = new DesiredNoteRepeat (true, true, NoteRepeatMode.UP, 0, 0.25, 0.5, false, false, true, true);

        fixture.bridge.applyNoteRepeat (automatic);
        for (int tick = 0; tick < 5; tick++)
            fixture.refreshNoteRepeat (tick + 1);

        assertTrue (fixture.noteRepeat.active);
        assertEquals (ArpeggiatorMode.UP, fixture.noteRepeat.mode);
        assertEquals (0, fixture.noteRepeat.octaves);
        assertEquals (0.25, fixture.noteRepeat.period);
        assertFalse (fixture.noteRepeat.latch);
        assertFalse (fixture.noteRepeat.freeRunning);
        assertTrue (fixture.noteRepeat.usePressure);
        assertTrue (fixture.noteRepeat.shuffle);

        fixture.bridge.applyNoteRepeat (DesiredNoteRepeat.unowned ());
        for (int tick = 0; tick < 5; tick++)
            fixture.refreshNoteRepeat (tick + 10);

        assertFalse (fixture.noteRepeat.active);
        assertFalse (fixture.configuration.isNoteRepeatActive ());
        assertEquals (1, fixture.configuration.activeWriteCount);
        assertEquals (ArpeggiatorMode.RANDOM, fixture.noteRepeat.mode);
        assertEquals (2, fixture.noteRepeat.octaves);
        assertEquals (1.0 / 3.0, fixture.noteRepeat.period);
        assertEquals (0.25, fixture.noteRepeat.noteLength);
        assertTrue (fixture.noteRepeat.latch);
        assertTrue (fixture.noteRepeat.freeRunning);
        assertFalse (fixture.noteRepeat.usePressure);
        assertFalse (fixture.noteRepeat.shuffle);

        fixture.configuration.toggleNoteRepeatActive ();
        fixture.configuration.advanceHost ();
        fixture.refreshNoteRepeat (100);
        assertTrue (fixture.configuration.isNoteRepeatActive ());
        assertTrue (fixture.noteRepeat.active);
    }


    @Test
    void automaticRollDoesNotLeakIntoAFormerlyInactiveManualRepeatState ()
    {
        final BridgeFixture fixture = new BridgeFixture (false);
        final DesiredNoteRepeat automatic = new DesiredNoteRepeat (true, true, NoteRepeatMode.UP, 0, 0.25, 0.5, false, false, true, true);

        fixture.bridge.applyNoteRepeat (automatic);
        for (int tick = 0; tick < 5; tick++)
            fixture.refreshNoteRepeat (tick + 1);

        fixture.bridge.applyNoteRepeat (DesiredNoteRepeat.unowned ());
        for (int tick = 0; tick < 5; tick++)
            fixture.refreshNoteRepeat (tick + 10);

        assertFalse (fixture.noteRepeat.active);
    }


    @Test
    void publishesOnlyRequestedDomainsAndClearsThemWhenUnsubscribed ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        assertFalse (fixture.bridge.refresh (1, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ()));
        assertEquals (ControllerBridgeSnapshot.empty (), fixture.bridge.snapshot ());
        assertEquals (0, fixture.selected.snapshotCount);
        assertEquals (0, fixture.transport.snapshotReadCount);

        fixture.application.engineActive = true;
        assertTrue (fixture.bridge.refresh (2, subscriptions (BridgeSubscription.TRANSPORT, BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ()));
        assertTrue (fixture.bridge.snapshot ().transport ().available ());
        assertTrue (fixture.bridge.snapshot ().transport ().engineActive ());
        assertTrue (fixture.bridge.snapshot ().selectedTrack ().exists ());
        assertEquals (1, fixture.selected.snapshotCount);
        assertTrue (fixture.transport.snapshotReadCount > 0);

        final int transportReads = fixture.transport.snapshotReadCount;
        assertTrue (fixture.bridge.refresh (3, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ()));
        assertEquals (ControllerBridgeSnapshot.empty (), fixture.bridge.snapshot ());
        assertEquals (1, fixture.selected.snapshotCount);
        assertEquals (transportReads, fixture.transport.snapshotReadCount);
    }


    @Test
    void publishesSemanticMappingFeedbackOnlyWhileItsDomainIsRequested ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        fixture.bridge.refresh (1, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().controllerMappingFeedback ().available ());
        assertTrue (fixture.bridge.snapshot ().controllerMappingFeedback ().targets ().isEmpty ());

        assertTrue (fixture.bridge.refresh (2, subscriptions (BridgeSubscription.CONTROLLER_MAPPING_FEEDBACK), DesiredParameterBanks.empty ()));
        assertTrue (fixture.bridge.snapshot ().controllerMappingFeedback ().available ());
        final Set<ControllerMappingId> installed = new HashSet<> (CoreControllerMappings.DRUM_CONTROL_PADS);
        installed.addAll (CoreControllerMappings.TRACK_CONTROL_PADS);
        assertEquals (installed, fixture.bridge.snapshot ().controllerMappingFeedback ().targets ().keySet ());
        assertTrue (fixture.bridge.snapshot ().controllerMappingFeedback ().targets ().values ().stream ().allMatch (target -> !target.hasTarget () && target.value () == 0.8));
        assertTrue (fixture.bridge.snapshot ().controllerMappingFeedback ().storage ().available ());

        assertTrue (fixture.bridge.refresh (3, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ()));
        assertFalse (fixture.bridge.snapshot ().controllerMappingFeedback ().available ());
        assertTrue (fixture.bridge.snapshot ().controllerMappingFeedback ().targets ().isEmpty ());
        assertFalse (fixture.bridge.snapshot ().controllerMappingFeedback ().storage ().available ());
    }


    @Test
    void mappingStorageApplyRechecksSelectedOwnerAndWaitsForLaterHostObservation ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final ControllerMappingContext original = fixture.mappingContext ();
        assertTrue (fixture.bridge.controllerMappingContextMatches (original));
        assertFalse (fixture.bridge.controllerMappingContextMatches (ControllerMappingContext.empty ()));
        final ControllerBridge.PreparedAction prepared = fixture.bridge.prepare (new SetControllerMappingStorageEffect (original, "", "owner-a payload"));

        fixture.selected.switchTo (2, "track-b");
        assertFalse (fixture.bridge.controllerMappingContextMatches (original));
        fixture.bridge.apply (prepared);
        assertTrue (fixture.mappingStorage.submitted.isEmpty ());

        final ControllerMappingContext current = fixture.mappingContext ();
        fixture.bridge.apply (fixture.bridge.prepare (new SetControllerMappingStorageEffect (current, "", "owner-b payload")));
        assertEquals (List.of ("owner-b payload"), fixture.mappingStorage.submitted);
        fixture.bridge.refresh (2, subscriptions (BridgeSubscription.CONTROLLER_MAPPING_FEEDBACK), DesiredParameterBanks.empty ());
        assertEquals ("", fixture.bridge.snapshot ().controllerMappingFeedback ().storage ().value (), "a submission is not persisted readback");

        fixture.mappingStorage.currentValue = "owner-b payload";
        assertFalse (fixture.bridge.controllerMappingContextMatches (current), "live storage changed before its observer revision arrived");
        fixture.mappingStorage.deliver ();
        fixture.bridge.refresh (3, subscriptions (BridgeSubscription.CONTROLLER_MAPPING_FEEDBACK), DesiredParameterBanks.empty ());
        assertEquals ("owner-b payload", fixture.bridge.snapshot ().controllerMappingFeedback ().storage ().value ());
        assertFalse (fixture.bridge.controllerMappingContextMatches (current));
        assertTrue (fixture.bridge.controllerMappingContextMatches (fixture.mappingContext ()));
    }


    @Test
    void mappingStorageRevisionAndDocumentChangesInvalidatePreparedWrites ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final ControllerMappingContext initial = fixture.mappingContext ();
        final ControllerBridge.PreparedAction beforeDelivery = fixture.bridge.prepare (new SetControllerMappingStorageEffect (initial, "", "stale revision"));
        fixture.mappingStorage.deliver ();
        assertFalse (fixture.bridge.controllerMappingContextMatches (initial));
        fixture.bridge.apply (beforeDelivery);
        assertTrue (fixture.mappingStorage.submitted.isEmpty ());

        final ControllerMappingContext beforeSwitch = fixture.mappingContext ();
        final ControllerBridge.PreparedAction beforeDocument = fixture.bridge.prepare (new SetControllerMappingStorageEffect (beforeSwitch, "", "stale document"));
        fixture.mappingStorage.documentId = "document-b";
        assertFalse (fixture.bridge.controllerMappingContextMatches (beforeSwitch));
        fixture.bridge.apply (beforeDocument);
        assertTrue (fixture.mappingStorage.submitted.isEmpty ());

        final ControllerMappingContext current = fixture.mappingContext ();
        assertEquals ("document-b", current.documentId ());
        assertTrue (fixture.bridge.controllerMappingContextMatches (current));
        fixture.bridge.apply (fixture.bridge.prepare (new SetControllerMappingStorageEffect (current, "wrong baseline", "rejected")));
        assertTrue (fixture.mappingStorage.submitted.isEmpty ());
    }


    @Test
    void projectNavigationWaitsForAuthoritativeIdentityAndLearnsABoundary ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions master = subscriptions (BridgeSubscription.MASTER);
        fixture.bridge.refresh (1, master, DesiredParameterBanks.empty ());

        fixture.bridge.apply (fixture.bridge.prepare (new NavigateProjectEffect ("project-a", ProjectNavigationDirection.PREVIOUS)));
        assertEquals (1, fixture.project.previousCount);
        assertEquals (0, fixture.project.nextCount);

        final ControllerBridge.PreparedAction ignoredWhilePending = fixture.bridge.prepare (new NavigateProjectEffect ("project-a", ProjectNavigationDirection.NEXT));
        fixture.bridge.apply (ignoredWhilePending);
        assertEquals (0, fixture.project.nextCount);

        for (int tick = 0; tick < 100; tick++)
            fixture.bridge.refresh (2 + tick, master, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().master ().commandPending ());
        assertFalse (fixture.bridge.snapshot ().master ().canPrevious ());
        assertTrue (fixture.bridge.snapshot ().master ().canNext ());
    }


    @Test
    void successfulNavigationAndEngineChangesRequireLaterHostReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions master = subscriptions (BridgeSubscription.MASTER);
        fixture.bridge.refresh (1, master, DesiredParameterBanks.empty ());

        fixture.bridge.apply (fixture.bridge.prepare (new NavigateProjectEffect ("project-a", ProjectNavigationDirection.NEXT)));
        fixture.project.identity = "project-b";
        fixture.bridge.refresh (2, master, DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().master ().commandPending ());
        fixture.bridge.refresh (3, master, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().master ().commandPending ());
        assertTrue (fixture.bridge.snapshot ().master ().canPrevious ());

        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectEngineEffect ("project-b", true)));
        assertEquals (1, fixture.application.engineWriteCount);
        assertFalse (fixture.application.engineActive);
        fixture.bridge.refresh (4, master, DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().master ().commandPending ());
        fixture.application.engineActive = true;
        fixture.bridge.refresh (5, master, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().master ().commandPending ());
        assertTrue (fixture.bridge.snapshot ().master ().engineActive ());
    }


    @Test
    void remoteProjectTransportSurvivesCoreQuarantineAndReturnsAfterReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.project.identity = "project-b";
        fixture.application.engineActive = false;
        fixture.transport.playing = true;
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());

        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect (
            "project-b", "project-a", TransportState.PLAYING, false)));
        assertEquals (1, fixture.project.previousCount);
        fixture.bridge.abandonActiveCore ();
        assertTrue (fixture.bridge.canReplaceActiveCore ());

        fixture.project.identity = "project-a";
        fixture.application.engineActive = true;
        fixture.bridge.refresh (2, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        assertEquals (1, fixture.transport.stopCount);
        assertTrue (fixture.transport.playing);
        assertTrue (fixture.bridge.snapshot ().project ().commandPending ());

        fixture.bridge.refresh (4, requested, DesiredParameterBanks.empty ());
        assertEquals (0, fixture.project.nextCount);
        fixture.transport.playing = false;
        fixture.bridge.refresh (5, requested, DesiredParameterBanks.empty ());
        assertEquals (1, fixture.project.nextCount);

        fixture.project.identity = "project-b";
        fixture.application.engineActive = false;
        fixture.bridge.refresh (6, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (7, requested, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().project ().commandPending ());
        assertEquals ("project-b", fixture.bridge.snapshot ().project ().projectIdentity ());
    }


    @Test
    void delayedRemoteTransportAcknowledgementRetainsTargetAndNeverUsesTimeoutAsSuccess ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.project.identity = "project-b";
        fixture.transport.playing = true;
        fixture.bridge.refresh (0, requested, DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect (
            "project-b", "project-a", TransportState.PLAYING, false)));
        fixture.project.identity = "project-a";
        fixture.application.engineActive = true;
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        for (int tick = 0; tick < 32; tick++)
            fixture.bridge.refresh (3_000_000_000L + tick, requested, DesiredParameterBanks.empty ());

        assertEquals (1, fixture.transport.stopCount, "an unresolved submission is never retried");
        assertEquals (0, fixture.project.nextCount, "elapsed time does not permit leaving the target");
        assertTrue (fixture.bridge.snapshot ().project ().commandPending ());
        assertEquals (1, fixture.warnings.stream ().filter (message -> message.contains ("transport request remains unacknowledged")).count ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect (
            "project-a", "project-a", TransportState.PLAYING, false)));
        assertEquals (1, fixture.transport.stopCount, "dependent requests cannot bypass the retained lane");

        fixture.transport.playing = false;
        fixture.bridge.refresh (4_000_000_000L, requested, DesiredParameterBanks.empty ());
        assertEquals (1, fixture.project.nextCount, "late authoritative state permits the exact return");
        fixture.project.identity = "project-b";
        fixture.application.engineActive = false;
        fixture.bridge.refresh (4_000_000_001L, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (4_000_000_002L, requested, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().project ().commandPending ());
    }


    @Test
    void engineAcknowledgementDeadlineWarnsOnceAndContextChangeAbandonsWithoutRetry ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.MASTER);
        fixture.bridge.refresh (0, requested, DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectEngineEffect ("project-a", true)));
        fixture.bridge.refresh (3_000_000_000L, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (4_000_000_000L, requested, DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().master ().commandPending ());
        assertFalse (fixture.bridge.snapshot ().master ().engineActive ());
        assertEquals (1, fixture.warnings.size ());
        assertEquals (1, fixture.application.engineWriteCount);
        fixture.application.engineActive = true;
        fixture.bridge.refresh (5_000_000_000L, requested, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().master ().commandPending ());

        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectEngineEffect ("project-a", false)));
        fixture.project.identity = "project-b";
        fixture.bridge.refresh (6_000_000_000L, requested, DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().master ().commandPending ());
        fixture.application.engineActive = false;
        fixture.bridge.refresh (7_000_000_000L, requested, DesiredParameterBanks.empty ());
        assertEquals (2, fixture.application.engineWriteCount, "context loss cannot replay an old request on the new project");
        assertTrue (fixture.warnings.stream ().anyMatch (message -> message.contains ("abandoned without acknowledgement")));
    }


    @Test
    void timedOutRemoteReturnRetainsTheLaneAndRetriesUntilOriginReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.project.identity = "project-b";
        fixture.transport.playing = true;
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect (
            "project-b", "project-a", TransportState.PLAYING, false)));

        fixture.project.identity = "project-a";
        fixture.application.engineActive = true;
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        fixture.transport.playing = false;
        fixture.bridge.refresh (4, requested, DesiredParameterBanks.empty ());
        assertEquals (1, fixture.project.nextCount);

        for (int tick = 0; tick < 100; tick++)
            fixture.bridge.refresh (5 + tick, requested, DesiredParameterBanks.empty ());

        assertTrue (fixture.bridge.snapshot ().project ().commandPending ());
        assertTrue (fixture.project.nextCount >= 2, "the exact return is retried after timeout");
        assertTrue (fixture.bridge.canReplaceActiveCore ());

        fixture.project.identity = "project-b";
        fixture.application.engineActive = false;
        fixture.bridge.refresh (106, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (107, requested, DesiredParameterBanks.empty ());

        assertFalse (fixture.bridge.snapshot ().project ().commandPending ());
        assertEquals ("project-b", fixture.bridge.snapshot ().project ().projectIdentity ());
    }


    @Test
    void unexpectedProjectChangeRetainsTheLaneUntilOriginReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.project.identity = "project-b";
        fixture.transport.playing = true;
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect (
            "project-b", "project-a", TransportState.PLAYING, false)));

        fixture.project.identity = "project-a";
        fixture.application.engineActive = true;
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        assertEquals (1, fixture.transport.stopCount);

        fixture.project.identity = "project-c";
        fixture.bridge.refresh (4, requested, DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().project ().commandPending ());
        assertTrue (fixture.bridge.canReplaceActiveCore ());

        fixture.project.identity = "project-b";
        fixture.application.engineActive = false;
        fixture.bridge.refresh (5, requested, DesiredParameterBanks.empty ());
        fixture.bridge.refresh (6, requested, DesiredParameterBanks.empty ());

        assertFalse (fixture.bridge.snapshot ().project ().commandPending ());
        assertEquals ("project-b", fixture.bridge.snapshot ().project ().projectIdentity ());
    }


    @Test
    void failedMidiCleanupCannotPreventParameterRestore ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredParameterBanks parameterBanks = new DesiredParameterBanks (Set.of (ParameterBankId.GLOBAL));
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.PARAMETERS), parameterBanks);
        final ParameterTargetRef tempo = fixture.bridge.snapshot ().parameters ().slots ().get (ParameterSlot.TEMPO).target ();
        final DesiredParameterInteraction interaction = new DesiredParameterInteraction (1, false, Map.of (tempo, 120.0), Set.of (), Set.of (), 0);
        final Map<ParameterTargetRef, ControllerBridge.ParameterLease> leases = fixture.bridge.prepareParameterLeases (interaction, parameterBanks);
        fixture.bridge.applyParameterLeases (leases, parameterBanks);
        fixture.bridge.apply (fixture.bridge.prepare (new SetParameterValueEffect (tempo, 98), leases));
        applyMidi (fixture, 0xB1, 74, 99);
        fixture.failNeutralMidi = true;

        fixture.bridge.abandonActiveCore ();

        assertEquals (120, fixture.transport.tempo);
    }


    @Test
    void nativeHistoryCommandsRecheckTheExactProjectAndAvailabilityAtApply ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.application.canUndo = true;
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.PROJECT), DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().project ().canUndo ());
        assertFalse (fixture.bridge.snapshot ().project ().canRedo ());
        final var undo = fixture.bridge.prepare (new ProjectHistoryEffect ("project-a", ProjectHistoryAction.UNDO));
        assertTrue (fixture.application.historyRequests.isEmpty ());
        fixture.bridge.apply (undo);
        assertEquals (List.of ("undo"), fixture.application.historyRequests);
        assertTrue (fixture.bridge.snapshot ().project ().canUndo (), "command submission cannot rewrite availability");

        fixture.project.identity = "project-b";
        fixture.bridge.apply (undo);
        fixture.bridge.apply (fixture.bridge.prepare (new ProjectHistoryEffect ("project-a", ProjectHistoryAction.UNDO)));
        assertEquals (List.of ("undo"), fixture.application.historyRequests);
        fixture.project.identity = "project-a";
        fixture.application.canUndo = false;
        fixture.bridge.apply (undo);
        assertEquals (List.of ("undo"), fixture.application.historyRequests);

        fixture.application.canRedo = true;
        fixture.bridge.refresh (2, subscriptions (BridgeSubscription.PROJECT), DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().project ().canUndo ());
        assertTrue (fixture.bridge.snapshot ().project ().canRedo ());
        fixture.bridge.apply (fixture.bridge.prepare (new ProjectHistoryEffect ("project-a", ProjectHistoryAction.REDO)));
        assertEquals (List.of ("undo", "redo"), fixture.application.historyRequests);
    }


    @Test
    void nativeTempoTapRechecksProjectAndEngineAndDoesNotInventTempoReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.application.engineActive = true;
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        final var prepared = fixture.bridge.prepare (new TapTempoEffect ("project-a"));
        assertEquals (0, fixture.transport.tapCount);
        fixture.bridge.apply (prepared);
        assertEquals (1, fixture.transport.tapCount);
        assertEquals (120, fixture.bridge.snapshot ().transport ().tempo ());

        fixture.project.identity = "project-b";
        fixture.bridge.apply (prepared);
        fixture.bridge.apply (fixture.bridge.prepare (new TapTempoEffect ("project-a")));
        assertEquals (1, fixture.transport.tapCount);
        fixture.project.identity = "project-a";
        fixture.application.engineActive = false;
        fixture.bridge.apply (prepared);
        final var inactive = fixture.bridge.prepare (new TapTempoEffect ("project-a"));
        fixture.application.engineActive = true;
        fixture.bridge.apply (inactive);
        assertEquals (1, fixture.transport.tapCount);

        fixture.transport.tempo = 123.45;
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        assertEquals (123.45, fixture.bridge.snapshot ().transport ().tempo ());
    }


    @Test
    void masterMeterPublishesAuthoritativeReadbackWheneverMasterIsSubscribed ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.MASTER), DesiredParameterBanks.empty ());

        assertEquals (64, fixture.bridge.snapshot ().master ().vuLeft ());
        assertEquals (32, fixture.bridge.snapshot ().master ().vuRight ());
    }


    @Test
    void lightweightProjectSubscriptionDoesNotSampleMasterMeters ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.PROJECT), DesiredParameterBanks.empty ());

        assertTrue (fixture.bridge.snapshot ().project ().available ());
        assertEquals ("project-a", fixture.bridge.snapshot ().project ().projectIdentity ());
        assertEquals (0, fixture.masterVuReadCount);
        assertEquals (de.mossgrabers.pull.core.api.MasterSnapshot.empty (), fixture.bridge.snapshot ().master ());
    }


    @Test
    void projectTransportEffectRechecksVisibleProjectAtApplyTime ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.PROJECT, BridgeSubscription.TRANSPORT);
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        final ControllerBridge.PreparedAction stale = fixture.bridge.prepare (
            new SetProjectTransportStateEffect ("project-a", "project-a", TransportState.PLAYING, true));

        fixture.project.identity = "project-b";
        fixture.bridge.apply (stale);
        assertEquals (0, fixture.transport.playCount);

        fixture.project.identity = "project-a";
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        fixture.bridge.apply (fixture.bridge.prepare (new SetProjectTransportStateEffect ("project-a", "project-a", TransportState.PLAYING, true)));
        assertEquals (1, fixture.transport.playCount);
        assertFalse (fixture.bridge.snapshot ().transport ().playing ());

        fixture.transport.playing = true;
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        assertTrue (fixture.bridge.snapshot ().transport ().playing ());
    }


    @Test
    void appliesRecordingAndArrangerOverdubAsAbsoluteStates ()
    {
        final BridgeFixture fixture = new BridgeFixture ();

        fixture.bridge.apply (fixture.bridge.prepare (new SetTransportStateEffect (TransportState.RECORDING, true)));
        fixture.bridge.apply (fixture.bridge.prepare (new SetTransportStateEffect (TransportState.ARRANGER_OVERDUB, true)));
        fixture.bridge.apply (fixture.bridge.prepare (new SetTransportStateEffect (TransportState.RECORDING, false)));
        fixture.bridge.apply (fixture.bridge.prepare (new SetTransportStateEffect (TransportState.ARRANGER_OVERDUB, false)));

        assertEquals (List.of (
            "setRecording:true",
            "setArrangerOverdub:true",
            "setRecording:false",
            "setArrangerOverdub:false"), fixture.transport.writes);
        assertFalse (fixture.transport.recording);
        assertFalse (fixture.transport.arrangerOverdub);
    }


    @Test
    void commitsExactParameterLeasesIntoTheImmediateHotReloadSnapshot ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredParameterBanks parameterBanks = new DesiredParameterBanks (Set.of (ParameterBankId.GLOBAL));
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.PARAMETERS), parameterBanks);
        final ParameterTargetRef tempo = fixture.bridge.snapshot ().parameters ().slots ().get (ParameterSlot.TEMPO).target ();
        final DesiredParameterInteraction interaction = new DesiredParameterInteraction (1, false, Map.of (tempo, 120.0), Set.of (), Set.of (), 0);
        final Map<ParameterTargetRef, ControllerBridge.ParameterLease> prepared = fixture.bridge.prepareParameterLeases (interaction, parameterBanks);
        final ControllerBridge.PreparedAction restore = fixture.bridge.prepare (new SetParameterValueEffect (tempo, 98), prepared);

        assertTrue (fixture.bridge.applyParameterLeases (prepared, parameterBanks));
        assertEquals (Map.of (tempo, 120.0), fixture.bridge.snapshot ().parameters ().retainedBaselines ());
        fixture.bridge.apply (restore);
        assertEquals (98, fixture.transport.tempo);
    }


    @Test
    void visibleParameterTargetsWaitForIndependentPoolReadbackAfterBankNavigation ()
    {
        final MutableMixWindow window = new MutableMixWindow ();
        final BridgeFixture fixture = new BridgeFixture (true, window);
        final DesiredParameterBanks banks = new DesiredParameterBanks (Set.of (ParameterBankId.TRACK_VOLUME));
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.CURRENT_TRACK_BANK, BridgeSubscription.PARAMETERS);
        fixture.bridge.refresh (1, requested, banks);
        assertTrue (fixture.bridge.snapshot ().parameters ().slots ().isEmpty ());
        window.advanceAssignments ();
        fixture.bridge.refresh (2, requested, banks);
        final var before = fixture.bridge.snapshot ();
        assertEquals ("a-0", before.currentTrackBank ().tracks ().getFirst ().track ().channelId ());
        assertEquals ("a-0", before.parameters ().slots ().get (ParameterSlot.trackVolume (0)).identity ().ownerId ());

        window.prefix = "b";
        assertTrue (fixture.bridge.applyParameterLeases (Map.of (), banks));
        final var betweenSamples = fixture.bridge.snapshot ();
        assertEquals (before.currentTrackBank (), betweenSamples.currentTrackBank ());
        assertTrue (betweenSamples.parameters ().slots ().isEmpty (), "the rebound bank cannot publish either the old target or an unobserved new assignment");

        fixture.bridge.refresh (3, requested, banks);
        assertTrue (fixture.bridge.snapshot ().parameters ().slots ().isEmpty ());
        window.advanceAssignments ();
        fixture.bridge.refresh (4, requested, banks);
        final var after = fixture.bridge.snapshot ();
        assertEquals (after.currentTrackBank ().tracks ().getFirst ().track ().channelId (), after.parameters ().slots ().get (ParameterSlot.trackVolume (0)).identity ().ownerId ());
        assertEquals ("channel-volume", after.parameters ().slots ().get (ParameterSlot.trackVolume (0)).identity ().domain ());
    }


    @Test
    void rejectsPreparedSelectedTrackActionAfterTargetHandoff ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());
        final ControllerBridge.PreparedAction prepared = fixture.bridge.prepare (
            new SetSelectedTrackBooleanEffect (1, "track-a", SelectedTrackBoolean.RECORD_ARMED, true));

        fixture.selected.switchTo (2, "track-b");
        fixture.bridge.apply (prepared);

        assertEquals (0, fixture.selected.armedWriteCount);
    }


    @Test
    void createsANewClipThroughTheDisplayIndependentSelectedTrackAction ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());

        fixture.bridge.apply (fixture.bridge.prepare (
            new SelectedTrackActionEffect (1, "track-a", SelectedTrackAction.CREATE_NEW_CLIP)));

        assertEquals (1, fixture.newClipCount);
    }


    @Test
    void keepsQuantizedAndImmediateSelectedTrackStopActuatorsDistinct ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());

        fixture.bridge.apply (fixture.bridge.prepare (
            new SelectedTrackActionEffect (1, "track-a", SelectedTrackAction.STOP)));
        fixture.bridge.apply (fixture.bridge.prepare (
            new SelectedTrackActionEffect (1, "track-a", SelectedTrackAction.STOP_IMMEDIATELY)));

        assertEquals (1, fixture.selected.stopCount);
        assertEquals (1, fixture.selected.immediateStopCount);
    }


    @Test
    void drumStateAndDrumEffectsFollowTheGroupChildOnlyWhileItIsEngaged ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.selected.group = true;
        fixture.selected.children = List.of (new de.mossgrabers.framework.daw.midi.GroupChild ("child-a", true, true));
        final DesiredBridgeSubscriptions wanted = new DesiredBridgeSubscriptions (Set.of (BridgeSubscription.SELECTED_TRACK, BridgeSubscription.NOTE_VIEW, BridgeSubscription.DRUM_PADS),
            de.mossgrabers.pull.core.api.DesiredClipScan.inactive (), new de.mossgrabers.pull.core.api.DesiredPadsTarget (1, "track-a", "child-a"));

        fixture.bridge.refresh (1, wanted, DesiredParameterBanks.empty ());
        assertEquals (List.of ("track-a/child-a"), fixture.selected.padsRequests);
        assertEquals (new de.mossgrabers.pull.core.api.GroupChildrenSnapshot (1, "track-a", List.of (new de.mossgrabers.pull.core.api.GroupChildrenSnapshot.Child ("child-a", true, true)), false),
            fixture.bridge.snapshot ().noteView ().groupChildren ());
        assertEquals ("track-a", fixture.bridge.snapshot ().noteView ().padsTrack ().channelId (), "a requested child is not the pads track until the host shows it");
        assertEquals ("track-a", fixture.bridge.snapshot ().drum ().targetChannelId ());

        fixture.selected.pads.engage ("child-a", 5);
        fixture.bridge.refresh (2, wanted, DesiredParameterBanks.empty ());
        final DrumContextSnapshot drum = fixture.bridge.snapshot ().drum ();
        assertEquals ("child-a", drum.targetChannelId ());
        assertEquals (5, drum.targetGeneration ());
        assertEquals ("child-a", fixture.bridge.snapshot ().noteView ().padsTrack ().channelId ());
        assertEquals (5, fixture.bridge.snapshot ().noteView ().padsTrack ().generation ());
        assertEquals ("track-a", fixture.bridge.snapshot ().selectedTrack ().channelId (), "selection stays on the group");

        final ControllerBridge.PreparedAction prepared = fixture.bridge.prepare (new SelectDrumPadEffect (drum.generation (), drum.targetChannelId (), 0));
        fixture.selected.pads.disengage ();
        fixture.bridge.apply (prepared);
        assertEquals (0, fixture.drum.selectionCount, "an effect prepared for the child is dropped once the child is not engaged");
        fixture.selected.pads.engage ("child-a", 5);
        fixture.bridge.apply (prepared);
        assertEquals (1, fixture.drum.selectionCount);
    }


    @Test
    void aLearnedMappingBelongsToThePadsTrackAndNotToTheGroupAroundIt ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.selected.group = true;
        final ControllerMappingContext group = fixture.mappingContext ();
        final ControllerMappingContext child = new ControllerMappingContext (5, "child-a", group.storageRevision (), group.documentId ());
        assertTrue (fixture.bridge.controllerMappingContextMatches (group));
        assertFalse (fixture.bridge.controllerMappingContextMatches (child));

        fixture.selected.pads.engage ("child-a", 5);

        assertTrue (fixture.bridge.controllerMappingContextMatches (child));
        assertFalse (fixture.bridge.controllerMappingContextMatches (group), "a context captured before the child was engaged is stale");
    }


    @Test
    void aPadsRequestMadeUnderAnotherSelectionIsNotForwarded ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.selected.group = true;
        final Set<BridgeSubscription> domains = Set.of (BridgeSubscription.SELECTED_TRACK, BridgeSubscription.NOTE_VIEW);

        fixture.bridge.refresh (1, new DesiredBridgeSubscriptions (domains, de.mossgrabers.pull.core.api.DesiredClipScan.inactive (), new de.mossgrabers.pull.core.api.DesiredPadsTarget (9, "track-a", "child-a")), DesiredParameterBanks.empty ());
        fixture.bridge.refresh (2, new DesiredBridgeSubscriptions (domains, de.mossgrabers.pull.core.api.DesiredClipScan.inactive (), new de.mossgrabers.pull.core.api.DesiredPadsTarget (1, "other-group", "child-a")), DesiredParameterBanks.empty ());
        fixture.bridge.refresh (3, new DesiredBridgeSubscriptions (domains), DesiredParameterBanks.empty ());

        assertEquals (List.of ("/"), fixture.selected.padsRequests, "each refresh asked for the selected track itself");
    }


    @Test
    void rechecksDrumDeviceBankAndPadIdentityAtApplyTime ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.DRUM_PADS), DesiredParameterBanks.empty ());
        final DrumContextSnapshot drum = fixture.bridge.snapshot ().drum ();
        final ControllerBridge.PreparedAction prepared = fixture.bridge.prepare (
            new SelectDrumPadEffect (drum.generation (), drum.targetChannelId (), 0));

        fixture.drum.deviceID = "device-b";
        fixture.bridge.apply (prepared);
        fixture.drum.deviceID = "device-a";
        fixture.drum.baseMidiNote = 48;
        fixture.bridge.apply (prepared);
        fixture.drum.baseMidiNote = 36;
        fixture.drum.padChannelID = "pad-b";
        fixture.bridge.apply (prepared);
        assertEquals (0, fixture.drum.selectionCount);

        fixture.drum.padChannelID = "pad-a";
        fixture.bridge.apply (prepared);
        assertEquals (1, fixture.drum.selectionCount);
    }


    @Test
    void drumWindowMovementRechecksLiveIdentityAndDoesNotInventBankReadBack ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredBridgeSubscriptions requested = subscriptions (BridgeSubscription.DRUM_PADS, BridgeSubscription.CONTROLLER_LAYOUT);
        fixture.bridge.refresh (1, requested, DesiredParameterBanks.empty ());
        final DrumContextSnapshot initial = fixture.bridge.snapshot ().drum ();
        final ControllerBridge.PreparedAction action = fixture.bridge.prepare (new SetDrumBankPositionEffect (initial.generation (), initial.targetChannelId (), 52, false));

        fixture.drum.deviceID = "replacement";
        fixture.bridge.apply (action);
        fixture.drum.deviceID = "device-a";
        fixture.drum.baseMidiNote = 48;
        fixture.bridge.apply (action);
        assertTrue (fixture.drum.scrollRequests.isEmpty ());

        fixture.drum.baseMidiNote = 36;
        fixture.bridge.apply (action);
        assertEquals (List.of (Integer.valueOf (52)), fixture.drum.scrollRequests);
        fixture.bridge.refresh (100_000_000, requested, DesiredParameterBanks.empty ());
        assertEquals (52, fixture.bridge.snapshot ().layout ().drumBaseMidiNote ());
        assertEquals (36, fixture.bridge.snapshot ().drum ().baseMidiNote ());
        assertFalse (fixture.bridge.snapshot ().layout ().appliedNoteTranslation ().owned ());

        fixture.drum.baseMidiNote = 52;
        fixture.bridge.refresh (200_000_000, requested, DesiredParameterBanks.empty ());
        assertEquals (52, fixture.bridge.snapshot ().drum ().baseMidiNote ());
        assertThrows (IllegalArgumentException.class, () -> fixture.bridge.prepare (new SetDrumBankPositionEffect (initial.generation (), initial.targetChannelId (), 68, false)));
    }


    @Test
    void hostNotificationTransmitsCoreTextWithoutAddingControllerPolicy ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.apply (fixture.bridge.prepare (new ShowHostNotificationEffect ("C2 - D#3")));
        assertEquals (List.of ("C2 - D#3"), fixture.notifications);
    }


    @Test
    void compositeSnapshotAndWindowMovesKeepExactDeviceTargetsAcrossLaterReadback ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final MutableDrum second = new MutableDrum (fixture.selected);
        second.deviceID = "device-b";
        second.padChannelID = "pad-b";
        second.baseMidiNote = 52;
        fixture.additionalDrums.add (second.device ());
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.DRUM_PADS), DesiredParameterBanks.empty ());
        final DrumContextSnapshot drum = fixture.bridge.snapshot ().drum ();
        assertEquals (List.of ("device-a", "device-b"), drum.machines ().stream ().map (de.mossgrabers.pull.core.api.DrumMachineSnapshot::deviceId).toList ());
        final var effect = new de.mossgrabers.pull.core.api.effect.SetDrumWindowPositionEffect (drum.generation (), drum.targetChannelId (), "device-b", 36);
        final var prepared = fixture.bridge.prepare (effect);
        second.deviceID = "replacement";
        fixture.bridge.apply (prepared);
        assertTrue (second.scrollRequests.isEmpty ());
        second.deviceID = "device-b";
        fixture.bridge.apply (prepared);
        assertEquals (List.of (36), second.scrollRequests);
        assertTrue (fixture.drum.scrollRequests.isEmpty ());
        fixture.bridge.refresh (100_000_000, subscriptions (BridgeSubscription.DRUM_PADS), DesiredParameterBanks.empty ());
        assertEquals (52, fixture.bridge.snapshot ().drum ().machines ().get (1).baseMidiNote ());
        second.baseMidiNote = 36;
        fixture.bridge.refresh (200_000_000, subscriptions (BridgeSubscription.DRUM_PADS), DesiredParameterBanks.empty ());
        assertEquals (36, fixture.bridge.snapshot ().drum ().machines ().get (1).baseMidiNote ());
        fixture.additionalDrums.clear ();
        fixture.bridge.apply (prepared);
        assertEquals (1, second.scrollRequests.size ());
    }

    @Test
    void publishesThePlayableMainDrumWindowInsteadOfTheLegacy64PadWindow ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.legacyDrum.deviceID = "legacy-device";
        fixture.legacyDrum.baseMidiNote = 0;

        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.DRUM_PADS), DesiredParameterBanks.empty ());

        final DrumContextSnapshot drum = fixture.bridge.snapshot ().drum ();
        assertTrue (drum.available ());
        assertEquals ("device-a", drum.deviceId ());
        assertEquals (36, drum.baseMidiNote ());
        assertEquals (1, drum.pads ().size ());
        assertEquals (0, fixture.legacyDrum.selectionCount);
    }

    @Test
    void reportsDiscoveryExhaustionEvenWhenNoDrumMachineIsAvailable ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.drum.exists = false;
        fixture.drumSearchLimited = true;
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.DRUM_PADS, BridgeSubscription.NOTE_VIEW), DesiredParameterBanks.empty ());
        assertFalse (fixture.bridge.snapshot ().drum ().available ());
        assertTrue (fixture.bridge.snapshot ().drum ().searchLimited ());
        assertTrue (fixture.bridge.snapshot ().noteView ().drumSearchLimited ());
    }


    @Test
    void neutralizesEveryStatefulMidiFamilyOnCoreHandoff ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());
        fixture.bridge.activateCoreGeneration (1);

        applyMidi (fixture, 0xB3, 74, 99);
        applyMidi (fixture, 0xA3, 60, 75);
        applyMidi (fixture, 0xD4, 80, 17);
        applyMidi (fixture, 0xE2, 5, 100);
        fixture.bridge.activateCoreGeneration (2);

        assertEquals (8, fixture.noteInputMidiMessages.size ());
        assertEquals (Set.of (
            new MidiMessage (0xB3, 74, 0),
            new MidiMessage (0xA3, 60, 0),
            new MidiMessage (0xD4, 0, 0),
            new MidiMessage (0xE2, 0, 64)),
            new HashSet<> (fixture.noteInputMidiMessages.subList (4, 8)));
    }


    @Test
    void abandoningAFaultedCoreRestoresRetainedParametersAndNeutralizesMidi ()
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final DesiredParameterBanks parameterBanks = new DesiredParameterBanks (Set.of (ParameterBankId.GLOBAL));
        fixture.bridge.refresh (1, subscriptions (BridgeSubscription.PARAMETERS), parameterBanks);
        final ParameterTargetRef tempo = fixture.bridge.snapshot ().parameters ().slots ().get (ParameterSlot.TEMPO).target ();
        final DesiredParameterInteraction interaction = new DesiredParameterInteraction (1, false, Map.of (tempo, 120.0), Set.of (), Set.of (), 0);
        final Map<ParameterTargetRef, ControllerBridge.ParameterLease> leases = fixture.bridge.prepareParameterLeases (interaction, parameterBanks);
        fixture.bridge.applyParameterLeases (leases, parameterBanks);
        fixture.bridge.apply (fixture.bridge.prepare (new SetParameterValueEffect (tempo, 98), leases));
        applyMidi (fixture, 0xB1, 74, 99);

        fixture.bridge.abandonActiveCore ();

        assertEquals (120, fixture.transport.tempo);
        assertEquals (List.of (
            new MidiMessage (0xB1, 74, 99),
            new MidiMessage (0xB1, 74, 0)), fixture.noteInputMidiMessages);
    }


    @Test
    void selectedTargetLossNeutralizesMidiWhileOnlyTerminalBoundariesCancelDebugEdges ()
    {
        for (final String terminal: List.of ("invalidate", "abandon", "generation"))
        {
            final BridgeFixture fixture = new BridgeFixture ();
            fixture.surface.getViewManager ().register (Views.SESSION, relaxedProxy (IView.class));
            final List<String> debugLifecycle = new ArrayList<> ();
            fixture.bridge.setInputLifecycleCleanup (() -> debugLifecycle.add ("edges:end"), () -> debugLifecycle.add ("midi:neutral"));
            fixture.bridge.refresh (1, subscriptions (BridgeSubscription.SELECTED_TRACK), DesiredParameterBanks.empty ());
            fixture.bridge.activateCoreGeneration (1);
            applyMidi (fixture, 0xB1, 1, 127);

            fixture.selected.switchTo (2, "track-b");
            fixture.bridge.refresh (2, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());

            assertEquals (List.of ("midi:neutral"), debugLifecycle, "selected-target loss cannot synthesize a physical END");
            assertEquals (List.of (new MidiMessage (0xB1, 1, 127), new MidiMessage (0xB1, 1, 0)), fixture.noteInputMidiMessages);
            debugLifecycle.clear ();
            switch (terminal)
            {
                case "invalidate" -> fixture.bridge.invalidate ();
                case "abandon" -> fixture.bridge.abandonActiveCore ();
                default -> fixture.bridge.activateCoreGeneration (2);
            }
            assertEquals (List.of ("edges:end", "midi:neutral"), debugLifecycle, terminal);
        }
    }


    private static void applyMidi (final BridgeFixture fixture, final int status, final int data1, final int data2)
    {
        fixture.bridge.apply (fixture.bridge.prepare (
            new SendNoteInputMidiEffect (status, data1, data2)));
    }


    private static DesiredBridgeSubscriptions subscriptions (final BridgeSubscription... subscriptions)
    {
        return new DesiredBridgeSubscriptions (Set.of (subscriptions));
    }


    @Test
    void applicationUiIsRequestedReadbackAndSurvivesParameterOnlyPublication ()
    {
        final MutableMixWindow window = new MutableMixWindow ();
        final BridgeFixture fixture = new BridgeFixture (true, window);
        fixture.bridge.refresh (1, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertEquals (de.mossgrabers.pull.core.api.ApplicationUiSnapshot.empty (), fixture.bridge.snapshot ().applicationUi ());
        final var requested = new DesiredBridgeSubscriptions (Set.of (BridgeSubscription.APPLICATION_UI, BridgeSubscription.PARAMETERS));
        fixture.bridge.refresh (2, requested, DesiredParameterBanks.empty ());
        final var first = fixture.bridge.snapshot ().applicationUi ();
        assertTrue (first.available ());
        assertEquals ("ARRANGE", first.panelLayout ());
        final var layout = fixture.bridge.prepare (new de.mossgrabers.pull.core.api.effect.SetApplicationLayoutEffect (first.context (), de.mossgrabers.pull.core.api.effect.SetApplicationLayoutEffect.Layout.MIX));
        fixture.bridge.apply (layout);
        assertEquals (List.of ("MIX"), fixture.application.panelRequests);
        fixture.bridge.refresh (3, requested, DesiredParameterBanks.empty ());
        assertEquals (first, fixture.bridge.snapshot ().applicationUi ());
        fixture.application.panelLayout = "MIX";
        fixture.bridge.refresh (4, requested, DesiredParameterBanks.empty ());
        final var observed = fixture.bridge.snapshot ().applicationUi ();
        assertEquals ("MIX", observed.panelLayout ());
        final var banks = new DesiredParameterBanks (Set.of (ParameterBankId.TRACK_VOLUME));
        fixture.bridge.refresh (5, requested, banks);
        window.advanceAssignments ();
        assertTrue (fixture.bridge.applyParameterLeases (Map.of (), banks));
        assertEquals (observed, fixture.bridge.snapshot ().applicationUi ());
        fixture.bridge.refresh (6, DesiredBridgeSubscriptions.empty (), DesiredParameterBanks.empty ());
        assertEquals (de.mossgrabers.pull.core.api.ApplicationUiSnapshot.empty (), fixture.bridge.snapshot ().applicationUi ());
        assertThrows (IllegalArgumentException.class, () -> fixture.bridge.prepare (new de.mossgrabers.pull.core.api.effect.ToggleApplicationPanelEffect (observed.context (), de.mossgrabers.pull.core.api.effect.ToggleApplicationPanelEffect.Panel.MIXER)));
    }


    @Test
    void realCoreConsumesReplayedLegacyRequestsAndKeepsPageProjectionOutOfHostEffects () throws Exception
    {
        final BridgeFixture fixture = new BridgeFixture ();
        fixture.surface.getModeManager ().register (Modes.DEVICE_PARAMS, relaxedProxy (IMode.class));
        fixture.surface.getViewManager ().register (Views.PLAY, relaxedProxy (IView.class));
        fixture.surface.getViewManager ().setActive (Views.PLAY);
        final java.nio.file.Path classes = java.nio.file.Path.of ("../pull-core/target/classes").toAbsolutePath ().normalize ();
        assertTrue (java.nio.file.Files.isDirectory (classes), "the reactor must compile the real core before this boundary test");
        try (final java.net.URLClassLoader loader = new java.net.URLClassLoader (new java.net.URL[] {classes.toUri ().toURL ()}, getClass ().getClassLoader ()))
        {
            final var provider = (de.mossgrabers.pull.core.api.CoreProvider) loader.loadClass ("de.mossgrabers.pull.core.runtime.PullCoreProvider").getConstructor ().newInstance ();
            final ModeBoundaryEnvironment environment = new ModeBoundaryEnvironment (fixture, provider.descriptor ().requiredCapabilities ());
            final List<String> warnings = new ArrayList<> ();
            final RuntimeManager manager = new RuntimeManager (environment, new RuntimeLog () {
                @Override public void info (final String message) { }
                @Override public void warn (final String message) { warnings.add (message); }
            });
            final CoreProviderSource source = new CoreProviderSource () {
                @Override public de.mossgrabers.pull.core.api.CoreProvider instantiateProvider () { return provider; }
                @Override public <T> T invokeWithContext (final java.util.function.Supplier<T> operation) { return operation.get (); }
                @Override public void close () { }
            };
            manager.start ();
            final var activation = manager.activate (provider.descriptor ().buildId (), source, () -> true);
            assertEquals (ActivationResult.State.ACTIVE, activation.state (), activation.message ());
            final var original = fixture.surface.getModeManager ().pageState ().effectivePage ();
            assertEquals (de.mossgrabers.pull.core.api.ControllerPageRef.Kind.CORE, original.kind ());
            fixture.surface.getModeManager ().setActive (Modes.DEVICE_PARAMS);
            assertEquals (original, fixture.surface.getModeManager ().pageState ().effectivePage (), "legacy calls only submit requests");
            environment.tick (manager);
            assertEquals (de.mossgrabers.pull.core.api.ControllerPageRef.legacy ("DEVICE_PARAMS"), fixture.surface.getModeManager ().pageState ().effectivePage ());
            assertTrue (fixture.surface.getModeManager ().requests (true).requests ().isEmpty ());
            fixture.surface.getModeManager ().requestCapturedPage (original);
            environment.tick (manager);
            assertEquals (original, fixture.surface.getModeManager ().pageState ().effectivePage ());
            final long returnedRevision = fixture.surface.getModeManager ().pageState ().revision ();
            environment.tick (manager);
            assertEquals (returnedRevision, fixture.surface.getModeManager ().pageState ().revision (), "acknowledged requests cannot replay twice");
            assertFalse (environment.quarantined, warnings.toString ());
            assertEquals (1, manager.activeGeneration ());
            manager.close ();
        }
    }


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void runtimeRecoveryAcceptsIncompatibleOrDiscardedCheckpointsAndQuarantineWithoutStrandingThePageInbox (final boolean discarded) throws Exception
    {
        final BridgeFixture fixture = new BridgeFixture ();
        final var pages = fixture.surface.getModeManager ();
        for (final Modes mode: List.of (Modes.DEVICE_PARAMS, Modes.CLIP)) pages.register (mode, relaxedProxy (IMode.class));
        final var classes = java.nio.file.Path.of ("../pull-core/target/classes").toAbsolutePath ().normalize ();
        try (final var loader = new java.net.URLClassLoader (new java.net.URL[] {classes.toUri ().toURL ()}, getClass ().getClassLoader ()))
        {
            final var provider = (de.mossgrabers.pull.core.api.CoreProvider) loader.loadClass ("de.mossgrabers.pull.core.runtime.PullCoreProvider").getConstructor ().newInstance ();
            final var environment = new ModeBoundaryEnvironment (fixture, provider.descriptor ().requiredCapabilities ());
            final var manager = new RuntimeManager (environment, new RuntimeLog () {
                @Override public void info (final String message) { }
                @Override public void warn (final String message) { }
            });
            final var initialProvider = !discarded ? provider : new de.mossgrabers.pull.core.api.CoreProvider () {
                @Override public de.mossgrabers.pull.core.api.CoreDescriptor descriptor () { return provider.descriptor (); }
                @Override public de.mossgrabers.pull.core.api.ControllerCore create () {
                    final var delegate = provider.create ();
                    return new de.mossgrabers.pull.core.api.ControllerCore () {
                        @Override public de.mossgrabers.pull.core.api.CoreResult start (final de.mossgrabers.pull.core.api.ControllerSnapshot snapshot, final java.util.Optional<de.mossgrabers.pull.core.api.StateEnvelope> state) { return delegate.start (snapshot, state); }
                        @Override public de.mossgrabers.pull.core.api.CoreResult handle (final de.mossgrabers.pull.core.api.event.CoreEvent event, final de.mossgrabers.pull.core.api.ControllerSnapshot snapshot) { return delegate.handle (event, snapshot); }
                        @Override public de.mossgrabers.pull.core.api.StateEnvelope checkpoint () { throw new IllegalStateException ("injected checkpoint failure"); }
                    };
                }
            };
            manager.start ();
            assertEquals (ActivationResult.State.ACTIVE, manager.activate (provider.descriptor ().buildId (), pageCoreSource (initialProvider), () -> true).state ());
            pages.setActive (Modes.DEVICE_PARAMS);
            environment.tick (manager);
            assertEquals (1, pages.requests (true).retiredSequence ());
            final Runnable preReplacement = pages.freezeRequestOrigin (() -> pages.setActive (Modes.CLIP));
            final var incompatible = new de.mossgrabers.pull.core.api.CoreProvider () {
                @Override public de.mossgrabers.pull.core.api.CoreDescriptor descriptor () {
                    final var original = provider.descriptor ();
                    return new de.mossgrabers.pull.core.api.CoreDescriptor (original.apiVersion (), original.buildId (), original.stateSchema () + ".different", original.stateSchemaVersion (), original.requiredCapabilities ());
                }
                @Override public de.mossgrabers.pull.core.api.ControllerCore create () { return provider.create (); }
            };
            environment.includePageRequests = false; // Lifecycle prefix remains available without the domain subscription.
            assertFalse (manager.canReplaceActiveCore (), "input acknowledgement happened after this tick's sample");
            environment.refresh ();
            assertTrue (manager.canReplaceActiveCore ());
            final var replaced = manager.activate (provider.descriptor ().buildId (), pageCoreSource (discarded ? provider : incompatible), () -> true);
            assertEquals (ActivationResult.State.ACTIVE, replaced.state (), replaced.message ());
            assertEquals (1, environment.latest.desiredControllerState ().page ().acknowledgedRequestSequence ());
            preReplacement.run ();
            assertTrue (pages.requests (true).requests ().isEmpty ());
            environment.includePageRequests = true;
            pages.setActive (Modes.CLIP);
            environment.tick (manager);
            assertEquals (Modes.CLIP, pages.getActiveID ());
            assertEquals (2, pages.requests (true).retiredSequence ());

            final Runnable preFault = pages.freezeRequestOrigin (() -> pages.setActive (Modes.CLIP));
            pages.setActive (Modes.DEVICE_PARAMS);
            assertFalse (manager.canReplaceActiveCore ());
            environment.failNextPrepare = true;
            environment.refresh ();
            assertFalse (manager.handle (manager.activeGeneration (), new de.mossgrabers.pull.core.api.event.ControllerTickEvent (++environment.sequence, environment.sequence)));
            assertTrue (environment.quarantined);
            assertEquals (3, pages.requests (true).retiredSequence ());
            for (int count = 0; count < 100; count++) pages.setActive (Modes.CLIP);
            preFault.run ();
            final Runnable duringFault = pages.freezeRequestOrigin (() -> pages.setActive (Modes.CLIP));
            assertTrue (pages.requests (true).requests ().isEmpty ());
            assertFalse (manager.canReplaceActiveCore (), "quarantine retirement must be sampled before replacement");
            environment.includePageRequests = false;
            environment.refresh ();
            assertTrue (manager.canReplaceActiveCore ());
            final var recovered = manager.activate (provider.descriptor ().buildId (), pageCoreSource (provider), () -> true);
            assertEquals (ActivationResult.State.ACTIVE, recovered.state (), recovered.message ());
            assertEquals (3, environment.latest.desiredControllerState ().page ().acknowledgedRequestSequence ());
            preFault.run ();
            duringFault.run ();
            assertTrue (pages.requests (true).requests ().isEmpty ());
            environment.includePageRequests = true;
            pages.setActive (Modes.DEVICE_PARAMS);
            environment.tick (manager);
            assertEquals (Modes.DEVICE_PARAMS, pages.getActiveID ());
            assertEquals (4, pages.requests (true).retiredSequence ());
            assertFalse (manager.canReplaceActiveCore ());
            environment.refresh ();
            assertTrue (manager.canReplaceActiveCore ());
            manager.close ();
        }
    }

    private static CoreProviderSource pageCoreSource (final de.mossgrabers.pull.core.api.CoreProvider provider)
    {
        return new CoreProviderSource () {
            @Override public de.mossgrabers.pull.core.api.CoreProvider instantiateProvider () { return provider; }
            @Override public <T> T invokeWithContext (final java.util.function.Supplier<T> operation) { return operation.get (); }
            @Override public void close () { }
        };
    }


    /** Host snapshots are fake; core navigation, shell projection and runtime quarantine are production code. */
    private static final class ModeBoundaryEnvironment implements CoreRuntimeEnvironment
    {
        private final BridgeFixture fixture;
        private final de.mossgrabers.pull.core.api.ShellCapabilities capabilities;
        private final Set<de.mossgrabers.pull.core.api.ControlId> pressed = new HashSet<> ();
        private final List<de.mossgrabers.pull.core.api.effect.CoreEffect> requests = new ArrayList<> ();
        private final ParameterTargetRef target = new ParameterTargetRef (de.mossgrabers.pull.core.api.ParameterTargetKind.LIVE, "tempo-test", 1);
        private long sequence;
        private long revision;
        private double tempo = 120;
        private boolean quarantined;
        private boolean failNextPrepare;
        private boolean includePageRequests = true;
        private de.mossgrabers.pull.core.api.CoreResult latest = de.mossgrabers.pull.core.api.CoreResult.empty ();
        private ModeBoundaryPrepared prepared;
        private ModeBoundaryEnvironment (final BridgeFixture fixture, final de.mossgrabers.pull.core.api.ShellCapabilities capabilities) { this.fixture = fixture; this.capabilities = capabilities; this.refresh (); }
        private void refresh ()
        {
            this.fixture.bridge.refresh (++this.revision, subscriptions (this.includePageRequests ? new BridgeSubscription[] {BridgeSubscription.CONTROLLER_LAYOUT, BridgeSubscription.CONTROLLER_PAGES} : new BridgeSubscription[] {BridgeSubscription.CONTROLLER_LAYOUT}), DesiredParameterBanks.empty ());
        }
        private de.mossgrabers.pull.core.api.ParameterTargetSnapshot parameter () { return new de.mossgrabers.pull.core.api.ParameterTargetSnapshot (this.target, "Tempo", this.tempo, this.tempo, "BPM", -1, 0); }
        @Override public de.mossgrabers.pull.core.api.ControllerSnapshot snapshot ()
        {
            final var base = this.fixture.bridge.snapshot ();
            final var bridge = new ControllerBridgeSnapshot (base.transport (), base.selectedTrack (), base.sessionBank (), base.layout (), base.noteView (), base.noteRepeat (), base.drum (),
                new de.mossgrabers.pull.core.api.ParameterBridgeSnapshot (Map.of (ParameterSlot.TEMPO, this.parameter ()), Map.of (), Set.of ()), base.controllerMappingFeedback (), base.master (), base.project (), base.automation (), base.encoderConfiguration (), base.currentTrackBank (), base.transportSettings (), base.controllerSettings (), base.applicationUi (), base.controllerPages (),
                BrowserSnapshot.empty (), ControllerHardwareSnapshot.empty ());
            return new de.mossgrabers.pull.core.api.ControllerSnapshot (this.revision, this.revision, this.capabilities, bridge, de.mossgrabers.pull.core.api.ClipCatalogSnapshot.empty (), Map.of (), Map.of (), java.util.Optional.empty (), this.pressed, Set.of ());
        }
        @Override public PreparedCoreResult prepare (final de.mossgrabers.pull.core.api.CoreResult result)
        {
            if (this.failNextPrepare) { this.failNextPrepare = false; throw new IllegalStateException ("injected prepare fault"); }
            this.fixture.surface.getModeManager ().prepare (result.desiredControllerState ().page ());
            return new ModeBoundaryPrepared (result, List.of ());
        }
        @Override public void commit (final long generation, final PreparedCoreResult result) { this.prepared = (ModeBoundaryPrepared) result; this.latest = this.prepared.result (); }
        @Override public void apply (final long generation) { this.fixture.bridge.activateCoreGeneration (generation); this.requests.addAll (this.prepared.result ().effects ()); this.fixture.surface.getModeManager ().apply (this.prepared.result ().desiredControllerState ().page ()); }
        @Override public void invalidate (final long generation) { this.fixture.bridge.invalidate (); }
        @Override public void quarantine (final long generation) { this.quarantined = true; this.fixture.bridge.abandonActiveCore (); }
        @Override public boolean canReplaceActiveCore () { return this.fixture.bridge.canReplaceActiveCore (); }
        private void edge (final RuntimeManager manager, final String button, final de.mossgrabers.pull.core.api.event.InputPhase phase)
        {
            this.refresh ();
            final var control = PushControlIds.button (button);
            if (phase == de.mossgrabers.pull.core.api.event.InputPhase.BEGIN) this.pressed.add (control);
            if (phase == de.mossgrabers.pull.core.api.event.InputPhase.END) this.pressed.remove (control);
            assertTrue (manager.handle (manager.activeGeneration (), new de.mossgrabers.pull.core.api.event.ControllerInputEvent (++this.sequence, this.sequence, control, de.mossgrabers.pull.core.api.event.InputKind.BUTTON, phase, phase == de.mossgrabers.pull.core.api.event.InputPhase.END ? 0 : 127)));
        }
        private void tick (final RuntimeManager manager) { this.refresh (); assertTrue (manager.handle (manager.activeGeneration (), new de.mossgrabers.pull.core.api.event.ControllerTickEvent (++this.sequence, this.sequence))); }
    }


    private record ModeBoundaryPrepared (de.mossgrabers.pull.core.api.CoreResult result, List<ControllerBridge.PreparedAction> actions) implements PreparedCoreResult { }


    private static final class BridgeFixture
    {
        private final HardwareInquiry hardwareInquiry = new HardwareInquiry ();
        private de.mossgrabers.framework.observer.IValueObserver<Boolean> browserObserver;
        private final MutableSelectedTarget selected = new MutableSelectedTarget ();
        private final MutableTransport transport = new MutableTransport ();
        private final MutableDrum drum = new MutableDrum (this.selected);
        private final MutableDrum legacyDrum = new MutableDrum (this.selected);
        private final List<IDrumDevice> additionalDrums = new ArrayList<> ();
        private boolean drumSearchLimited;
        private final MutableProject project = new MutableProject ();
        private final MutableApplication application = new MutableApplication ();
        private final MutableMappingStorage mappingStorage = new MutableMappingStorage ();
        private final List<MidiMessage> noteInputMidiMessages = new ArrayList<> ();
        private final List<String> notifications = new ArrayList<> ();
        private final List<String> warnings = new ArrayList<> ();
        private final IValueChanger valueChanger = new TwosComplementValueChanger (128, 1);
        private final MutableNoteRepeat noteRepeat;
        private final ManualRepeatConfiguration configuration;
        private final PushControlSurface surface;
        private final BoundedControllerBridge bridge;
        private final ControllerMappingStorageHost mappingStorageHost;
        private int newClipCount;
        private int masterVuReadCount;
        private boolean failNeutralMidi;


        private BridgeFixture ()
        {
            this (true);
        }


        private BridgeFixture (final boolean manualRepeatActive)
        {
            this (manualRepeatActive, null);
        }


        private BridgeFixture (final boolean manualRepeatActive, final MutableMixWindow mixWindow)
        {
            this (manualRepeatActive, mixWindow, false);
        }


        private BridgeFixture (final boolean manualRepeatActive, final MutableMixWindow mixWindow, final boolean browserInitiallyActive)
        {
            this.noteRepeat = new MutableNoteRepeat (manualRepeatActive);
            final ITransport transportProxy = this.transport.proxy ();
            final ICursorTrack cursorTrack = this.drum.cursorTrack ();
            final IDrumDevice drumDevice = this.drum.device ();
            final IDrumDevice legacyDrumDevice = this.legacyDrum.device ();
            final Scales scales = new Scales (this.valueChanger, 36, 100, 8, 8);
            final IHost host = proxy (IHost.class, (ignored, method, arguments) -> {
                if ("showNotification".equals (method.getName ()))
                    this.notifications.add ((String) arguments[0]);
                return relaxedValue (method.getReturnType ());
            });
            final IApplication applicationProxy = this.application.proxy ();
            final de.mossgrabers.framework.daw.IArranger arrangerProxy = relaxedProxy (de.mossgrabers.framework.daw.IArranger.class);
            final de.mossgrabers.framework.daw.IMixer mixerProxy = relaxedProxy (de.mossgrabers.framework.daw.IMixer.class);
            final ITrackBank fullBank = mixWindow == null ? relaxedProxy (ITrackBank.class) : mixWindow.bank;
            final ITrackBank upperBank = mixWindow == null ? relaxedProxy (ITrackBank.class) : new MutableMixWindow ().bank;
            final ITrackBank effectBank = relaxedProxy (ITrackBank.class);
            final var browser = proxy (de.mossgrabers.framework.daw.IBrowser.class, (ignored, method, arguments) -> {
                if (method.getName ().equals ("isActive")) return Boolean.valueOf (browserInitiallyActive);
                if (method.getName ().equals ("addActiveObserver"))
                {
                    @SuppressWarnings ("unchecked") final var observer = (de.mossgrabers.framework.observer.IValueObserver<Boolean>) arguments[0];
                    this.browserObserver = observer;
                }
                return relaxedValue (method.getReturnType ());
            });
            final IModel model = proxy (IModel.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "getBrowser" -> browser;
                case "getTrackBank" -> arguments != null && arguments.length == 2 && ((Integer) arguments[1]).intValue () == 4 ? upperBank : fullBank;
                case "getCurrentTrackBank" -> fullBank;
                case "getEffectTrackBank" -> effectBank;
                case "getHost" -> host;
                case "getTransport" -> transportProxy;
                case "getCursorTrack" -> cursorTrack;
                case "getDrumDevices" -> java.util.stream.Stream.concat (java.util.stream.Stream.of (drumDevice), this.additionalDrums.stream ()).toList ();
                case "isDrumDeviceSearchLimited" -> this.drumSearchLimited;
                case "getDrumDevice" -> arguments == null || arguments.length == 0 ? drumDevice : legacyDrumDevice;
                case "getScales" -> scales;
                case "getValueChanger" -> this.valueChanger;
                case "getProject" -> this.project.proxy ();
                case "getApplication" -> applicationProxy;
                case "getArranger" -> arrangerProxy;
                case "getMixer" -> mixerProxy;
                case "getMasterTrack" -> this.masterTrack ();
                case "createNoteClip" -> {
                    this.newClipCount++;
                    yield null;
                }
                default -> relaxedValue (method.getReturnType ());
            });
            this.surface = createSurface (this.selected, () -> drumDevice.doesExist () && drumDevice.hasDrumPads (), this.valueChanger, this.noteRepeat, manualRepeatActive, this.hardwareInquiry);
            final SessionBankShape fullSession = new SessionBankShape (8, 8);
            this.surface.setSessionBankRegistry (new SessionBankRegistry (model, Set.of (fullSession, new SessionBankShape (8, 4)), fullSession));
            this.configuration = (ManualRepeatConfiguration) this.surface.getConfiguration ();
            this.mappingStorageHost = new ControllerMappingStorageHost (this.mappingStorage.document (), () -> model.getMasterTrack ().getChannelID ());
            this.mappingStorage.deliver ();
            this.bridge = new BoundedControllerBridge (
                model,
                this.selected,
                this::sendNoteInputMidi,
                this.surface,
                this.valueChanger,
                new RuntimeLog ()
                {
                    @Override
                    public void info (final String message)
                    {
                        // No test diagnostics.
                    }


                    @Override
                    public void warn (final String message)
                    {
                        BridgeFixture.this.warnings.add (message);
                    }
                },
                new ControllerMappingHost (this.surface, this.mappingStorageHost), null, null,
                mixWindow == null ? RetainedTrackParameters.UNAVAILABLE : mixWindow);
        }


        private ControllerMappingContext mappingContext ()
        {
            final var storage = this.mappingStorageHost.snapshot ();
            return new ControllerMappingContext (this.selected.getGeneration (), this.selected.getChannelID (), storage.revision (), storage.documentId ());
        }


        private void refreshNoteRepeat (final long time)
        {
            this.bridge.refresh (time, subscriptions (BridgeSubscription.NOTE_REPEAT), DesiredParameterBanks.empty ());
            this.configuration.advanceHost ();
            this.noteRepeat.advanceHost ();
        }


        private void sendNoteInputMidi (final int status, final int data1, final int data2)
        {
            if (this.failNeutralMidi && data2 == 0)
                throw new IllegalStateException ("broken MIDI neutralization");
            this.noteInputMidiMessages.add (new MidiMessage (status, data1, data2));
        }


        private IMasterTrack masterTrack ()
        {
            return proxy (IMasterTrack.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "getName" -> "Master";
                case "getChannelID" -> this.mappingStorage.documentId;
                case "getColor" -> ColorEx.GRAY;
                case "isActivated" -> Boolean.TRUE;
                case "isSelected", "isRecArm" -> Boolean.FALSE;
                case "getVuLeft" -> {
                    this.masterVuReadCount++;
                    yield Integer.valueOf (64);
                }
                case "getVuRight" -> {
                    this.masterVuReadCount++;
                    yield Integer.valueOf (32);
                }
                default -> relaxedValue (method.getReturnType ());
            });
        }
    }


    private static final class MutableMixWindow implements RetainedTrackParameters
    {
        private String prefix = "a";
        private final ITrackBank bank;
        private final Map<String, TrackMix> acquired = new java.util.HashMap<> ();
        private Set<String> requested = Set.of ();
        private long generation;

        private MutableMixWindow ()
        {
            final List<ITrack> tracks = new ArrayList<> ();
            for (int index = 0; index < 8; index++)
            {
                final int slot = index;
                final de.mossgrabers.framework.parameter.IParameter volume = proxy (de.mossgrabers.framework.parameter.IParameter.class, (proxy, method, args) -> switch (method.getName ())
                {
                    case "doesExist" -> true;
                    case "getName" -> "Volume";
                    case "getValue", "getModulatedValue" -> 64;
                    case "getDisplayedValue" -> "-6.0 dB";
                    default -> relaxedValue (method.getReturnType ());
                });
                tracks.add (proxy (ITrack.class, (proxy, method, args) -> switch (method.getName ())
                {
                    case "doesExist", "isActivated" -> true;
                    case "getPosition" -> slot;
                    case "getChannelID" -> this.prefix + "-" + slot;
                    case "getName" -> "Track " + slot;
                    case "getVolumeParameter" -> volume;
                    case "getColor" -> ColorEx.GRAY;
                    default -> relaxedValue (method.getReturnType ());
                }));
            }
            this.bank = proxy (ITrackBank.class, (proxy, method, args) -> switch (method.getName ())
            {
                case "getPageSize" -> 8;
                case "getItem" -> tracks.get ((Integer) args[0]);
                default -> relaxedValue (method.getReturnType ());
            });
        }

        @Override
        public void requestTracks (final Set<String> trackIds)
        {
            this.requested = Set.copyOf (trackIds);
            this.acquired.keySet ().retainAll (trackIds);
        }

        @Override public TrackMix lookup (final String trackId) { return this.acquired.get (trackId); }

        private void advanceAssignments ()
        {
            for (int index = 0; index < 8; index++)
            {
                final ITrack track = this.bank.getItem (index);
                final String id = track.getChannelID ();
                if (!this.requested.contains (id) || this.acquired.containsKey (id)) continue;
                final long assigned = ++this.generation;
                this.acquired.put (id, new TrackMix (id, assigned, track.getVolumeParameter (), track.getVolumeParameter (), java.util.Collections.nCopies (8, de.mossgrabers.framework.daw.data.empty.EmptyParameter.INSTANCE), () -> 1,
                    () -> this.acquired.containsKey (id) && this.acquired.get (id).assignmentGeneration () == assigned));
            }
        }
    }


    private static final class MutableMappingStorage
    {
        private String documentId = "document-a";
        private String currentValue = "";
        private final List<String> submitted = new ArrayList<> ();
        private StringValueChangedCallback observer;


        private DocumentState document ()
        {
            final SettableStringValue setting = (SettableStringValue) Proxy.newProxyInstance (SettableStringValue.class.getClassLoader (),
                new Class<?> [] {SettableStringValue.class, Setting.class}, (proxy, method, arguments) -> {
                    switch (method.getName ())
                    {
                        case "get" -> { return this.currentValue; }
                        case "set" -> this.submitted.add ((String) arguments[0]);
                        case "addValueObserver" -> this.observer = (StringValueChangedCallback) arguments[0];
                        default -> { }
                    }
                    return relaxedValue (method.getReturnType ());
                });
            return proxy (DocumentState.class, (proxy, method, arguments) -> method.getName ().equals ("getStringSetting") ? setting : relaxedValue (method.getReturnType ()));
        }


        private void deliver ()
        {
            this.observer.valueChanged (this.currentValue);
        }
    }


    private static final class MutableProject
    {
        private String identity = "project-a";
        private int previousCount;
        private int nextCount;


        private IProject proxy ()
        {
            return TestProxies.proxy (IProject.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "getIdentity" -> this.identity;
                case "getName" -> "Show";
                case "isDirty" -> Boolean.FALSE;
                case "previous" -> {
                    this.previousCount++;
                    yield null;
                }
                case "next" -> {
                    this.nextCount++;
                    yield null;
                }
                default -> relaxedValue (method.getReturnType ());
            });
        }
    }


    private static final class MutableApplication
    {
        private String panelLayout = "ARRANGE";
        private final List<String> panelRequests = new ArrayList<> ();
        private boolean engineActive;
        private boolean canUndo;
        private boolean canRedo;
        private final List<String> historyRequests = new ArrayList<> ();
        private int engineWriteCount;
        private int deleteRequests;


        private IApplication proxy ()
        {
            return TestProxies.proxy (IApplication.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "getPanelLayout" -> this.panelLayout;
                case "setPanelLayout" -> { this.panelRequests.add ((String) arguments[0]); yield null; }
                case "isEngineActive" -> Boolean.valueOf (this.engineActive);
                case "canUndo" -> Boolean.valueOf (this.canUndo);
                case "canRedo" -> Boolean.valueOf (this.canRedo);
                case "deleteSelection" -> { this.deleteRequests++; yield null; }
                case "undo", "redo" -> {
                    this.historyRequests.add (method.getName ());
                    yield null;
                }
                case "setEngineActive" -> {
                    this.engineWriteCount++;
                    yield null;
                }
                default -> relaxedValue (method.getReturnType ());
            });
        }
    }


    private static final class MutableTransport
    {
        private final List<String> writes = new ArrayList<> ();
        private boolean recording;
        private boolean arrangerOverdub;
        private boolean playing;
        private double tempo = 120;
        private int tapCount;
        private int snapshotReadCount;
        private int playCount;
        private int stopCount;


        private ITransport proxy ()
        {
            return TestProxies.proxy (ITransport.class, (proxy, method, arguments) -> {
                switch (method.getName ())
                {
                    case "isPlaying":
                        this.snapshotReadCount++;
                        return Boolean.valueOf (this.playing);
                    case "isLauncherOverdub":
                    case "isLoop":
                    case "isMetronomeOn":
                    case "isFillModeActive":
                        this.snapshotReadCount++;
                        return Boolean.FALSE;
                    case "isRecording":
                        this.snapshotReadCount++;
                        return Boolean.valueOf (this.recording);
                    case "isArrangerOverdub":
                        this.snapshotReadCount++;
                        return Boolean.valueOf (this.arrangerOverdub);
                    case "getTempo":
                        this.snapshotReadCount++;
                        return Double.valueOf (this.tempo);
                    case "getPosition":
                        this.snapshotReadCount++;
                        return Double.valueOf (16.0);
                    case "getNumerator":
                        this.snapshotReadCount++;
                        return Integer.valueOf (4);
                    case "getDenominator":
                        this.snapshotReadCount++;
                        return Integer.valueOf (4);
                    case "getMinimumTempo":
                        return Double.valueOf (20.0);
                    case "getMaximumTempo":
                        return Double.valueOf (666.0);
                    case "setRecording":
                        this.recording = ((Boolean) arguments[0]).booleanValue ();
                        this.writes.add ("setRecording:" + this.recording);
                        return null;
                    case "setArrangerOverdub":
                        this.arrangerOverdub = ((Boolean) arguments[0]).booleanValue ();
                        this.writes.add ("setArrangerOverdub:" + this.arrangerOverdub);
                        return null;
                    case "setTempo":
                        this.tempo = ((Number) arguments[0]).doubleValue ();
                        return null;
                    case "play":
                        this.playCount++;
                        return null;
                    case "stop":
                        this.stopCount++;
                        return null;
                    case "toggleRecording":
                    case "toggleOverdub":
                        this.writes.add (method.getName ());
                        return null;
                    case "tapTempo":
                        this.tapCount++;
                        return null;
                    default:
                        return relaxedValue (method.getReturnType ());
                }
            });
        }
    }


    private static final class MutableSelectedTarget extends SelectedTrackNoteTargetAdapter
    {
        private final List<String> colorWrites = new ArrayList<> ();
        private RgbColor observedColor = new RgbColor (204, 51, 26);

        @Override
        public void setColor (final float red, final float green, final float blue)
        {
            this.colorWrites.add (this.channelID + ":" + new RgbColor (Math.round (red * 255), Math.round (green * 255), Math.round (blue * 255)));
        }

        private boolean armed;
        private boolean noteInputRouteActive;
        private int snapshotCount;
        private boolean group;
        private List<de.mossgrabers.framework.daw.midi.GroupChild> children = List.of ();
        /** Distinct consecutive pads requests, as "group/child". */
        private final List<String> padsRequests = new ArrayList<> ();
        private final Pads pads = new Pads ();


        @Override
        public ISelectedTrackNoteTarget padsTarget ()
        {
            return this.pads;
        }


        @Override
        public List<de.mossgrabers.framework.daw.midi.GroupChild> groupChildren ()
        {
            return this.children;
        }


        @Override
        public void aimPadsAtGroupChild (final String groupChannelId, final String childChannelId)
        {
            final String request = groupChannelId + "/" + childChannelId;
            if (this.padsRequests.isEmpty () || !this.padsRequests.get (this.padsRequests.size () - 1).equals (request))
                this.padsRequests.add (request);
        }


        /** The pads target: this selected target until a test engages a child, as the host would. */
        private final class Pads extends SelectedTrackNoteTargetAdapter
        {
            private String childId;


            private void engage (final String id, final long childGeneration)
            {
                this.childId = id;
                this.switchTo (childGeneration, id);
            }


            private void disengage ()
            {
                this.childId = null;
            }


            @Override
            public long getGeneration ()
            {
                return this.childId == null ? MutableSelectedTarget.this.getGeneration () : super.getGeneration ();
            }


            @Override
            public String getChannelID ()
            {
                return this.childId == null ? MutableSelectedTarget.this.getChannelID () : super.getChannelID ();
            }


            @Override
            public void submitNoteInputRoute (final boolean active)
            {
                MutableSelectedTarget.this.submitNoteInputRoute (active);
            }


            @Override
            public SelectedTrackNoteTargetSnapshot snapshot ()
            {
                if (this.childId == null)
                    return MutableSelectedTarget.this.snapshot ();
                return new SelectedTrackNoteTargetSnapshot (this.generation, this.channelID, true, "Kit", 0.0, 0.0, 0.0, "Instrument", 3, true, false, false, false, true, false, SelectedTrackMonitorMode.AUTO, false, false, false, false, true, 0.75, 0.5);
            }
        }
        private int armedWriteCount;
        private int stopCount;
        private int immediateStopCount;


        @Override
        public void submitNoteInputRoute (final boolean active)
        {
            this.noteInputRouteActive = active;
        }


        @Override
        public SelectedTrackNoteTargetSnapshot snapshot ()
        {
            this.snapshotCount++;
            return new SelectedTrackNoteTargetSnapshot (
                this.generation,
                this.channelID,
                true,
                "Drums",
                this.observedColor.red () / 255.0,
                this.observedColor.green () / 255.0,
                this.observedColor.blue () / 255.0,
                "Instrument",
                2,
                !this.group,
                false,
                this.group,
                false,
                true,
                this.armed,
                SelectedTrackMonitorMode.AUTO,
                false,
                false,
                false,
                false,
                true,
                0.75,
                0.5);
        }


        @Override
        public void setArmed (final boolean newArmed)
        {
            this.armedWriteCount++;
            this.armed = newArmed;
        }


        @Override
        public void stop ()
        {
            this.stopCount++;
        }


        @Override
        public void stopImmediately ()
        {
            this.immediateStopCount++;
        }


    }


    private static final class MutableDrum
    {
        private final MutableSelectedTarget selected;
        private String deviceID = "device-a";
        private String padChannelID = "pad-a";
        private int baseMidiNote = 36;
        private boolean exists = true;
        private int selectionCount;
        private final List<Integer> scrollRequests = new ArrayList<> ();


        private MutableDrum (final MutableSelectedTarget selected)
        {
            this.selected = selected;
        }


        private ICursorTrack cursorTrack ()
        {
            final ISlot slot = relaxedProxy (ISlot.class);
            final ISlotBank slotBank = proxy (ISlotBank.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "getSelectedItem" -> java.util.Optional.empty ();
                case "getEmptySlot" -> java.util.Optional.of (slot);
                default -> relaxedValue (method.getReturnType ());
            });
            return proxy (ICursorTrack.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "doesExist" -> Boolean.TRUE;
                case "getChannelID" -> this.selected.channelID;
                case "getSlotBank" -> slotBank;
                default -> relaxedValue (method.getReturnType ());
            });
        }


        private IDrumDevice device ()
        {
            final IDrumPad pad = proxy (IDrumPad.class, (proxy, method, arguments) -> {
                switch (method.getName ())
                {
                    case "doesExist":
                    case "isActivated":
                    case "hasDevices":
                        return Boolean.TRUE;
                    case "isSelected":
                    case "isMute":
                    case "isSolo":
                        return Boolean.FALSE;
                    case "getChannelID":
                        return this.padChannelID;
                    case "getName":
                        return "Kick";
                    case "getColor":
                        return ColorEx.RED;
                    case "getVolume":
                    case "getPan":
                        return Integer.valueOf (64);
                    case "select":
                        this.selectionCount++;
                        return null;
                    default:
                        return relaxedValue (method.getReturnType ());
                }
            });
            final IDrumPadBank bank = proxy (IDrumPadBank.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "scrollTo" -> {
                    this.scrollRequests.add ((Integer) arguments[0]);
                    yield null;
                }
                case "getPageSize" -> Integer.valueOf (1);
                case "getScrollPosition" -> Integer.valueOf (this.baseMidiNote);
                case "getItem" -> pad;
                default -> relaxedValue (method.getReturnType ());
            });
            return proxy (IDrumDevice.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "doesExist", "hasDrumPads" -> this.exists;
                case "getID" -> this.deviceID;
                case "getDrumPadBank" -> bank;
                default -> relaxedValue (method.getReturnType ());
            });
        }
    }


    @SuppressWarnings("unchecked")
    private static PushControlSurface createSurface (final ISelectedTrackNoteTarget selectedTarget, final java.util.function.BooleanSupplier drumMachineReady, final IValueChanger valueChanger, final MutableNoteRepeat noteRepeat, final boolean manualRepeatActive, final HardwareInquiry hardwareInquiry)
    {
        final IHwButton button = relaxedProxy (IHwButton.class);
        final IHwLight light = relaxedProxy (IHwLight.class);
        final IHwSurfaceFactory surfaceFactory = proxy (IHwSurfaceFactory.class, (proxy, method, arguments) -> switch (method.getName ())
        {
            case "createButton" -> arguments[1] == ButtonID.DELETE ? new CommandButton () : button;
            case "createLight" -> light;
            case "installMappedAbsoluteFeedback" -> {
                ((BiConsumer<Boolean, Double>) arguments[1]).accept (Boolean.FALSE, Double.valueOf (0.8));
                yield null;
            }
            default -> relaxedValue (method.getReturnType ());
        });
        final IHost host = proxy (IHost.class, (proxy, method, arguments) -> "createSurfaceFactory".equals (method.getName ()) ? surfaceFactory : relaxedValue (method.getReturnType ()));
        final INoteInput noteInput = proxy (INoteInput.class, (proxy, method, arguments) -> "getNoteRepeat".equals (method.getName ()) ? noteRepeat.proxy () : relaxedValue (method.getReturnType ()));
        final IMidiInput input = proxy (IMidiInput.class, (proxy, method, arguments) -> {
            if ("setSysexCallback".equals (method.getName ()))
                hardwareInquiry.reply = (MidiSysExCallback) arguments[0];
            return "getDefaultNoteInput".equals (method.getName ()) ? noteInput : relaxedValue (method.getReturnType ());
        });
        final IMidiOutput output = relaxedProxy (IMidiOutput.class);
        final PushConfiguration configuration = new ManualRepeatConfiguration (host, valueChanger, manualRepeatActive, noteRepeat);
        final PushControlSurface surface = new PushControlSurface (host, new PushColorManager (), configuration, output, input, selectedTarget, drumMachineReady, null)
        {
            @Override public int getMajorVersion () { return hardwareInquiry.sample (super.getMajorVersion ()); }
            @Override public int getMinorVersion () { return hardwareInquiry.sample (super.getMinorVersion ()); }
            @Override public int getBuildNumber () { return hardwareInquiry.sample (super.getBuildNumber ()); }
            @Override public int getBoardRevision () { return hardwareInquiry.sample (super.getBoardRevision ()); }
            @Override public int getSerialNumber () { return hardwareInquiry.sample (super.getSerialNumber ()); }
        };
        surface.getModeManager ().installCoreAdapter (relaxedProxy (IMode.class));
        return surface;
    }


    /** Uses the production edge and consumption lifecycle; only the native MIDI binding is absent. */
    private static final class CommandButton extends AbstractHwButton
    {
        private CommandButton () { super (relaxedProxy (IHost.class), "Delete"); }
        @Override public void bind (final TriggerCommand command) { this.command = command; }
        @Override public void bind (final IMidiInput input, final BindType type, final int channel, final int control) { }
        @Override public void bind (final IMidiInput input, final BindType type, final int channel, final int control, final int value) { }
        @Override public void unbind () { }
        @Override public void unbindPress () { }
        @Override public void unbindRelease () { }
        @Override public void rebind () { }
        @Override public void setBounds (final double x, final double y, final double width, final double height) { }
    }


    private static final class HardwareInquiry
    {
        private MidiSysExCallback reply;
        private boolean allowSampling = true;

        private int sample (final int value)
        {
            assertTrue (this.allowSampling, "unrequested hardware identity must not be sampled");
            return value;
        }
    }


    private static final class ManualRepeatConfiguration extends PushConfiguration
    {
        private final MutableNoteRepeat noteRepeat;
        private boolean active;
        private Boolean pendingActive;
        private int activeWriteCount;


        private ManualRepeatConfiguration (final IHost host, final IValueChanger valueChanger, final boolean active, final MutableNoteRepeat noteRepeat)
        {
            super (host, valueChanger, List.of (ArpeggiatorMode.values ()));
            this.active = active;
            this.noteRepeat = noteRepeat;
        }


        @Override
        public boolean isNoteRepeatActive ()
        {
            return this.active;
        }


        @Override
        public void setNoteRepeatActive (final boolean active)
        {
            assertTrue (this.pendingActive == null, "Repeat Active write must wait for setting read-back");
            this.pendingActive = Boolean.valueOf (active);
            this.activeWriteCount++;
        }


        private void advanceHost ()
        {
            if (this.pendingActive == null)
                return;
            this.active = this.pendingActive.booleanValue ();
            this.noteRepeat.active = this.active;
            this.pendingActive = null;
        }


        @Override
        public ArpeggiatorMode getNoteRepeatMode ()
        {
            return ArpeggiatorMode.RANDOM;
        }


        @Override
        public int getNoteRepeatOctave ()
        {
            return 2;
        }


        @Override
        public Resolution getNoteRepeatPeriod ()
        {
            return Resolution.RES_1_8T;
        }


        @Override
        public Resolution getNoteRepeatLength ()
        {
            return Resolution.RES_1_16;
        }
    }


    private static final class MutableNoteRepeat
    {
        private boolean active;
        private ArpeggiatorMode mode = ArpeggiatorMode.RANDOM;
        private int octaves = 2;
        private double period = 1.0 / 3.0;
        private double noteLength = 0.25;
        private boolean latch = true;
        private boolean freeRunning = true;
        private boolean usePressure;
        private boolean shuffle;
        private boolean freeRunningTogglePending;
        private boolean usePressureTogglePending;
        private boolean shuffleTogglePending;


        private MutableNoteRepeat (final boolean active)
        {
            this.active = active;
        }


        private INoteRepeat proxy ()
        {
            return TestProxies.proxy (INoteRepeat.class, (proxy, method, arguments) -> switch (method.getName ())
            {
                case "isActive" -> Boolean.valueOf (this.active);
                case "setActive" -> {
                    this.active = ((Boolean) arguments[0]).booleanValue ();
                    yield null;
                }
                case "getMode" -> this.mode;
                case "setMode" -> {
                    this.mode = (ArpeggiatorMode) arguments[0];
                    yield null;
                }
                case "getOctaves" -> Integer.valueOf (this.octaves);
                case "setOctaves" -> {
                    this.octaves = ((Number) arguments[0]).intValue ();
                    yield null;
                }
                case "getPeriod" -> Double.valueOf (this.period);
                case "setPeriod" -> {
                    this.period = ((Number) arguments[0]).doubleValue ();
                    yield null;
                }
                case "getNoteLength" -> Double.valueOf (this.noteLength);
                case "setNoteLength" -> {
                    this.noteLength = ((Number) arguments[0]).doubleValue ();
                    yield null;
                }
                case "isLatchActive" -> Boolean.valueOf (this.latch);
                case "setLatchActive" -> {
                    this.latch = ((Boolean) arguments[0]).booleanValue ();
                    yield null;
                }
                case "isFreeRunning" -> Boolean.valueOf (this.freeRunning);
                case "toggleIsFreeRunning" -> {
                    assertFalse (this.freeRunningTogglePending, "Free-running toggle must wait for read-back");
                    this.freeRunningTogglePending = true;
                    yield null;
                }
                case "usePressure" -> Boolean.valueOf (this.usePressure);
                case "toggleUsePressure" -> {
                    assertFalse (this.usePressureTogglePending, "Pressure toggle must wait for read-back");
                    this.usePressureTogglePending = true;
                    yield null;
                }
                case "isShuffle" -> Boolean.valueOf (this.shuffle);
                case "toggleShuffle" -> {
                    assertFalse (this.shuffleTogglePending, "Shuffle toggle must wait for read-back");
                    this.shuffleTogglePending = true;
                    yield null;
                }
                default -> relaxedValue (method.getReturnType ());
            });
        }


        private void advanceHost ()
        {
            if (this.freeRunningTogglePending)
            {
                this.freeRunning = !this.freeRunning;
                this.freeRunningTogglePending = false;
            }
            if (this.usePressureTogglePending)
            {
                this.usePressure = !this.usePressure;
                this.usePressureTogglePending = false;
            }
            if (this.shuffleTogglePending)
            {
                this.shuffle = !this.shuffle;
                this.shuffleTogglePending = false;
            }
        }
    }


    private record MidiMessage (int status, int data1, int data2)
    {
    }
}
