// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.view;

import de.mossgrabers.pull.core.api.ClipCatalogSnapshot;
import de.mossgrabers.pull.core.api.ControlId;
import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.InputRouteMode;
import de.mossgrabers.pull.core.api.PushControlIds;
import de.mossgrabers.pull.core.api.effect.ConsumeControllerButtonEffect;
import de.mossgrabers.pull.core.api.effect.CoreEffect;
import de.mossgrabers.pull.core.api.effect.ShowHostNotificationEffect;
import de.mossgrabers.pull.core.api.event.ControllerInputEvent;
import de.mossgrabers.pull.core.api.event.CoreEvent;
import de.mossgrabers.pull.core.api.event.InputKind;
import de.mossgrabers.pull.core.api.event.InputPhase;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One page with a few combinations; Mute and Play belong to it, everything else still belongs to the shell. */
class ShortcutTest
{
    private static final CoreEffect MUTE_TAP = say ("mute tap");
    private static final CoreEffect PLAY_TAP = say ("play tap");
    private static final CoreEffect MUTE_PLAY = say ("mute + play");
    private static final CoreEffect SELECT_PLAY = say ("select + play");
    private static final CoreEffect DELETE_PLAY = say ("delete + play");
    private static final CoreEffect SHIFT_SELECT_PLAY = say ("shift + select + play");

    private final Page page = new Page ();
    private final RoutedWorkspace workspace = new RoutedWorkspace (CompiledWorkspace.compile ("shortcuts", List.of (this.page)));
    private final Set<ControlId> pressed = new LinkedHashSet<> ();
    private long sequence;

    @ParameterizedTest
    @ValueSource (booleans = { false, true })
    void aCombinationRunsOnceAndNeitherButtonDoesItsOwnThingWhicheverIsReleasedFirst (final boolean heldFirst)
    {
        assertTrue (this.down ("MUTE").isEmpty ());
        assertEquals (List.of (MUTE_PLAY), this.down ("PLAY"));
        assertTrue (this.up (heldFirst ? "MUTE" : "PLAY").isEmpty ());
        assertTrue (this.up (heldFirst ? "PLAY" : "MUTE").isEmpty ());
        this.down ("MUTE");
        assertEquals (List.of (MUTE_TAP), this.up ("MUTE"), "the next press starts fresh");
    }

    @Test
    void oneHoldCanCompleteSeveralCombinations ()
    {
        this.down ("MUTE");
        assertEquals (List.of (MUTE_PLAY), this.down ("PLAY"));
        this.up ("PLAY");
        assertEquals (List.of (MUTE_PLAY), this.down ("PLAY"));
        this.up ("PLAY");
        assertTrue (this.up ("MUTE").isEmpty ());
    }

    @Test
    void ordinaryButtonsKeepTheirTapWhenAnythingUnlistedOverlapsThem ()
    {
        this.down ("PLAY");
        this.down ("MUTE");
        this.down ("NEW");
        this.edge (PushControlIds.pad (1), InputKind.PAD, true);
        assertEquals (List.of (PLAY_TAP), this.up ("PLAY"));
        assertEquals (List.of (MUTE_TAP), this.up ("MUTE"));
    }

    @ParameterizedTest
    @ValueSource (strings = { "SELECT", "DELETE", "DUPLICATE", "STOP_CLIP" })
    void anyOtherButtonCancelsAHeldModifierOnceIncludingButtonsTheShellOwns (final String modifier)
    {
        final CoreEffect consumed = new ConsumeControllerButtonEffect (PushControlIds.button (modifier));
        this.down (modifier);
        assertTrue (this.down ("SHIFT").isEmpty (), "Shift only changes what the modifier means");
        assertEquals (List.of (consumed), this.down ("NEW"));
        assertTrue (this.down ("UNDO").isEmpty ());
    }

    @Test
    void aCombinationNeedsAPressTheCoreOwnsSinceTheShellWouldActOnItToo ()
    {
        this.page.shortcuts.add (new Shortcut (Set.of (PushControlIds.button ("MUTE")), InputKind.BUTTON, Set.of (PushControlIds.button ("ROW1_1")), (button, snapshot) -> List.of (MUTE_PLAY)));
        final var watching = new RoutedWorkspace (CompiledWorkspace.compile ("watching", List.of (this.page)));
        this.pressed.add (PushControlIds.button ("MUTE"));
        watching.handle (press ("MUTE"), this.snapshot ());
        this.pressed.add (PushControlIds.button ("ROW1_1"));
        assertTrue (watching.handle (press ("ROW1_1"), this.snapshot ()).effects ().isEmpty ());
    }

    @Test
    void padsOutsideTheListLeaveAHeldModifierAlone ()
    {
        this.down ("SELECT");
        assertTrue (this.edge (PushControlIds.pad (1), InputKind.PAD, true).isEmpty ());
    }

    @Test
    void theModifierPressedLastDecidesAndShiftIsNeverCancelled ()
    {
        this.down ("SELECT");
        this.down ("DELETE");
        assertTrue (this.down ("PLAY").contains (DELETE_PLAY));
        this.up ("PLAY");
        this.up ("SELECT");
        this.down ("SELECT");
        final List<CoreEffect> select = this.down ("PLAY");
        assertTrue (select.contains (SELECT_PLAY) && !select.contains (DELETE_PLAY));
        this.up ("PLAY");
        this.up ("DELETE");
        this.down ("SHIFT");
        assertEquals (List.of (SHIFT_SELECT_PLAY), this.down ("PLAY"), "more held buttons is the more exact match");
    }

    @Test
    void theShellStillRunsItsOwnButtonsWhileThePageWatchesThem ()
    {
        final var routes = this.workspace.start (this.snapshot ()).desiredInputRoutes ();
        for (final String button: List.of ("SELECT", "DELETE", "NEW", "BROWSE", "ROW1_1"))
            assertEquals (Optional.of (InputRouteMode.OBSERVE), routes.mode (PushControlIds.button (button), InputKind.BUTTON));
        assertEquals (Optional.of (InputRouteMode.EXCLUSIVE), routes.mode (PushControlIds.button ("PLAY"), InputKind.BUTTON));
    }

    @Test
    void aCombinationCannotBeListedTwiceOrPressSomethingItsViewDoesNotOwn ()
    {
        final Page twice = new Page ();
        twice.shortcuts.add (twice.shortcuts.getFirst ());
        assertThrows (IllegalArgumentException.class, () -> CompiledWorkspace.compile ("twice", List.of (twice)));
        final Page foreign = new Page ();
        foreign.shortcuts.add (new Shortcut (Set.of (PushControlIds.button ("SELECT")), InputKind.BUTTON, Set.of (PushControlIds.button ("NEW")), (button, snapshot) -> List.of ()));
        assertThrows (IllegalArgumentException.class, () -> CompiledWorkspace.compile ("foreign", List.of (foreign)));
    }

    private List<CoreEffect> down (final String button) { return this.edge (PushControlIds.button (button), InputKind.BUTTON, true); }
    private List<CoreEffect> up (final String button) { return this.edge (PushControlIds.button (button), InputKind.BUTTON, false); }

    private List<CoreEffect> edge (final ControlId control, final InputKind kind, final boolean down)
    {
        if (down) this.pressed.add (control); else this.pressed.remove (control);
        this.sequence++;
        return this.handle (new ControllerInputEvent (this.sequence, this.sequence, control, kind, down ? InputPhase.BEGIN : InputPhase.END, down ? 127 : 0));
    }

    private static ControllerInputEvent press (final String button) { return new ControllerInputEvent (1, 1, PushControlIds.button (button), InputKind.BUTTON, InputPhase.BEGIN, 127); }

    private List<CoreEffect> handle (final CoreEvent event) { return this.workspace.handle (event, this.snapshot ()).effects (); }

    private ControllerSnapshot snapshot ()
    {
        return new ControllerSnapshot (this.sequence, this.sequence, new PullCoreProvider ().descriptor ().requiredCapabilities (), ControllerBridgeSnapshot.empty (), ClipCatalogSnapshot.empty (), Map.of (), Map.of (), Optional.empty (), this.pressed, Set.of ());
    }

    private static CoreEffect say (final String text) { return new ShowHostNotificationEffect (text); }

    private static final class Page implements ControllerView
    {
        private static final ControlId MUTE = PushControlIds.button ("MUTE");
        private static final ControlId PLAY = PushControlIds.button ("PLAY");
        private final List<Shortcut> shortcuts = new ArrayList<> (List.of (
            on (MUTE_PLAY, "MUTE"), on (SELECT_PLAY, "SELECT"), on (DELETE_PLAY, "DELETE"), on (SHIFT_SELECT_PLAY, "SHIFT", "SELECT")));

        private static Shortcut on (final CoreEffect effect, final String... held)
        {
            return new Shortcut (java.util.Arrays.stream (held).map (PushControlIds::button).collect (java.util.stream.Collectors.toSet ()), InputKind.BUTTON, Set.of (PLAY), (button, snapshot) -> List.of (effect));
        }

        @Override public String id () { return "page"; }
        @Override public ViewProfile profile () { return ViewProfile.fixed ("default", Set.of (new SurfaceClaim (SurfaceArea.MUTE_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT), new SurfaceClaim (SurfaceArea.PLAY_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT), new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OBSERVE_INPUT)), Set.of ()); }
        @Override public List<Shortcut> shortcuts () { return this.shortcuts; }

        @Override
        public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
        {
            return event instanceof final ControllerInputEvent input && input.phase () == InputPhase.END ? List.of (input.controlId ().equals (MUTE) ? MUTE_TAP : PLAY_TAP) : List.of ();
        }

        @Override public ViewOutput render (final ControllerSnapshot snapshot) { return new ViewOutput (Map.of (), Map.of ()); }
    }
}
