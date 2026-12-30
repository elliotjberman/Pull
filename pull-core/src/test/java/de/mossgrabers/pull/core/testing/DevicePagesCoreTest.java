// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Action;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Change;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.EnterChain;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.EnterLayer;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Property;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.ScrollLayers;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectLayer;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.SelectPage;
import de.mossgrabers.pull.core.api.effect.DeviceEffect.Switch;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** The Device pages through the whole core: keys ask for changes, and only a later Bitwig snapshot shows them. */
class DevicePagesCoreTest
{
    private static final RgbColor SELECTED = new RgbColor (255, 255, 255);
    private static final RgbColor AVAILABLE = new RgbColor (30, 30, 30);
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor LAYER = new RgbColor (0, 90, 200);

    @Test
    void theListShowsTheEightDevicesAroundTheSelectedOneAndAKeySelectsItsDevice ()
    {
        final Fixture f = new Fixture ();
        f.chain = names (11);
        f.selected = 9;
        f.observe ();
        f.tap ("DEVICE");
        assertEquals (List.of ("Device 9", "Device 10", "Device 11"), f.texts ().stream ().filter (text -> text.startsWith ("Device ")).toList ());
        assertEquals (List.of (AVAILABLE, SELECTED, AVAILABLE, OFF), IntStream.rangeClosed (1, 4).mapToObj (key -> f.light ("ROW2_" + key)).toList ());

        assertEquals (List.of (f.effect (10, Action.SELECT)), f.tap ("ROW2_3"));
        assertEquals (AVAILABLE, f.light ("ROW2_3"), "the light waits for Bitwig");
        f.selected = 10;
        f.observe ();
        assertEquals (SELECTED, f.light ("ROW2_3"));
        assertEquals (List.of (), f.tap ("ROW2_4"), "there is no device under this key");
    }

    @Test
    void afterDeletingTheSelectedDeviceTheOthersCanStillBeReached ()
    {
        final Fixture f = new Fixture ();
        f.chain = names (11);
        f.selected = -1;
        f.observe ();
        f.tap ("DEVICE");
        assertEquals (List.of (AVAILABLE, AVAILABLE), List.of (f.light ("ROW2_1"), f.light ("ROW2_8")));
        assertEquals (List.of (f.effect (2, Action.SELECT)), f.tap ("ROW2_3"));
        assertEquals (List.of (f.effect (8, Action.SELECT)), f.tap ("ARROW_RIGHT"));
        assertEquals (OFF, f.light ("ARROW_LEFT"));
        f.press ("SHIFT");
        assertEquals (OFF, f.light ("ARROW_RIGHT"), "there is no device to move");
        assertEquals (List.of (), f.tap ("ARROW_RIGHT"));
    }

    @Test
    void duplicateAndDeleteActOnTheDeviceUnderTheKeyInsteadOfSelectingIt ()
    {
        final Fixture f = new Fixture ();
        f.tap ("DEVICE");
        f.press ("DUPLICATE");
        assertTrue (f.tap ("ROW2_2").contains (f.effect (1, Action.DUPLICATE)));
        f.release ("DUPLICATE");
        f.press ("DELETE");
        assertTrue (f.tap ("ROW2_3").contains (f.effect (2, Action.REMOVE)));
        f.release ("DELETE");
        assertTrue (f.host.effects ().executionOrder ().stream ().noneMatch (effect -> effect instanceof final DeviceEffect device && device.change () == Action.SELECT));
    }

    @Test
    void theSelectedDeviceOpensItsParameterPagesAndTheDeviceButtonComesBackToThem ()
    {
        final Fixture f = new Fixture ();
        f.tap ("DEVICE");
        assertEquals ("devices", f.page ());
        assertEquals (List.of (), f.tap ("ROW2_1"));
        assertEquals ("device-banks", f.page ());

        f.tap ("TRACK");
        assertEquals ("track", f.page ());
        f.tap ("DEVICE");
        assertEquals ("device-banks", f.page (), "the page that was open last");
        f.tap ("DEVICE");
        assertEquals ("devices", f.page (), "a second press goes to the list");
        f.tap ("TRACK");
        f.tap ("DEVICE");
        assertEquals ("devices", f.page ());
    }

    @Test
    void aSelectedDeviceWithLayersOpensTheLayerPageThatWasOpenLast ()
    {
        final Fixture f = new Fixture ();
        f.layers = true;
        f.observe ();
        f.tap ("DEVICE");
        assertEquals (List.of (f.effect (0, Action.SELECT_ANY_LAYER)), f.tap ("ROW2_1"));
        assertEquals ("device-selected-layer", f.page ());
        f.host.requestPage (LegacyControllerPageRequest.Operation.SELECT, "DEVICE_LAYER_PAN");
        f.tap ("DEVICE");
        assertEquals ("devices", f.page ());
        f.tap ("ROW2_1");
        assertEquals ("device-layer-pan", f.page ());
    }

    @Test
    void aLayerKeySelectsItsLayerThenOpensTheDevicesInIt ()
    {
        final Fixture f = new Fixture ();
        f.openLayers (3);
        assertEquals (List.of ("Layer 1", "Layer 2", "Layer 3"), f.texts ().stream ().filter (text -> text.startsWith ("Layer ")).toList ());
        assertEquals (List.of (LAYER, LAYER, LAYER, OFF), IntStream.rangeClosed (1, 4).mapToObj (key -> f.light ("ROW1_" + key)).toList ());

        final var before = f.host.effects ().desiredOutput ();
        assertEquals (List.of (f.effect (0, new SelectLayer ("layer-2"))), f.tap ("ROW1_2"));
        assertEquals (before, f.host.effects ().desiredOutput (), "the row waits for Bitwig");
        f.selectedLayer = 1;
        f.observe ();
        assertNotEquals (before.display (), f.host.effects ().desiredOutput ().display ());
        assertEquals (List.of (), f.tap ("ROW1_4"), "there is no layer under this key");

        assertEquals (List.of (f.effect (0, new EnterLayer ("layer-2"))), f.tap ("ROW1_2"));
        assertEquals ("devices", f.page ());
    }

    @Test
    void aLayerWithoutDevicesIsNotOpened ()
    {
        final Fixture f = new Fixture ();
        f.openLayers (3);
        f.emptyLayers = true;
        f.observe ();
        assertEquals (List.of (), f.tap ("ROW1_1"));
        assertEquals ("device-selected-layer", f.page ());
    }

    @Test
    void aHeldLayerKeyAndUpLeaveToTheDeviceAroundTheLayers ()
    {
        for (final boolean nested: List.of (true, false))
            for (final boolean held: List.of (true, false))
            {
                final Fixture f = new Fixture ();
                f.nested = nested;
                f.openLayers (3);
                assertEquals (List.of (f.effect (0, nested ? Action.SELECT_PARENT : Action.SELECT)), held ? f.effects (() -> {
                    f.press ("ROW1_2");
                    f.host.controllerButtonLong (button ("ROW1_2"));
                    f.release ("ROW1_2");
                }) : f.tap ("ROW2_8"));
                assertEquals (nested ? "device-banks" : "devices", f.page ());
            }
    }

    @Test
    void aLayerKeyDoesNothingWhenItsLayerChangesWhileItIsHeld ()
    {
        final Fixture f = new Fixture ();
        f.openLayers (3);
        f.press ("ROW1_2");
        f.layerIds = "other-";
        f.observe ();
        assertEquals (List.of (), f.effects (() -> f.release ("ROW1_2")));
    }

    @Test
    void upperKeysLeadToTheLayerPagesAndBack ()
    {
        final Fixture f = new Fixture ();
        f.sends = List.of ("Reverb", "Delay", "Chorus", "Echo", "Hall", "Slap");
        f.openLayers (3);
        final var pages = java.util.Map.of ("ROW2_1", "device-layer-volume", "ROW2_2", "device-layer-pan", "ROW2_5", "device-layer-send1", "ROW2_7", "device-layer-send3");
        for (final var page: pages.entrySet ())
        {
            assertEquals (AVAILABLE, f.light (page.getKey ()));
            f.tap (page.getKey ());
            assertEquals (page.getValue (), f.page ());
            assertEquals (SELECTED, f.light (page.getKey ()));
            f.tap (page.getKey ());
            assertEquals ("device-selected-layer", f.page ());
        }
        assertEquals (OFF, f.light ("ROW2_3"));

        assertTrue (f.texts ().containsAll (List.of ("Sends 1–4", "Reverb", "Delay", "Chorus", "Up")));
        f.press ("SHIFT");
        assertTrue (f.texts ().contains ("Echo"), "Shift shows the fourth send on the Up key");
        f.tap ("ROW2_8");
        assertEquals ("device-layer-send4", f.page ());
        f.release ("SHIFT");

        f.tap ("ROW2_4");
        assertTrue (f.texts ().containsAll (List.of ("Sends 5–6", "Hall", "Slap")));
        assertEquals (OFF, f.light ("ROW2_7"), "there is no seventh send");
        f.tap ("ROW2_7");
        assertEquals ("device-layer-send4", f.page ());
        f.tap ("ROW2_6");
        assertEquals ("device-layer-send6", f.page ());
        f.tap ("ROW2_4");
        assertTrue (f.texts ().contains ("Sends 1–4"));
    }

    @Test
    void theSendsKeyIsUnusedWhenAllSendsAreShown ()
    {
        final Fixture f = new Fixture ();
        f.sends = List.of ("Reverb", "Delay");
        f.openLayers (3);
        assertEquals (OFF, f.light ("ROW2_4"));
        f.tap ("ROW2_4");
        assertTrue (f.texts ().containsAll (List.of ("Reverb", "Delay")));
        f.tap ("ROW2_7");
        assertEquals ("device-selected-layer", f.page ());
    }

    @Test
    void arrowsShowTheNextLayersAndSelectTheFirstOnceBitwigShowsThem ()
    {
        final Fixture f = new Fixture ();
        f.openLayers (11);
        assertEquals (OFF, f.light ("ARROW_LEFT"));
        assertEquals (List.of (), f.tap ("ARROW_LEFT"));
        assertEquals (List.of (f.effect (0, new ScrollLayers (8))), f.tap ("ARROW_RIGHT"));
        assertEquals (List.of (), f.observe ());
        f.firstLayer = 8;
        f.selectedLayer = -1;
        assertEquals (List.of (f.effect (0, new SelectLayer ("layer-9"))), f.observe ());
        assertEquals (List.of (), f.observe ());
        assertEquals (OFF, f.light ("ARROW_RIGHT"));
        assertEquals (List.of (), f.tap ("ARROW_RIGHT"));
        assertEquals (List.of (f.effect (0, new ScrollLayers (0))), f.tap ("ARROW_LEFT"));

        f.selected = 1;
        f.firstLayer = 0;
        assertEquals (List.of (), f.observe (), "another device has been selected meanwhile");
    }

    @Test
    void theSecondHalfOfTheDrumPadsIsShownWhileAPadInItIsSelected ()
    {
        final Fixture f = new Fixture ();
        f.pads = true;
        f.openLayers (16);
        assertTrue (f.texts ().contains ("Layer 1"));
        f.selectedLayer = 9;
        f.observe ();
        assertEquals (IntStream.rangeClosed (9, 16).mapToObj (pad -> "Layer " + pad).toList (), f.texts ().stream ().filter (text -> text.startsWith ("Layer ")).toList ());
        assertEquals (List.of (f.effect (0, new SelectLayer ("layer-16"))), f.tap ("ROW1_8"));
    }

    @Test
    void aLayerPageSaysWhyItIsEmptyAndUpStillWorks ()
    {
        final Fixture f = new Fixture ();
        f.openLayers (0);
        assertTrue (f.texts ().containsAll (List.of ("Please create a Device Layer...", "Up")));
        assertEquals (OFF, f.light ("ROW2_1"));
        f.tap ("ROW2_1");
        assertEquals ("device-selected-layer", f.page ());
        f.press ("SHIFT");
        assertEquals (List.of (f.effect (0, Action.SELECT)), f.tap ("ROW2_8"), "there is no fourth send to open instead");
        f.release ("SHIFT");
        f.openLayers (0);
        f.pads = true;
        f.observe ();
        assertTrue (f.texts ().contains ("Please create a Drum Pad..."));
        f.layers = false;
        f.observe ();
        assertTrue (f.texts ().contains ("This device does not have layers."));
        f.chain = List.of ();
        f.selected = -1;
        f.observe ();
        assertTrue (f.texts ().contains ("Please select a device or press 'Add Device'..."));
        assertEquals (List.of (), f.tap ("ROW2_8"));
        assertEquals ("track", f.page ());
    }

    @Test
    void holdingTheDeviceButtonOnlyVisitsTheDevicePage ()
    {
        final Fixture f = new Fixture ();
        assertEquals (new RgbColor (60, 60, 60), f.light ("DEVICE"));
        f.press ("DEVICE");
        assertEquals ("devices", f.page ());
        assertEquals (SELECTED, f.light ("DEVICE"));
        f.host.controllerButtonLong (button ("DEVICE"));
        f.release ("DEVICE");
        assertEquals ("track", f.page ());

        f.tap ("DEVICE");
        f.press ("DEVICE");
        f.host.controllerButtonLong (button ("DEVICE"));
        f.release ("DEVICE");
        assertEquals ("devices", f.page (), "a hold that did not come from elsewhere stays");
    }

    @Test
    void menuKeysSwitchTheDeviceAndWaitForBitwigBeforeSwitchingBack ()
    {
        final Property [] keys = { Property.ENABLED, Property.PARAMETERS_VISIBLE, Property.EXPANDED, null, null, Property.PINNED, Property.WINDOW_OPEN };
        for (int index = 0; index < keys.length; index++)
        {
            if (keys[index] == null) continue;
            final Fixture f = new Fixture ();
            f.openBanks ();
            final String key = "ROW2_" + (index + 1);
            assertEquals (List.of (f.effect (0, new Switch (keys[index], true))), f.tap (key));
            assertEquals (AVAILABLE, f.light (key), "the light waits for Bitwig");
            assertEquals (List.of (), f.tap (key), "the second press waits for Bitwig");
            f.on = Set.of (keys[index]);
            assertEquals (List.of (f.effect (0, new Switch (keys[index], false))), f.observe ());
            assertEquals (SELECTED, f.light (key));
            f.on = Set.of ();
            assertEquals (List.of (), f.observe ());
            assertEquals (AVAILABLE, f.light (key));
        }
    }

    @Test
    void aWaitingSwitchIsDroppedWhenAnotherDeviceIsSelected ()
    {
        final Fixture f = new Fixture ();
        f.openBanks ();
        f.tap ("ROW2_1");
        f.tap ("ROW2_1");
        f.selected = 1;
        f.on = Set.of (Property.ENABLED);
        assertEquals (List.of (), f.observe ());
    }

    @Test
    void lowerKeysAndArrowsReachEveryParameterPage ()
    {
        final Fixture f = new Fixture ();
        f.pages = names (12);
        f.parameterPage = 3;
        f.openBanks ();
        assertEquals (SELECTED, f.light ("ROW1_4"));
        assertEquals (List.of (f.effect (0, new SelectPage (7))), f.tap ("ROW1_8"));
        assertEquals (OFF, f.light ("ARROW_LEFT"));
        assertEquals (List.of (), f.tap ("ARROW_LEFT"));
        assertEquals (List.of (f.effect (0, new SelectPage (11))), f.tap ("ARROW_RIGHT"));
        f.parameterPage = 7;
        f.observe ();
        assertEquals (List.of (f.effect (0, new SelectPage (11))), f.tap ("ARROW_RIGHT"), "the last page when there is none eight further");

        f.parameterPage = 9;
        f.observe ();
        assertEquals (List.of (AVAILABLE, SELECTED, AVAILABLE, AVAILABLE, OFF), IntStream.rangeClosed (1, 5).mapToObj (key -> f.light ("ROW1_" + key)).toList ());
        assertEquals (List.of (f.effect (0, new SelectPage (8))), f.tap ("ROW1_1"));
        assertEquals (List.of (f.effect (0, new SelectPage (1))), f.tap ("ARROW_LEFT"));
        assertEquals (OFF, f.light ("ARROW_RIGHT"));
        assertEquals (List.of (), f.tap ("ROW1_5"));
    }

    @Test
    void arrowsPageThroughTheListAndWithShiftMoveTheSelectedDevice ()
    {
        final Fixture f = new Fixture ();
        f.chain = names (11);
        f.selected = 2;
        f.observe ();
        f.tap ("DEVICE");
        assertEquals (List.of (f.effect (8, Action.SELECT)), f.tap ("ARROW_RIGHT"));
        assertEquals (List.of (), f.tap ("ARROW_LEFT"));
        f.press ("SHIFT");
        assertEquals (List.of (f.effect (2, Action.MOVE_LEFT)), f.tap ("ARROW_LEFT"));
        assertEquals (List.of (f.effect (2, Action.MOVE_RIGHT)), f.tap ("ARROW_RIGHT"));
        f.release ("SHIFT");
        f.selected = 10;
        f.observe ();
        assertEquals (List.of (f.effect (0, Action.SELECT)), f.tap ("ARROW_LEFT"));
        f.press ("SHIFT");
        assertEquals (OFF, f.light ("ARROW_RIGHT"));
        assertEquals (List.of (), f.tap ("ARROW_RIGHT"), "the last device cannot move further");
    }

    @Test
    void chainsAreShownOnTheKeysThatEnterThem ()
    {
        final Fixture f = new Fixture ();
        f.chains = List.of ("Pre FX", "Post FX");
        f.openBanks ();
        f.tap ("ROW2_4");
        assertEquals ("device-chains", f.page ());
        assertTrue (f.texts ().containsAll (List.of ("Pre FX", "Post FX", "Chains")));
        assertEquals (OFF, f.light ("ROW1_3"));
        assertEquals (List.of (), f.tap ("ROW1_3"));
        assertEquals (List.of (f.effect (0, new EnterChain ("Post FX"))), f.tap ("ROW1_2"));
        assertEquals ("device-banks", f.page ());

        for (final String back: List.of ("ROW2_4", "ROW2_5", "ROW2_8", "DEVICE"))
        {
            f.tap ("ROW2_4");
            assertEquals ("device-chains", f.page ());
            f.tap (back);
            assertEquals ("device-banks", f.page (), back);
        }
    }

    @Test
    void upLeavesANestedDeviceThenShowsTheListAndWithoutADeviceTheTrack ()
    {
        final Fixture f = new Fixture ();
        f.nested = true;
        f.openBanks ();
        assertEquals (List.of (f.effect (0, Action.SELECT_PARENT)), f.tap ("ROW2_8"));
        assertEquals ("device-banks", f.page ());
        f.nested = false;
        f.observe ();
        assertEquals (List.of (), f.tap ("ROW2_8"));
        assertEquals ("devices", f.page ());

        f.openBanks ();
        f.chain = List.of ();
        f.selected = -1;
        f.observe ();
        assertTrue (f.texts ().contains ("Please select a device or press 'Add Device'..."));
        for (final String key: List.of ("ROW2_1", "ROW2_2", "ROW2_3", "ROW2_6", "ROW2_7", "ROW1_1"))
            assertEquals (List.of (), f.tap (key));
        f.tap ("ROW2_8");
        assertEquals ("track", f.page ());
    }

    @Test
    void theListKeepsTheSharedTrackRow ()
    {
        final Fixture f = new Fixture ();
        f.tap ("DEVICE");
        assertTrue (f.texts ().contains ("Bass"));
        assertEquals (List.of (new de.mossgrabers.pull.core.api.effect.TrackEffect ("track-2", de.mossgrabers.pull.core.api.effect.TrackEffect.Action.SELECT)), f.tap ("ROW1_2"));
    }

    private static List<String> names (final int count) { return IntStream.rangeClosed (1, count).mapToObj (index -> "Device " + index).toList (); }
    private static ControlId button (final String name) { return PushControlIds.button (name); }

    private static final class Fixture
    {
        private final FakeCoreHost host;
        private List<String> chain = names (3);
        private int selected;
        private Set<Property> on = Set.of ();
        private boolean nested;
        private boolean layers;
        private List<String> pages = List.of ("Main", "More");
        private int parameterPage;
        private List<String> chains = List.of ();
        private boolean pads;
        private int layerCount;
        private int firstLayer;
        private int selectedLayer;
        private boolean emptyLayers;
        private String layerIds = "layer-";
        private List<String> sends = List.of ();

        private Fixture ()
        {
            final PullCoreProvider provider = new PullCoreProvider ();
            this.host = new FakeCoreHost (provider.create (), provider.descriptor ().requiredCapabilities ());
            this.host.initialBridge (this.bridge ());
            this.host.resumeOrdinaryWorkspace ();
            this.host.requestPage (LegacyControllerPageRequest.Operation.SELECT, "TRACK");
        }

        private void openBanks ()
        {
            this.observe ();
            this.tap ("DEVICE");
            if (!"devices".equals (this.page ())) this.tap ("DEVICE");
            this.tap ("ROW2_" + (this.selected % 8 + 1));
            assertEquals ("device-banks", this.page ());
        }

        private void openLayers (final int count)
        {
            this.layers = true;
            this.layerCount = count;
            this.observe ();
            this.tap ("DEVICE");
            this.tap ("ROW2_1");
            assertEquals ("device-selected-layer", this.page ());
        }

        private DeviceLayersSnapshot layers ()
        {
            final int size = this.pads ? 16 : 8;
            return new DeviceLayersSnapshot (this.pads, this.firstLayer, this.layerCount, IntStream.range (this.firstLayer, this.firstLayer + size).mapToObj (index -> index >= this.layerCount ? DeviceLayersSnapshot.Layer.EMPTY :
                new DeviceLayersSnapshot.Layer (this.layerIds + (index + 1), "Layer " + (index + 1), LAYER, index == this.selectedLayer, true, !this.emptyLayers, TrackMeterSnapshot.silent ())).toList (), this.sends);
        }

        private String page () { return this.host.effects ().desiredControllerPage ().effectivePage ().id (); }
        private RgbColor light (final String button) { return this.host.effects ().desiredOutput ().lights ().get (button (button)); }
        private DeviceEffect effect (final int index, final Change change) { return new DeviceEffect (new DeviceLocation ("track-1", this.chain, index), change); }

        private List<String> texts ()
        {
            return this.host.effects ().desiredOutput ().display ().commands ().stream ().filter (DisplayCommand.TextBox.class::isInstance).map (command -> ((DisplayCommand.TextBox) command).text ()).toList ();
        }

        /** Bitwig shows the current values. */
        private List<CoreEffect> observe () { return this.effects (() -> this.host.bridge (this.bridge ())); }
        private void press (final String button) { this.host.controllerButton (button (button), true); }
        private void release (final String button) { this.host.controllerButton (button (button), false); }
        private List<CoreEffect> tap (final String button)
        {
            return this.effects (() -> {
                this.press (button);
                this.release (button);
            });
        }

        private List<CoreEffect> effects (final Runnable action)
        {
            final int before = this.host.effects ().executionOrder ().size ();
            action.run ();
            final List<CoreEffect> all = this.host.effects ().executionOrder ();
            return List.copyOf (all.subList (before, all.size ()));
        }

        private ControllerBridgeSnapshot bridge ()
        {
            final var e = ControllerBridgeSnapshot.empty ();
            final var tracks = new java.util.ArrayList<TrackSnapshot> ();
            tracks.add (TestTrack.track ("track-1").name ("Lead").position (0).selected (true).build ());
            tracks.add (TestTrack.track ("track-2").name ("Bass").position (1).build ());
            while (tracks.size () < 8) tracks.add (TrackSnapshot.empty ());
            final var bank = new CurrentTrackBankSnapshot ("main", 0, tracks, java.util.Collections.nCopies (8, TrackMeterSnapshot.silent ()), "track-1", false, false,
                BankNavigationSnapshot.empty (), BankNavigationSnapshot.empty (), 0);
            final var settings = new ControllerSettingsSnapshot (true, false, "VOLUME", 0, CursorSendBankSnapshot.empty (), false, 127, SessionSettingsSnapshot.empty (),
                ControllerHardwareSettingsSnapshot.empty (), RibbonSettingsSnapshot.empty (), 0, "Linear", List.of (), ScaleSettingsSnapshot.empty ());
            final var device = new SelectedDeviceSnapshot (new DeviceLocation ("track-1", this.chain, this.selected), this.on, this.nested, this.layers, this.pages, this.parameterPage, this.chains, "");
            return new ControllerBridgeSnapshot (e.transport (), tracks.get (0), e.sessionBank (), e.layout (), e.noteView (), e.noteRepeat (), e.drum (), e.parameters (), e.controllerMappingFeedback (), e.master (), e.project (),
                e.automation (), e.encoderConfiguration (), bank, e.transportSettings (), settings, e.applicationUi (), e.controllerPages (), e.browser (), e.controllerHardware (), e.pageDisplay (), device, this.layers ? this.layers () : DeviceLayersSnapshot.empty (), e.launcherClip ());
        }
    }
}
