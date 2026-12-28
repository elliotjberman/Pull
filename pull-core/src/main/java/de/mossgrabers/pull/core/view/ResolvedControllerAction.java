// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.view;

import de.mossgrabers.pull.core.api.ControllerActionIntent;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.effect.CoreEffect;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;


/**
 * One active-workspace semantic action and its owning view.
 */
public final class ResolvedControllerAction
{
    private final ControllerActionIntent intent;
    private final Function<ControllerSnapshot, List<CoreEffect>> dispatch;
    private final Supplier<List<CoreEffect>> cancellation;


    private ResolvedControllerAction (final ControllerActionIntent intent, final Function<ControllerSnapshot, List<CoreEffect>> dispatch)
    {
        this (intent, dispatch, List::of);
    }


    private ResolvedControllerAction (final ControllerActionIntent intent, final Function<ControllerSnapshot, List<CoreEffect>> dispatch, final Supplier<List<CoreEffect>> cancellation)
    {
        this.intent = Objects.requireNonNull (intent, "intent");
        this.dispatch = Objects.requireNonNull (dispatch, "dispatch");
        this.cancellation = Objects.requireNonNull (cancellation, "cancellation");
    }


    /** Create an action whose behavior is fully captured when it is resolved. */
    public static ResolvedControllerAction of (final ControllerActionIntent intent, final Supplier<List<CoreEffect>> dispatch)
    {
        Objects.requireNonNull (dispatch, "dispatch");
        return new ResolvedControllerAction (intent, latest -> dispatch.get ());
    }


    /** Create an action that reads the host state current when it is dispatched. */
    public static ResolvedControllerAction ofLatest (final ControllerActionIntent intent, final Function<ControllerSnapshot, List<CoreEffect>> dispatch)
    {
        return new ResolvedControllerAction (intent, dispatch);
    }


    /** Create a stable-owned action whose behavior executes outside the core. */
    public static ResolvedControllerAction stable (final ControllerActionIntent intent)
    {
        return new ResolvedControllerAction (intent, latest -> List.of ());
    }


    /** Get the immutable semantic intent. */
    public ControllerActionIntent intent ()
    {
        return this.intent;
    }


    /** Cleanup of this exact deferred intent, even if its physical press has already ended. */
    public ResolvedControllerAction onCancellation (final Supplier<List<CoreEffect>> cleanup)
    {
        return new ResolvedControllerAction (this.intent, this.dispatch, cleanup);
    }


    /** Called once by the routing owner; never resolve a new gesture here. */
    List<CoreEffect> cancel ()
    {
        return List.copyOf (Objects.requireNonNull (this.cancellation.get (), "cancelled action effects"));
    }


    /** Execute behavior captured when the action was resolved. */
    List<CoreEffect> dispatch (final ControllerSnapshot latest)
    {
        return List.copyOf (Objects.requireNonNull (this.dispatch.apply (latest), "resolved action effects"));
    }
}
