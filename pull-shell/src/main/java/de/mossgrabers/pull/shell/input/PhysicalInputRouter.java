// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.shell.input;

import de.mossgrabers.pull.core.api.ControllerActionIntent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Stable-shell router for a fixed physical-control canopy.
 * <p>
 * Edge ownership is sampled at BEGIN and retained through LONG and END. In particular, an
 * EXCLUSIVE press remains exclusive across a core reload or route-map change, so its release can
 * never leak into a stable command which did not receive the press. The active core generation is
 * captured with that ownership, so a gesture cannot complete against a core loaded after its
 * press. Declared companion motion retains its own BEGIN-time route and the same generation.
 * Motion is bounded to one
 * pending sample per registered control-and-kind pair: relative deltas are summed and absolute
 * values keep only their latest sample. Deferred stable edge commands are bounded separately and
 * preserve physical order until their semantic-action barrier releases.
 * </p>
 * <p>
 * This class is independent of Bitwig hardware classes. Its only core API value is the
 * parent-loaded semantic action envelope needed to preserve stable dispatch ordering. The
 * controller setup passes a button's complete stable dispatch or a continuous control's existing
 * command into {@link #route}; the router remains controller-thread confined.
 * </p>
 *
 * @param <C> Control key type
 */
public final class PhysicalInputRouter<C>
{
    private static final int MAX_DEFERRED_STABLE_DISPATCHES = 64;

    private final PhysicalControlRegistry<C> registry;
    private final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver;
    private final Consumer<? super PhysicalInputEvent<C>> eventSink;
    private final StableActionBarrier<? super C> stableDispatchBarrier;
    private final LongSupplier nanoTime;
    private final LongSupplier ownerGeneration;
    private final Map<PhysicalInputAddress<C>, GestureBinding> gestureBindings;
    private final Map<PhysicalInputAddress<C>, PhysicalInputEvent<C>> pendingMotion;
    private final Map<PhysicalInputAddress<C>, PhysicalInputAddress<C>> edgeMotionInputs;
    private final Map<PhysicalInputAddress<C>, MotionBinding> motionBindings;
    private final ArrayDeque<DeferredStableDispatch<C>> deferredStableDispatches = new ArrayDeque<> (MAX_DEFERRED_STABLE_DISPATCHES);
    private long nextSequence = 1;


    /**
     * Create a router using {@link System#nanoTime()} for sample timestamps.
     *
     * @param registry Fixed physical-control registry
     * @param routeResolver Current route-map adapter; null results are treated as NONE
     * @param eventSink Reloadable-consumer event adapter
     */
    public PhysicalInputRouter (final PhysicalControlRegistry<C> registry, final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver, final Consumer<? super PhysicalInputEvent<C>> eventSink)
    {
        this (registry, routeResolver, eventSink, (ignoredControl, ignoredKind, ignoredAction) -> false, System::nanoTime, () -> 0);
    }


    PhysicalInputRouter (final PhysicalControlRegistry<C> registry, final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver, final Consumer<? super PhysicalInputEvent<C>> eventSink, final LongSupplier nanoTime)
    {
        this (registry, routeResolver, eventSink, (ignoredControl, ignoredKind, ignoredAction) -> false, nanoTime, () -> 0);
    }


    /**
     * Create a router with explicit clocks for deterministic generation-fenced delivery.
     *
     * @param registry Fixed physical-control registry
     * @param routeResolver Current route-map adapter; null results are treated as NONE
     * @param eventSink Reloadable-consumer event adapter
     * @param nanoTime Monotonic timestamp supplier
     * @param ownerGeneration Current active reloadable-core generation
     */
    public PhysicalInputRouter (final PhysicalControlRegistry<C> registry, final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver, final Consumer<? super PhysicalInputEvent<C>> eventSink, final LongSupplier nanoTime, final LongSupplier ownerGeneration)
    {
        this (registry, routeResolver, eventSink, (ignoredControl, ignoredKind, ignoredAction) -> false, nanoTime, ownerGeneration);
    }


    /**
     * Create a router with a dedicated semantic-action barrier and explicit clocks.
     *
     * @param registry Fixed physical-control registry
     * @param routeResolver Current route-map adapter; null results are treated as NONE
     * @param eventSink Reloadable-consumer event adapter
     * @param stableDispatchBarrier True while one semantic edge action must wait
     * @param nanoTime Monotonic timestamp supplier
     * @param ownerGeneration Current active reloadable-core generation
     */
    public PhysicalInputRouter (final PhysicalControlRegistry<C> registry, final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver, final Consumer<? super PhysicalInputEvent<C>> eventSink, final StableActionBarrier<? super C> stableDispatchBarrier, final LongSupplier nanoTime, final LongSupplier ownerGeneration)
    {
        this (registry, routeResolver, eventSink, stableDispatchBarrier, nanoTime, ownerGeneration, Map.of ());
    }


    /**
     * Create a router with explicitly installed edge-to-motion relationships. Each declared
     * companion route and generation is frozen at its edge BEGIN until END. Motion without an
     * active related edge retains its existing per-sample routing behavior.
     *
     * @param edgeMotionInputs Bounded registered edge addresses and their companion motion address
     */
    public PhysicalInputRouter (final PhysicalControlRegistry<C> registry, final BiFunction<? super C, ? super InputKind, InputRoute> routeResolver, final Consumer<? super PhysicalInputEvent<C>> eventSink, final StableActionBarrier<? super C> stableDispatchBarrier, final LongSupplier nanoTime, final LongSupplier ownerGeneration, final Map<PhysicalInputAddress<C>, PhysicalInputAddress<C>> edgeMotionInputs)
    {
        this.registry = Objects.requireNonNull (registry, "registry");
        this.routeResolver = Objects.requireNonNull (routeResolver, "routeResolver");
        this.eventSink = Objects.requireNonNull (eventSink, "eventSink");
        this.stableDispatchBarrier = Objects.requireNonNull (stableDispatchBarrier, "stableDispatchBarrier");
        this.nanoTime = Objects.requireNonNull (nanoTime, "nanoTime");
        this.ownerGeneration = Objects.requireNonNull (ownerGeneration, "ownerGeneration");
        this.gestureBindings = new HashMap<> (registry.capacity ());
        this.pendingMotion = new HashMap<> (registry.capacity ());
        final Map<PhysicalInputAddress<C>, PhysicalInputAddress<C>> relations = new HashMap<> ();
        Objects.requireNonNull (edgeMotionInputs, "edgeMotionInputs").forEach ( (edge, motion) -> {
            if (!edge.kind ().isEdge () || motion.kind ().isEdge ())
                throw new IllegalArgumentException ("Companion input requires an edge and a motion address");
            final PhysicalInputAddress<C> registeredMotion = registry.require (motion.control (), motion.kind ());
            if (relations.containsValue (registeredMotion))
                throw new IllegalArgumentException ("Companion motion must have exactly one edge owner");
            relations.put (registry.require (edge.control (), edge.kind ()), registeredMotion);
        });
        this.edgeMotionInputs = Map.copyOf (relations);
        this.motionBindings = new HashMap<> (relations.size ());
    }


    /**
     * Route one physical sample and invoke the existing stable command according to current input
     * ownership. The stable callback runs exactly once for NONE and OBSERVE, and never for
     * EXCLUSIVE. Edge events are delivered immediately; motion is delivered by {@link #flush()}.
     *
     * @param control Registered control
     * @param kind Registered input kind
     * @param phase Input phase
     * @param value Raw or decoded value
     * @param stableCommand Existing stable controller command
     * @return The route applied to this sample
     */
    public InputRoute route (final C control, final InputKind kind, final InputPhase phase, final long value, final Runnable stableCommand)
    {
        return this.route (control, kind, phase, value, null, stableCommand);
    }


    /** Route one physical sample with a stable-owned semantic action resolved at BEGIN. */
    public InputRoute route (final C control, final InputKind kind, final InputPhase phase, final long value, final ControllerActionIntent stableAction, final Runnable stableCommand)
    {
        Objects.requireNonNull (phase, "phase");
        Objects.requireNonNull (stableCommand, "stableCommand");
        final PhysicalInputAddress<C> input = this.registry.require (control, kind);
        if (kind.isEdge () == (phase == InputPhase.CHANGE))
            throw new IllegalArgumentException ("phase " + phase + " is invalid for " + kind);
        if (!kind.isEdge () && stableAction != null)
            throw new IllegalArgumentException ("stable semantic actions require edge input");
        return kind.isEdge () ? this.routeEdge (input, phase, value, stableAction, stableCommand) : this.routeMotion (input, phase, value, stableCommand);
    }


    /**
     * Deliver every pending coalesced motion sample in physical sequence order. If a consumer
     * throws, the failed sample remains consumed while later samples remain pending for retry.
     */
    public void flush ()
    {
        final List<PhysicalInputEvent<C>> samples = new ArrayList<> (this.pendingMotion.values ());
        samples.sort (Comparator.comparingLong (PhysicalInputEvent::sequence));
        for (final PhysicalInputEvent<C> sample: samples)
        {
            final PhysicalInputAddress<C> input = this.registry.require (sample.control (), sample.kind ());
            if (this.pendingMotion.remove (input, sample))
                this.eventSink.accept (sample);
        }
    }


    /**
     * Deliver one control's pending motion, if any. This is useful before routing a related touch
     * edge whose ordering must follow the last encoder or ribbon value.
     *
     * @param control Registered control
     * @param kind Registered input kind
     */
    public void flush (final C control, final InputKind kind)
    {
        final PhysicalInputAddress<C> input = this.registry.require (control, kind);
        final PhysicalInputEvent<C> sample = this.pendingMotion.remove (input);
        if (sample != null)
            this.eventSink.accept (sample);
    }


    /**
     * Get the number of bounded motion entries awaiting delivery.
     *
     * @return Pending motion-control count
     */
    public int pendingMotionCount ()
    {
        return this.pendingMotion.size ();
    }


    /**
     * Get the number of currently leased edge gestures.
     *
     * @return Active gesture count
     */
    public int activeGestureCount ()
    {
        return this.gestureBindings.size ();
    }


    /**
     * Run deferred stable commands whose semantic action is no longer blocked. Global input
     * order is preserved: a still-deferred head blocks later commands.
     */
    public void releaseDeferredStableDispatches ()
    {
        while (!this.deferredStableDispatches.isEmpty ())
        {
            final DeferredStableDispatch<C> deferred = this.deferredStableDispatches.peekFirst ();
            if (this.stableDispatchBarrier.test (deferred.input ().control (), deferred.input ().kind (), deferred.stableAction ()))
                return;
            this.deferredStableDispatches.removeFirst ();
            deferred.stableCommand ().run ();
        }
    }


    /**
     * Get the number of stable commands waiting behind a core barrier.
     *
     * @return Deferred command count
     */
    public int deferredStableDispatchCount ()
    {
        return this.deferredStableDispatches.size ();
    }


    /**
     * Test whether no core-coupled gesture, coalesced motion, or deferred stable action crosses a
     * core generation boundary. A pure stable-only gesture does not fence core replacement.
     */
    public boolean isIdle ()
    {
        return this.gestureBindings.values ().stream ().noneMatch (GestureBinding::crossesCoreGeneration) && this.motionBindings.values ().stream ().noneMatch (binding -> binding.route () != InputRoute.NONE) && this.pendingMotion.isEmpty () && this.deferredStableDispatches.isEmpty ();
    }


    /** Test whether no active edge gesture matches a caller-defined lifecycle boundary. */
    public boolean gesturesIdle (final Predicate<? super PhysicalInputAddress<C>> boundary)
    {
        final Predicate<? super PhysicalInputAddress<C>> checked = Objects.requireNonNull (boundary, "boundary");
        return this.gestureBindings.keySet ().stream ().noneMatch (checked);
    }


    private PhysicalInputEvent<C> newEvent (final PhysicalInputAddress<C> input, final InputPhase phase, final long value, final long generation, final ControllerActionIntent stableAction)
    {
        if (this.nextSequence == Long.MAX_VALUE)
            throw new IllegalStateException ("Physical input sequence exhausted");
        return new PhysicalInputEvent<> (this.nextSequence++, this.nanoTime.getAsLong (), generation, input.control (), input.kind (), phase, value, Optional.ofNullable (stableAction));
    }


    private InputRoute routeEdge (final PhysicalInputAddress<C> input, final InputPhase phase, final long value, final ControllerActionIntent stableAction, final Runnable stableCommand)
    {
        final PhysicalInputAddress<C> relatedMotion = this.edgeMotionInputs.get (input);
        try
        {
            if (relatedMotion != null && (phase == InputPhase.BEGIN || phase == InputPhase.END))
                this.flush (relatedMotion.control (), relatedMotion.kind ());
            final GestureBinding binding;
            if (phase == InputPhase.BEGIN)
            {
                final GestureBinding existing = this.gestureBindings.get (input);
                if (existing == null)
                {
                    final InputRoute route = this.resolveRoute (input);
                    // An exclusive route suppresses the stable command, so its action never happens.
                    final ControllerActionIntent routedStableAction = route == InputRoute.EXCLUSIVE ? null : stableAction;
                    final StableDispatch stableDispatch = route == InputRoute.EXCLUSIVE ? StableDispatch.SUPPRESS :
                        this.stableDispatchBarrier.test (input.control (), input.kind (), routedStableAction) ? StableDispatch.DEFER : StableDispatch.RUN;
                    binding = new GestureBinding (route, this.ownerGeneration.getAsLong (), routedStableAction, stableDispatch);
                    this.gestureBindings.put (input, binding);
                    if (relatedMotion != null)
                        this.motionBindings.put (relatedMotion, new MotionBinding (this.resolveRoute (relatedMotion), binding.generation ()));
                }
                else
                    binding = existing;
            }
            else
                binding = this.gestureBindings.getOrDefault (input, GestureBinding.NONE);

            final PhysicalInputEvent<C> event = this.newEvent (input, phase, value, binding.generation (), null);
            this.deliverEdge (binding, event, stableCommand);
            return binding.route ();
        }
        finally
        {
            if (phase == InputPhase.END)
            {
                this.gestureBindings.remove (input);
                if (relatedMotion != null)
                    this.motionBindings.remove (relatedMotion);
            }
        }
    }


    private InputRoute routeMotion (final PhysicalInputAddress<C> input, final InputPhase phase, final long value, final Runnable stableCommand)
    {
        final MotionBinding binding = this.motionBindings.get (input);
        final InputRoute route = binding == null ? this.resolveRoute (input) : binding.route ();
        if (route != InputRoute.EXCLUSIVE)
            stableCommand.run ();
        if (route != InputRoute.NONE)
            this.coalesce (input, this.newEvent (input, phase, value, binding == null ? this.ownerGeneration.getAsLong () : binding.generation (), null));
        return route;
    }


    private void deliverEdge (final GestureBinding binding, final PhysicalInputEvent<C> event, final Runnable stableCommand)
    {
        switch (binding.stableDispatch ())
        {
            case RUN -> stableCommand.run ();
            case DEFER -> this.deferStableDispatch (new PhysicalInputAddress<> (event.control (), event.kind ()), binding.stableAction (), stableCommand);
            case SUPPRESS -> {
                // EXCLUSIVE ownership freezes suppression before any stable barrier is consulted.
            }
        }
        if (binding.route () != InputRoute.NONE)
            this.eventSink.accept (event);
        // The action comes in addition to a watched press, never instead: the core must know which button is held.
        if (event.phase () == InputPhase.BEGIN && binding.stableAction () != null)
            this.eventSink.accept (this.newEvent (new PhysicalInputAddress<> (event.control (), event.kind ()), event.phase (), event.value (), binding.generation (), binding.stableAction ()));
    }


    private void deferStableDispatch (final PhysicalInputAddress<C> input, final ControllerActionIntent stableAction, final Runnable stableCommand)
    {
        if (this.deferredStableDispatches.size () >= MAX_DEFERRED_STABLE_DISPATCHES)
            throw new IllegalStateException ("Deferred stable input capacity exhausted");
        this.deferredStableDispatches.addLast (new DeferredStableDispatch<> (input, stableAction, stableCommand));
        this.releaseDeferredStableDispatches ();
    }


    private void coalesce (final PhysicalInputAddress<C> input, final PhysicalInputEvent<C> event)
    {
        if (event.kind ().sumsRelativeValues ())
        {
            if (event.value () == 0) return;
            PhysicalInputEvent<C> previous = this.pendingMotion.get (input);
            if (previous != null && previous.ownerGeneration () != event.ownerGeneration ()) previous = null;
            if (previous != null && previous.relativeSamples ().size () == de.mossgrabers.pull.core.api.event.ControllerInputEvent.RELATIVE_SAMPLE_CAPACITY)
            {
                // Publish the older bounded batch before accepting another callback.
                this.flush (input.control (), input.kind ());
                previous = null;
            }
            final java.util.List<Long> samples = new java.util.ArrayList<> (previous == null ? java.util.List.of () : previous.relativeSamples ());
            samples.add (event.value ());
            this.pendingMotion.put (input, event.withRelativeSamples (previous == null ? event.value () : Math.addExact (previous.value (), event.value ()), samples));
            return;
        }
        if (event.kind ().keepsLatestValue ())
        {
            this.pendingMotion.put (input, event);
            return;
        }
        throw new IllegalStateException ("No coalescing policy for " + event.kind ());
    }


    private InputRoute resolveRoute (final PhysicalInputAddress<C> input)
    {
        final InputRoute route = this.routeResolver.apply (input.control (), input.kind ());
        return route == null ? InputRoute.NONE : route;
    }


    private record GestureBinding (InputRoute route, long generation, ControllerActionIntent stableAction, StableDispatch stableDispatch)
    {
        private static final GestureBinding NONE = new GestureBinding (InputRoute.NONE, 0, null, StableDispatch.RUN);


        private GestureBinding
        {
            Objects.requireNonNull (route, "route");
            Objects.requireNonNull (stableDispatch, "stableDispatch");
            if (generation < 0)
                throw new IllegalArgumentException ("generation must not be negative");
        }


        private boolean crossesCoreGeneration ()
        {
            return this.route != InputRoute.NONE || this.stableAction != null || this.stableDispatch == StableDispatch.DEFER;
        }
    }


    private record MotionBinding (InputRoute route, long generation)
    {
    }


    private enum StableDispatch
    {
        RUN,
        DEFER,
        SUPPRESS
    }


    private record DeferredStableDispatch<C> (PhysicalInputAddress<C> input, ControllerActionIntent stableAction, Runnable stableCommand)
    {
        private DeferredStableDispatch
        {
            Objects.requireNonNull (input, "input");
            Objects.requireNonNull (stableCommand, "stableCommand");
        }
    }


    /** Decide whether one resolved action must wait behind the current transaction. */
    @FunctionalInterface
    public interface StableActionBarrier<C>
    {
        boolean test (C control, InputKind kind, ControllerActionIntent stableAction);
    }
}
