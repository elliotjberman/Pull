// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.testing;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.output.*;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.*;
import static de.mossgrabers.pull.core.api.LegacyControllerPageRequest.Operation.*;
import static de.mossgrabers.pull.core.api.effect.SetControllerIntegerSettingEffect.Setting.*;
import static org.junit.jupiter.api.Assertions.*;


/** Scale, root, chromatic and pad layout choices through routed input and later read-back. */
class ScalesPageCoreTest
{
    private static final RgbColor OFF = new RgbColor (0, 0, 0);
    private static final RgbColor ON = new RgbColor (30, 30, 30);
    private static final RgbColor SELECTED = new RgbColor (255, 255, 255);
    private static final List<String> SCALES = List.of ("Major", "Minor", "Dorian", "Mixolydian", "Lydian");
    private static final List<String> ROOTS = List.of ("C", "G", "D", "A", "E", "B", "F", "Bb", "Eb", "Ab", "Db", "Gb");
    private static final List<String> LAYOUTS = List.of ("4th ^", "4th >", "3rd ^", "3rd >", "Seqent ^", "Seqent >", "8th ^", "8th >", "8th ^ centered", "8th > centered", "Staggered ^", "Staggered >");

    @Test
    void scalesButtonOpensThePageAndReturnsToTheOneBelow ()
    {
        final var host = host ();
        host.requestPage (SELECT, "PAN");
        assertEquals (new RgbColor (60, 60, 60), light (host, "SCALES"));
        click (host, "SCALES");
        assertEquals ("SCALES", page (host));
        assertEquals (SELECTED, light (host, "SCALES"));
        assertTrue (text (host).containsAll (List.of ("Major", "Gb", "In Key")));
        click (host, "SCALES");
        assertEquals ("PAN", page (host));
        assertTrue (writes (host).isEmpty ());
    }

    @ParameterizedTest
    @CsvSource ({ "ROW1_1, SCALE, 3", "ROW2_1, SCALE, 1", "ROW1_2, SCALE_ROOT, 0", "ROW1_7, SCALE_ROOT, 5", "ROW2_2, SCALE_ROOT, 6", "ROW2_7, SCALE_ROOT, 11" })
    void buttonsWriteOnReleaseAndLightsWaitForReadBack (final String button, final SetControllerIntegerSettingEffect.Setting setting, final int value)
    {
        final var host = scales (state (2, 3, false, 0));
        final var lights = host.effects ().desiredOutput ().lights ();
        edge (host, button, true);
        assertTrue (writes (host).isEmpty ());
        edge (host, button, false);
        assertEquals (List.of (new SetControllerIntegerSettingEffect (setting, value)), writes (host));
        assertEquals (lights, host.effects ().desiredOutput ().lights (), "the requested choice is not observed state");
        observe (host, setting == SCALE ? state (value, 3, false, 0) : state (2, value, false, 0));
        assertEquals (setting == SCALE ? ON : SELECTED, light (host, button));
    }

    @Test
    void stepButtonsStopAtBothEndsAndTurnTheirLightOff ()
    {
        final var host = scales (state (0, 0, false, 0));
        assertEquals (OFF, light (host, "ROW2_1"));
        assertEquals (ON, light (host, "ROW1_1"));
        click (host, "ROW2_1");
        assertTrue (writes (host).isEmpty ());
        observe (host, state (4, 0, false, 0));
        assertEquals (ON, light (host, "ROW2_1"));
        assertEquals (OFF, light (host, "ROW1_1"));
        click (host, "ROW1_1");
        click (host, "ROW1_8");
        assertTrue (writes (host).isEmpty ());
    }

    @Test
    void chromaticTogglesFromTheObservedValue ()
    {
        final var host = scales (state (0, 0, false, 0));
        click (host, "ROW2_8");
        assertEquals (List.of (new SetControllerBooleanSettingEffect (SetControllerBooleanSettingEffect.Setting.SCALE_CHROMATIC, true)), effects (host, SetControllerBooleanSettingEffect.class));
        assertEquals (ON, light (host, "ROW2_8"));
        observe (host, state (0, 0, true, 0));
        assertEquals (SELECTED, light (host, "ROW2_8"));
        assertTrue (text (host).contains ("Chromatic"));
        click (host, "ROW2_8");
        assertEquals (new SetControllerBooleanSettingEffect (SetControllerBooleanSettingEffect.Setting.SCALE_CHROMATIC, false), effects (host, SetControllerBooleanSettingEffect.class).get (1));
    }

    @Test
    void onlyTheFirstKnobStepsScalesAndItNeedsEightCountsPerScale ()
    {
        final var host = scales (state (1, 0, false, 0));
        for (int index = 2; index <= 8; index++) host.controllerMotion (knob (index), InputKind.RELATIVE, 40);
        host.controllerMotion (knob (1), InputKind.RELATIVE, 5);
        assertTrue (writes (host).isEmpty ());
        host.controllerMotion (knob (1), InputKind.RELATIVE, -5);
        assertTrue (writes (host).isEmpty (), "turning back starts counting again");
        host.controllerMotion (knob (1), InputKind.RELATIVE, -3);
        assertEquals (List.of (new SetControllerIntegerSettingEffect (SCALE, 0)), writes (host));
        observe (host, state (0, 0, false, 0));
        host.controllerMotion (knob (1), InputKind.RELATIVE, 500);
        assertEquals (new SetControllerIntegerSettingEffect (SCALE, 4), writes (host).get (1));
    }

    @ParameterizedTest
    @CsvSource ({ "ROW1_1, 0, 0", "ROW1_2, 0, 2", "ROW1_2, 5, 3", "ROW1_6, 1, 11", "ROW1_8, 4, 5", "ROW1_8, 5, 4", "ROW1_7, 2, 2", "ROW2_2, 2, 2" })
    void heldShiftPicksALayoutFamilyOrFlipsItsOrientation (final String button, final int before, final int after)
    {
        final var host = scales (state (1, 1, false, before));
        edge (host, "SHIFT", true);
        assertEquals ("SCALES", page (host));
        assertTrue (text (host).containsAll (List.of ("Scale layout", "4th", "8th centered")));
        assertEquals (SELECTED, light (host, "ROW1_" + (before / 2 + 1)));
        host.controllerMotion (knob (1), InputKind.RELATIVE, 40);
        click (host, button);
        assertEquals (before == after ? List.of () : List.of (new SetControllerIntegerSettingEffect (SCALE_LAYOUT, after)), writes (host));
        edge (host, "SHIFT", false);
        assertFalse (text (host).contains ("Scale layout"));
    }

    @Test
    void releasingShiftFirstKeepsTheLayoutChoiceThatWasPressed ()
    {
        final var host = scales (state (1, 1, false, 0));
        edge (host, "SHIFT", true);
        edge (host, "ROW1_3", true);
        edge (host, "SHIFT", false);
        edge (host, "ROW1_3", false);
        assertEquals (List.of (new SetControllerIntegerSettingEffect (SCALE_LAYOUT, 4)), writes (host));
    }

    @Test
    void quickPressesAddUpWhileTheFirstWriteIsStillUnconfirmed ()
    {
        final var host = scales (state (0, 0, false, 0));
        click (host, "ROW1_1");
        click (host, "ROW1_1");
        assertEquals (List.of (new SetControllerIntegerSettingEffect (SCALE, 1)), writes (host));
        observe (host, state (1, 0, false, 0));
        assertEquals (new SetControllerIntegerSettingEffect (SCALE, 2), writes (host).get (1));
    }

    @Test
    void missingSettingsShowNothingAndCannotKeepAHeldButton ()
    {
        final var host = scales (state (1, 0, false, 0));
        edge (host, "ROW1_1", true);
        observe (host, ScaleSettingsSnapshot.empty ());
        assertTrue (text (host).isEmpty ());
        for (int index = 1; index <= 8; index++)
        {
            assertEquals (OFF, light (host, "ROW1_" + index));
            assertEquals (OFF, light (host, "ROW2_" + index));
        }
        observe (host, state (1, 0, false, 0));
        edge (host, "ROW1_1", false);
        assertTrue (writes (host).isEmpty ());
    }

    @Test
    void leavingThePageDropsAHeldButton ()
    {
        final var host = scales (state (1, 0, false, 0));
        edge (host, "ROW1_1", true);
        host.requestPage (SELECT, "PAN");
        edge (host, "ROW1_1", false);
        assertTrue (writes (host).isEmpty ());
    }

    private static FakeCoreHost host ()
    {
        final var provider = new PullCoreProvider ();
        final var host = new FakeCoreHost (provider.create (), provider.descriptor ().requiredCapabilities ());
        host.initialBridge (bridge (state (0, 0, false, 0)));
        host.start (Optional.empty ());
        return host;
    }

    private static FakeCoreHost scales (final ScaleSettingsSnapshot state)
    {
        final var host = host ();
        observe (host, state);
        click (host, "SCALES");
        return host;
    }

    private static ControllerBridgeSnapshot bridge (final ScaleSettingsSnapshot scales)
    {
        final var e = ControllerBridgeSnapshot.empty ();
        final var layout = new ControllerLayoutSnapshot (1, "PLAY", "TRACK", false, false, 0, GridPressureConfiguration.OFF);
        final var settings = new ControllerSettingsSnapshot (true, false, "VOLUME", 0, CursorSendBankSnapshot.empty (), false, 127, SessionSettingsSnapshot.empty (), ControllerHardwareSettingsSnapshot.empty (), RibbonSettingsSnapshot.empty (), 0, "Linear", List.of (), scales);
        return new ControllerBridgeSnapshot (e.transport (), e.selectedTrack (), e.sessionBank (), layout, e.noteView (), e.noteRepeat (), e.drum (), e.parameters (), e.controllerMappingFeedback (), e.master (), e.project (), e.automation (), e.encoderConfiguration (), e.currentTrackBank (), e.transportSettings (), settings, e.applicationUi (), e.controllerPages (), e.browser (), e.controllerHardware ());
    }

    private static ScaleSettingsSnapshot state (final int scale, final int root, final boolean chromatic, final int layout) { return new ScaleSettingsSnapshot (true, SCALES, scale, ROOTS, root, chromatic, "C1 to G8", LAYOUTS, layout); }
    private static void observe (final FakeCoreHost host, final ScaleSettingsSnapshot scales) { host.bridge (bridge (scales)); }
    private static ControlId knob (final int index) { return PushControlIds.continuous ("KNOB" + index); }
    private static void edge (final FakeCoreHost host, final String name, final boolean pressed) { host.controllerButton (PushControlIds.button (name), pressed); }
    private static void click (final FakeCoreHost host, final String name) { edge (host, name, true); edge (host, name, false); }
    private static String page (final FakeCoreHost host) { return host.effects ().desiredControllerPage ().effectivePage ().legacyAlias (); }
    private static RgbColor light (final FakeCoreHost host, final String name) { return host.effects ().desiredOutput ().lights ().get (PushControlIds.button (name)); }
    private static List<String> text (final FakeCoreHost host) { return host.effects ().desiredOutput ().display ().commands ().stream ().filter (DisplayCommand.TextBox.class::isInstance).map (DisplayCommand.TextBox.class::cast).map (DisplayCommand.TextBox::text).toList (); }
    private static <T> List<T> effects (final FakeCoreHost host, final Class<T> type) { return host.effects ().executionOrder ().stream ().filter (type::isInstance).map (type::cast).toList (); }
    private static List<SetControllerIntegerSettingEffect> writes (final FakeCoreHost host) { return effects (host, SetControllerIntegerSettingEffect.class); }
}
