// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.view;

import de.mossgrabers.pull.core.api.*;
import de.mossgrabers.pull.core.api.effect.*;
import de.mossgrabers.pull.core.api.event.*;
import de.mossgrabers.pull.core.ui.page.*;
import de.mossgrabers.pull.core.view.*;
import java.util.*;
import java.util.stream.IntStream;


/** Scale, root and chromatic choices. Held Shift shows the pad layouts instead. */
public final class ScalesPageView implements ControllerView
{
    /** Encoder counts per scale, so a list of names does not race past. */
    private static final double COUNTS_PER_SCALE = 8;
    private static final ControlId SHIFT = PushControlIds.button ("SHIFT");
    private static final ControlId SCALE_KNOB = PushControlIds.continuous ("KNOB1");
    private static final List<ControlId> LOWER = IntStream.rangeClosed (1, 8).mapToObj (i -> PushControlIds.button ("ROW1_" + i)).toList ();
    private static final List<ControlId> UPPER = IntStream.rangeClosed (1, 8).mapToObj (i -> PushControlIds.button ("ROW2_" + i)).toList ();
    private static final ViewProfile PROFILE = ViewProfile.fixed ("full-page", Set.of (
        new SurfaceClaim (SurfaceArea.SHIFT_MODIFIER, SurfaceClaim.Kind.OBSERVE_INPUT),
        new SurfaceClaim (SurfaceArea.ENCODERS, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.EXCLUSIVE_INPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_UPPER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.SOFT_KEYS_LOWER, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_PARAMETERS, SurfaceClaim.Kind.OUTPUT),
        new SurfaceClaim (SurfaceArea.DISPLAY_BOTTOM_STRIP, SurfaceClaim.Kind.OUTPUT)), Set.of ());
    private static final Set<ControllerActionBinding> ACTIONS = java.util.stream.Stream.concat (LOWER.stream (), UPPER.stream ())
        .map (button -> new ControllerActionBinding (button, InputKind.BUTTON, ControllerActionId.SET_CONTROLLER_PREFERENCE, Set.of (ControllerStateScope.CONTROLLER_SETTINGS)))
        .collect (java.util.stream.Collectors.toUnmodifiableSet ());
    private final PageNavigation navigation;
    private final ButtonPresses presses = new ButtonPresses ();
    private final ControllerIntegerSetting scale;
    private final ControllerIntegerSetting root;
    private final ControllerIntegerSetting layout;
    private final AuthoritativeBooleanToggle<String> chromatic = new AuthoritativeBooleanToggle<> ();
    private double turned;

    public ScalesPageView (final PageNavigation navigation)
    {
        this.navigation = Objects.requireNonNull (navigation, "navigation");
        this.scale = new ControllerIntegerSetting (SetControllerIntegerSettingEffect.Setting.SCALE, navigation);
        this.root = new ControllerIntegerSetting (SetControllerIntegerSettingEffect.Setting.SCALE_ROOT, navigation);
        this.layout = new ControllerIntegerSetting (SetControllerIntegerSettingEffect.Setting.SCALE_LAYOUT, navigation);
    }

    @Override public String id () { return "scales-page"; }
    @Override public ViewProfile profile () { return PROFILE; }
    @Override public Set<ControllerActionBinding> actionBindings () { return ACTIONS; }
    @Override public Set<BridgeSubscription> bridgeSubscriptions () { return Set.of (BridgeSubscription.CONTROLLER_SETTINGS); }
    @Override public CoreExecutionRequirements executionRequirements () { return new CoreExecutionRequirements (this.scale.pending () || this.root.pending () || this.layout.pending () || this.chromatic.pending ()); }
    @Override public void deactivate () { this.presses.clear (); this.clearSettings (); }

    @Override
    public InputTarget inputTarget (final ControlId control, final InputKind kind, final ControllerSnapshot snapshot)
    {
        return SHIFT.equals (control) || observed (snapshot).available () ? ControllerView.super.inputTarget (control, kind, snapshot) : null;
    }

    @Override
    public List<CoreEffect> cancel (final ControlId control, final InputKind kind, final InputTarget target, final ControllerSnapshot snapshot)
    {
        if (kind == InputKind.BUTTON) this.presses.cancel (control);
        return List.of ();
    }

    /** What a press means is fixed as it begins, so letting go of Shift first cannot change it. */
    @Override
    public ResolvedControllerAction resolveAction (final ControllerActionBinding binding, final ControllerInputEvent input, final ControllerSnapshot snapshot)
    {
        final PageNavigation.Origin origin = this.navigation.origin ();
        final int lower = LOWER.indexOf (input.controlId ());
        final int upper = UPPER.indexOf (input.controlId ());
        final boolean layouts = snapshot.pressedControls ().contains (SHIFT);
        return this.presses.begin (input.controlId (), binding.intent (), ButtonPresses.Press.onRelease (latest -> {
            if (!this.navigation.matches (origin) || !observed (latest).available ()) return List.of ();
            return layouts ? this.chooseLayout (lower, latest) : this.chooseScale (lower, upper, latest);
        }));
    }

    @Override
    public List<CoreEffect> handle (final CoreEvent event, final ControllerSnapshot snapshot)
    {
        final ScaleSettingsSnapshot observed = observed (snapshot);
        final List<CoreEffect> effects = new ArrayList<> ();
        if (observed.available ())
        {
            effects.addAll (this.scale.observe (snapshot, observed.scale ()));
            effects.addAll (this.root.observe (snapshot, observed.root ()));
            effects.addAll (this.layout.observe (snapshot, observed.layout ()));
            effects.addAll (this.updateChromatic (snapshot, false));
        }
        else this.clearSettings ();
        if (observed.available () && event instanceof final ControllerInputEvent input && SCALE_KNOB.equals (input.controlId ()) && input.kind () == InputKind.RELATIVE && !snapshot.pressedControls ().contains (SHIFT))
        {
            this.turned = this.turned * input.value () < 0 ? input.value () : this.turned + input.value ();
            final int steps = (int) (this.turned / COUNTS_PER_SCALE);
            this.turned -= steps * COUNTS_PER_SCALE;
            effects.addAll (this.stepScale (steps, snapshot));
        }
        effects.addAll (this.presses.handle (event, snapshot));
        return List.copyOf (effects);
    }

    private List<CoreEffect> chooseScale (final int lower, final int upper, final ControllerSnapshot snapshot)
    {
        if (lower == 0) return this.stepScale (1, snapshot);
        if (upper == 0) return this.stepScale (-1, snapshot);
        if (upper == 7) return this.updateChromatic (snapshot, true);
        return lower == 7 ? List.of () : this.root.request (snapshot, observed (snapshot).root (), lower > 0 ? lower - 1 : upper + 5);
    }

    private List<CoreEffect> chooseLayout (final int lower, final ControllerSnapshot snapshot)
    {
        final int observed = observed (snapshot).layout ();
        final int intended = this.layout.intended (observed);
        if (lower == 7) return this.layout.request (snapshot, observed, intended ^ 1);
        return lower >= 0 && lower < 6 ? this.layout.request (snapshot, observed, lower * 2 + intended % 2) : List.of ();
    }

    private List<CoreEffect> stepScale (final int steps, final ControllerSnapshot snapshot)
    {
        final ScaleSettingsSnapshot observed = observed (snapshot);
        return this.scale.request (snapshot, observed.scale (), Math.max (0, Math.min (observed.scales ().size () - 1, this.scale.intended (observed.scale ()) + steps)));
    }

    private List<CoreEffect> updateChromatic (final ControllerSnapshot snapshot, final boolean pressed)
    {
        return this.chromatic.update ("scales", observed (snapshot).chromatic (), snapshot.monotonicTimeNanos (), pressed,
            (ignored, enabled) -> new SetControllerBooleanSettingEffect (SetControllerBooleanSettingEffect.Setting.SCALE_CHROMATIC, enabled.booleanValue ()));
    }

    private void clearSettings ()
    {
        this.scale.clear ();
        this.root.clear ();
        this.layout.clear ();
        this.chromatic.clear ();
        this.turned = 0;
    }

    private static ScaleSettingsSnapshot observed (final ControllerSnapshot snapshot) { return snapshot.bridge ().controllerSettings ().scales (); }

    @Override
    public ViewOutput render (final ControllerSnapshot snapshot)
    {
        final ScaleSettingsSnapshot state = observed (snapshot);
        final PageVisuals visuals = snapshot.pressedControls ().contains (SHIFT) ?
            ScaleLayoutPageRenderer.render (new ScaleLayoutPagePresentation (IntStream.range (0, state.layouts ().size ()).filter (index -> index % 2 == 0).mapToObj (index -> state.layouts ().get (index).replace (" ^", "")).toList (), state.layout () / 2, state.layout () % 2 != 0)) :
            ScalesPageRenderer.render (new ScalesPagePresentation (state.available (), state.scales (), state.scale (), state.roots (), state.root (), state.chromatic (), state.range ()));
        return new ViewOutput (visuals.lights (), Map.of (), visuals.display ());
    }
}
