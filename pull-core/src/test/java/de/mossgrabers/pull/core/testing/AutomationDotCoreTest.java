// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Automation dots on every page with parameters, from host state and knob input to drawn output. */
class AutomationDotCoreTest
{
    private static final RgbColor ACTIVE = new RgbColor (143, 164, 255);
    private static final RgbColor OVERRIDDEN = new RgbColor (39, 217, 39);
    private static final RgbColor WRITING = new RgbColor (255, 0, 0);
    private static final Map<Integer, RgbColor> BOTH_ACTIVE = Map.of (0, ACTIVE, 1, ACTIVE);
    private static final Map<Integer, RgbColor> FIRST_OVERRIDDEN = Map.of (0, OVERRIDDEN, 1, ACTIVE);
    private static final ControlId KNOB = PushControlIds.continuous ("KNOB1");

    private final FakeCoreHost host = new FakeCoreHost (new PullCoreProvider ().create (), new PullCoreProvider ().descriptor ().requiredCapabilities (), ClipCatalogSnapshot.empty (), Map.of (), Set.of ());
    private String page = "";
    private String displayed = "64 units";
    private String project = "project-a";
    private String deviceOwner = "device";
    private boolean automated = true;
    private boolean overridden;
    private boolean writing;
    private boolean playing = true;
    private boolean touched;

    @BeforeEach
    void openMacros ()
    {
        this.host.start (Optional.empty ());
        this.open ("USER");
    }

    @ParameterizedTest
    @ValueSource (strings = { "USER", "TRACK", "VOLUME", "PAN", "SEND1", "MASTER", "DEVICE_PARAMS", "DEVICE_CHAINS", "DEVICE_LAYER", "DEVICE_LAYER_VOLUME", "CROSSFADER" })
    void everyPageShowsWhichParameterWasTakenOver (final String page)
    {
        this.open (page);
        assertEquals (BOTH_ACTIVE, this.dots ());
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        assertEquals (BOTH_ACTIVE, this.dots (), "a submitted turn is not host read-back");
        this.overridden = true;
        this.observe ();
        assertEquals (FIRST_OVERRIDDEN, this.dots ());

        this.open ("SCALES");
        this.host.advance (Duration.ofSeconds (5));
        this.open (page);
        assertEquals (FIRST_OVERRIDDEN, this.dots (), "other pages do not forget it");

        this.overridden = false;
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots (), "restoring automation gives it back");
        this.overridden = true;
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots (), "a new override needs a new turn");
        this.automated = false;
        this.observe ();
        assertEquals (Map.of (), this.dots ());
    }

    @Test
    void theSameParameterIsOverriddenOnEveryPageShowingIt ()
    {
        this.open ("VOLUME");
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.open ("TRACK");
        assertEquals (FIRST_OVERRIDDEN, this.dots ());
    }

    @Test
    void theMasterKnobTakesOverTheMasterVolume ()
    {
        this.open ("MASTER");
        this.host.parameterMutation (PushControlIds.continuous ("MASTER_KNOB"), this.parameter (ParameterSlot.MASTER_VOLUME, "project-master", this.project, 0));
        this.overridden = true;
        this.observe ();
        assertEquals (FIRST_OVERRIDDEN, this.dots ());
    }

    @Test
    void grooveHasDotsToo ()
    {
        this.open ("GROOVE");
        assertEquals (Map.of (2, ACTIVE, 3, ACTIVE), this.dots ());
        this.host.controllerMotion (PushControlIds.continuous ("KNOB3"), InputKind.RELATIVE, 1);
        this.overridden = true;
        this.observe ();
        assertEquals (Map.of (2, OVERRIDDEN, 3, ACTIVE), this.dots ());
    }

    @Test
    void togglesHaveDotsToo ()
    {
        for (final String value: new String [] { "On", "Off" })
        {
            this.displayed = value;
            this.observe ();
            assertEquals (BOTH_ACTIVE, this.dots (), value);
        }
    }

    @Test
    void resettingAParameterAlsoTakesItOver ()
    {
        this.host.controllerButton (PushControlIds.button ("DELETE"), true);
        this.host.controllerTouch (KNOB, true);
        this.overridden = true;
        this.observe ();
        assertEquals (FIRST_OVERRIDDEN, this.dots ());
    }

    @Test
    void overridesFromElsewhereAreNotAttributedToAParameter ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.host.advance (Duration.ofSeconds (2));
        this.overridden = true;
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots ());
        this.host.controllerTouch (KNOB, true);
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots (), "touching alone changes nothing");
    }

    @Test
    void turningWhileStoppedIsNotAnOverrideEvenIfAnotherParameterIsOverridden ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.playing = false;
        this.observe ();
        this.host.controllerMotion (PushControlIds.continuous ("KNOB2"), InputKind.RELATIVE, 1);
        this.observe ();
        assertEquals (FIRST_OVERRIDDEN, this.dots ());
    }

    @Test
    void anotherProjectStartsClean ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.observe ();
        for (final String next: new String [] { "project-b", "project-a" })
        {
            this.project = next;
            this.observe ();
            assertEquals (BOTH_ACTIVE, this.dots ());
        }
    }

    @Test
    void touchedParameterIsRedWhileItsMovesAreRecordedAndThenBlue ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.writing = true;
        this.touched = true;
        this.observe ();
        assertEquals (Map.of (0, WRITING, 1, ACTIVE), this.dots ());
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.touched = false;
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots (), "recording ends the override");
        this.playing = false;
        this.touched = true;
        this.observe ();
        assertEquals (BOTH_ACTIVE, this.dots (), "nothing is recorded while stopped");
    }

    private void open (final String page)
    {
        this.page = page;
        this.deviceOwner += "'"; // Bitwig has no device IDs, so every opened device page is a new owner
        this.observe ();
        this.host.requestPage (LegacyControllerPageRequest.Operation.SELECT, page);
        this.observe ();
    }

    /** Deliver the current host state as a later snapshot. */
    private void observe ()
    {
        final Map<ParameterSlot, ParameterTargetSnapshot> slots = new LinkedHashMap<> ();
        for (int index = 0; index < 2; index++)
        {
            this.add (slots, ParameterSlot.projectRemote (index), "project-remote", this.project, index);
            this.add (slots, new ParameterSlot (ParameterBankId.GROOVE, index), "project-groove", this.project, index);
            this.add (slots, ParameterSlot.trackVolume (index), "channel-volume", "track-" + index, 0);
            this.add (slots, ParameterSlot.trackPan (index), "channel-pan", "track-" + index, 0);
            this.add (slots, ParameterSlot.trackSend (0, index), "channel-send", "track-" + index, 0);
            this.add (slots, new ParameterSlot (ParameterBankId.LAYER_VOLUME, index), "channel-volume", "layer-" + index, 0);
            this.add (slots, new ParameterSlot (ParameterBankId.TRACK_CROSSFADE, index), "channel-crossfade", "track-" + index, 0);
            this.add (slots, ParameterSlot.selectedDeviceRemote (index), "retained-device-remote", this.deviceOwner, index);
        }
        this.add (slots, ParameterSlot.SELECTED_TRACK_VOLUME, "channel-volume", "track-0", 0);
        this.add (slots, ParameterSlot.SELECTED_TRACK_PAN, "channel-pan", "track-0", 0);
        this.add (slots, new ParameterSlot (ParameterBankId.SELECTED_LAYER, 0), "channel-volume", "layer-0", 0);
        this.add (slots, new ParameterSlot (ParameterBankId.SELECTED_LAYER, 1), "channel-pan", "layer-0", 0);
        this.add (slots, ParameterSlot.MASTER_MIX_VOLUME, "project-master", this.project, 0);
        this.add (slots, ParameterSlot.MASTER_MIX_PAN, "project-master", this.project, 1);
        final var parameters = new ParameterBridgeSnapshot (slots, Map.of (), this.touched ? Set.of (slots.get (ParameterSlot.projectRemote (0)).target ()) : Set.of ());
        final List<TrackSnapshot> tracks = List.of (TestTrack.track ("track-0").selected (true).build (), TestTrack.track ("track-1").position (1).build ());
        final var crossfade = new DevicePageState (DevicePageState.Kind.CROSSFADE, List.of (channel (0), channel (1)), channel (0), List.of (), DevicePageState.Selection.empty ());
        final var layers = new DeviceLayersSnapshot (false, 0, 2, List.of (layer (0), layer (1)), List.of ());
        final var device = new SelectedDeviceSnapshot (new DeviceLocation ("track-0", List.of ("Device"), 0), Set.of (), false, true, List.of ("Page"), 0, List.of ("Chain"), this.deviceOwner);
        final var e = ControllerBridgeSnapshot.empty ();
        this.host.bridge (new ControllerBridgeSnapshot (new TransportSnapshot (true, true, this.playing, false, false, false, false, false, false, 120, 0, 4, 4), tracks.get (0), e.sessionBank (), e.layout (), e.noteView (), e.noteRepeat (), e.drum (), parameters, e.controllerMappingFeedback (),
            new MasterSnapshot (true, this.project, "Project", true, false, false, false, false, "Master", new RgbColor (0, 100, 200), true, true, false, 0, 0), e.project (),
            new AutomationSnapshot (this.project, this.writing, false, AutomationWriteMode.TOUCH, this.overridden), new EncoderConfigurationSnapshot (true, 1024, 10, 0, -90), TestTrack.bank ("main", 0, tracks, "track-0", false, false),
            e.transportSettings (), e.controllerSettings (), e.applicationUi (), e.controllerPages (), e.browser (), e.controllerHardware (), "CROSSFADER".equals (this.page) ? new ControllerPageDisplaySnapshot (this.page, crossfade) : "GROOVE".equals (this.page) ? new ControllerPageDisplaySnapshot (this.page, new EditingPageState.Groove (true, List.of ())) : e.pageDisplay (), device, layers, e.launcherClip ()));
    }

    private void add (final Map<ParameterSlot, ParameterTargetSnapshot> slots, final ParameterSlot slot, final String domain, final String owner, final int index) { slots.put (slot, this.parameter (slot, domain, owner, index)); }

    private ParameterTargetSnapshot parameter (final ParameterSlot slot, final String domain, final String owner, final int index)
    {
        return new ParameterTargetSnapshot (new ParameterTargetRef (ParameterTargetKind.LIVE, slot.toString ()), "Parameter", 512, 512, this.displayed, -1, 0.5, Optional.empty (), this.automated,
            new ParameterTargetIdentitySnapshot (domain, owner, 0, index, owner.startsWith ("layer") ? this.deviceOwner : ""));
    }

    private static DevicePageState.Channel channel (final int index)
    {
        return new DevicePageState.Channel (true, "track-" + index, "Track", "AUDIO", new RgbColor (50, 50, 50), index == 0, true, false, false, false, false, false, false, 0, 0);
    }

    private static DeviceLayersSnapshot.Layer layer (final int index)
    {
        return new DeviceLayersSnapshot.Layer ("layer-" + index, "Layer", new RgbColor (50, 50, 50), index == 0, true, true, TrackMeterSnapshot.silent ());
    }

    private Map<Integer, RgbColor> dots ()
    {
        final Map<Integer, RgbColor> dots = new HashMap<> ();
        for (final DisplayCommand command: this.host.effects ().desiredOutput ().display ().commands ())
            if (command instanceof final DisplayCommand.Circle circle && Set.of (ACTIVE, OVERRIDDEN, WRITING).contains (circle.color ()))
                dots.put (Integer.valueOf ((int) circle.centerX () / 120), circle.color ());
        return dots;
    }
}
