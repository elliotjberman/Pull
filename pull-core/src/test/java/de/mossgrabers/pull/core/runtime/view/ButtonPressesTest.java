// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.runtime.PullCoreProvider;
import de.mossgrabers.pull.core.view.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** What a press does when Snapback lets it through late, driven through the production input router. */
class ButtonPressesTest
{
    private static final ControlId BUTTON = PushControlIds.button ("MASTERTRACK");

    @Test
    void pressesWaitingTogetherEachKeepTheirOwnMeaning ()
    {
        final Fixture f = new Fixture ();
        final var held = f.begin ();
        f.edge (InputPhase.LONG);
        f.edge (InputPhase.END);
        final var tapped = f.begin ();
        f.edge (InputPhase.END);
        assertEquals (List.of (), f.view.done, "nothing runs before Snapback lets it through");
        f.dispatch (held);
        assertEquals (List.of ("1 long", "1 release after long"), f.view.done);
        f.dispatch (tapped);
        assertEquals (List.of ("1 long", "1 release after long", "2 release"), f.view.done);
        f.dispatch (held);
        assertEquals (3, f.view.done.size (), "a finished press cannot run again");
    }

    @Test
    void anAdmittedPressActsOnEachLaterEdge ()
    {
        final Fixture f = new Fixture ();
        f.dispatch (f.begin ());
        f.edge (InputPhase.LONG);
        assertEquals (List.of ("1 long"), f.view.done);
        f.edge (InputPhase.END);
        f.edge (InputPhase.END);
        assertEquals (List.of ("1 long", "1 release after long"), f.view.done);
    }

    @Test
    void aCancelledPressNeverComesBack ()
    {
        final Fixture f = new Fixture ();
        final var waiting = f.begin ();
        f.edge (InputPhase.END);
        f.view.target = "second";
        f.tick ();
        f.view.target = "first";
        f.tick ();
        f.dispatch (waiting);
        assertEquals (List.of ("1 cancelled"), f.view.done);

        f.dispatch (f.begin ());
        f.view.target = "second";
        f.tick ();
        f.edge (InputPhase.LONG);
        f.edge (InputPhase.END);
        assertEquals (List.of ("1 cancelled", "2 cancelled"), f.view.done);
    }

    private static final class PressView implements ControllerView
    {
        private static final ControllerActionBinding BINDING = new ControllerActionBinding (BUTTON, InputKind.BUTTON, ControllerActionId.SWITCH_PARAMETER_CONTEXT, Set.of (ControllerStateScope.ACTIVE_PARAMETERS));
        private final ButtonPresses presses = new ButtonPresses ();
        private final List<String> done = new ArrayList<> ();
        private int count;
        private String target = "first";

        @Override public String id () { return "press"; }
        @Override public ViewProfile profile () { return ViewProfile.fixed ("default", Set.of (new SurfaceClaim (SurfaceArea.MASTER_BUTTON, SurfaceClaim.Kind.EXCLUSIVE_INPUT)), Set.of ()); }
        @Override public Set<ControllerActionBinding> actionBindings () { return Set.of (BINDING); }
        @Override public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot) { return new InputTarget.Context (control, "press", this.target); }
        @Override public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget previous, final ControllerSnapshot snapshot) { this.presses.cancel (control); return List.of (); }
        @Override public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot) { return this.presses.handle (event, snapshot); }

        @Override
        public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
        {
            final int number = ++this.count;
            return this.presses.begin (BUTTON, binding.intent (), new ButtonPresses.Press ()
            {
                @Override List<CoreEffect> onLong (final ControllerSnapshot edge) { return this.note ("long"); }
                @Override List<CoreEffect> onRelease (final ControllerSnapshot edge) { return this.note (this.longSeen () ? "release after long" : "release"); }
                @Override void onCancel () { PressView.this.done.add (number + " cancelled"); }
                private List<CoreEffect> note (final String what) { this.then (latest -> { PressView.this.done.add (number + " " + what); return List.of (); }); return List.of (); }
            });
        }
    }

    private static final class Fixture
    {
        private final PressView view = new PressView ();
        private final RoutedWorkspace workspace = new RoutedWorkspace (CompiledWorkspace.compile ("presses", List.of (this.view)));
        private long sequence;
        private Fixture () { this.workspace.start (this.snapshot ()); }
        private ControllerInputEvent input (final InputPhase phase) { this.sequence++; return new ControllerInputEvent (this.sequence, this.sequence, BUTTON, InputKind.BUTTON, phase, phase == InputPhase.END ? 0 : 127); }
        private ResolvedControllerAction begin () { return this.workspace.resolveAction (this.input (InputPhase.BEGIN), this.snapshot ()); }
        private void dispatch (final ResolvedControllerAction action) { this.workspace.dispatchAction (action, this.snapshot ()); }
        private void edge (final InputPhase phase) { this.workspace.handle (this.input (phase), this.snapshot ()); }
        private void tick () { this.sequence++; this.workspace.handle (new ControllerTickEvent (this.sequence, this.sequence), this.snapshot ()); }
        private ControllerSnapshot snapshot () { return new ControllerSnapshot (this.sequence, this.sequence, new PullCoreProvider ().descriptor ().requiredCapabilities (), ControllerBridgeSnapshot.empty (), ClipCatalogSnapshot.empty (), Map.of (), Map.of (), Optional.empty (), Set.of (), Set.of ()); }
    }
}
