// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.AutomationSnapshot;
import de.mossgrabers.pull.core.api.AutomationWriteMode;
import de.mossgrabers.pull.core.api.ClipCatalogSnapshot;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ParameterBridgeSnapshot;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterTargetIdentitySnapshot;
import de.mossgrabers.pull.core.api.ParameterTargetKind;
import de.mossgrabers.pull.core.api.ParameterTargetRef;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.TransportSnapshot;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The project macros' automation dots, from host state and knob input to drawn output. */
class AutomationDotCoreTest
{
    private static final RgbColor ACTIVE = new RgbColor (143, 164, 255);
    private static final RgbColor OVERRIDDEN = new RgbColor (39, 217, 39);
    private static final RgbColor WRITING = new RgbColor (255, 0, 0);
    private static final ControlId KNOB = PushControlIds.continuous ("KNOB1");

    private final FakeCoreHost host = new FakeCoreHost (new PullCoreProvider ().create (), new PullCoreProvider ().descriptor ().requiredCapabilities (), ClipCatalogSnapshot.empty (), Map.of (), Set.of ());
    private String displayed = "64 units";
    private String project = "project-a";
    private boolean automated = true;
    private boolean overridden;
    private boolean writing;
    private boolean playing = true;
    private boolean touched;

    @BeforeEach
    void openMacros ()
    {
        this.host.start (Optional.empty ());
        this.observe ();
    }

    @Test
    void dotFollowsReportedAutomationOnKnobsAndToggles ()
    {
        for (final String value: new String [] { "64 units", "On", "Off" })
        {
            this.displayed = value;
            this.automated = true;
            this.observe ();
            assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots (), value);
            this.automated = false;
            this.observe ();
            assertEquals (Map.of (), this.dots (), value);
        }
    }

    @Test
    void turningAnAutomatedMacroMarksOnlyItOnceBitwigReportsTheOverride ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots (), "a submitted turn is not host read-back");
        this.overridden = true;
        this.observe ();
        assertEquals (Map.of (0, OVERRIDDEN, 1, ACTIVE), this.dots ());

        this.press ("SCALES");
        this.host.advance (Duration.ofSeconds (5));
        this.press ("USER");
        assertEquals (Map.of (0, OVERRIDDEN, 1, ACTIVE), this.dots (), "other pages do not forget it");

        this.overridden = false;
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots (), "restoring automation gives it back");
        this.overridden = true;
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots (), "a new override needs a new turn");
    }

    @Test
    void resettingAMacroAlsoTakesItOver ()
    {
        this.host.controllerButton (PushControlIds.button ("DELETE"), true);
        this.host.controllerTouch (KNOB, true);
        this.overridden = true;
        this.observe ();
        assertEquals (Map.of (0, OVERRIDDEN, 1, ACTIVE), this.dots ());
    }

    @Test
    void overridesFromElsewhereAreNotAttributedToAMacro ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.host.advance (Duration.ofSeconds (2));
        this.overridden = true;
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots ());
        this.host.controllerTouch (KNOB, true);
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots (), "touching alone changes nothing");
    }

    @Test
    void turningWhileStoppedIsNotAnOverrideEvenIfAnotherMacroIsOverridden ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.playing = false;
        this.observe ();
        this.host.controllerMotion (PushControlIds.continuous ("KNOB2"), InputKind.RELATIVE, 1);
        this.observe ();
        assertEquals (Map.of (0, OVERRIDDEN, 1, ACTIVE), this.dots ());
    }

    @Test
    void anotherProjectStartsClean ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.observe ();
        this.project = "project-b";
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots ());
        this.project = "project-a";
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots ());
    }

    @Test
    void touchedMacroIsRedOnlyWhileItsMovesAreRecorded ()
    {
        this.automated = false;
        this.writing = true;
        this.observe ();
        assertEquals (Map.of (), this.dots ());
        this.touched = true;
        this.observe ();
        assertEquals (Map.of (0, WRITING), this.dots (), "also before the first point exists");
        this.playing = false;
        this.observe ();
        assertEquals (Map.of (), this.dots ());
    }

    @Test
    void recordingOverAnOverriddenMacroGivesItBackToAutomation ()
    {
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.overridden = true;
        this.observe ();
        this.writing = true;
        this.touched = true;
        this.observe ();
        this.host.controllerMotion (KNOB, InputKind.RELATIVE, 1);
        this.touched = false;
        this.observe ();
        assertEquals (Map.of (0, ACTIVE, 1, ACTIVE), this.dots ());
    }

    private void press (final String button)
    {
        this.host.controllerButton (PushControlIds.button (button), true);
        this.host.controllerButton (PushControlIds.button (button), false);
    }

    /** Deliver the current host state as a later snapshot. */
    private void observe ()
    {
        final Map<ParameterSlot, ParameterTargetSnapshot> slots = new LinkedHashMap<> ();
        for (int index = 0; index < 2; index++)
            slots.put (ParameterSlot.projectRemote (index), new ParameterTargetSnapshot (target (index), "Macro " + index, 64, 64, this.displayed, -1, 0.5, Optional.empty (), this.automated, new ParameterTargetIdentitySnapshot ("project-remote", this.project, 0, index)));
        final var parameters = new ParameterBridgeSnapshot (slots, Map.of (), this.touched ? Set.of (target (0)) : Set.of ());
        final var e = ControllerBridgeSnapshot.empty ();
        this.host.bridge (new ControllerBridgeSnapshot (new TransportSnapshot (true, true, this.playing, false, false, false, false, false, false, 120, 0, 4, 4), e.selectedTrack (), e.sessionBank (), e.layout (), e.noteView (), e.noteRepeat (), e.drum (), parameters, e.controllerMappingFeedback (), e.master (), e.project (),
            new AutomationSnapshot (this.project, this.writing, false, AutomationWriteMode.TOUCH, this.overridden)));
    }

    private static ParameterTargetRef target (final int index) { return new ParameterTargetRef (ParameterTargetKind.LIVE, "macro-" + index); }

    private Map<Integer, RgbColor> dots ()
    {
        final Map<Integer, RgbColor> dots = new HashMap<> ();
        for (final DisplayCommand command: this.host.effects ().desiredOutput ().display ().commands ())
            if (command instanceof final DisplayCommand.Circle circle && Set.of (ACTIVE, OVERRIDDEN, WRITING).contains (circle.color ()))
                dots.put (Integer.valueOf ((int) circle.centerX () / 120), circle.color ());
        return dots;
    }
}
