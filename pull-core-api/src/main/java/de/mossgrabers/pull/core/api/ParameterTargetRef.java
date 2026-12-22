// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api;

import java.util.Objects;


/**
 * Opaque identity of one stable parameter actuator. A live target's identity is never reused.
 *
 * @param kind Stable target kind
 * @param identity Opaque identity within the target kind
 */
public record ParameterTargetRef (ParameterTargetKind kind, String identity)
{
    /**
     * Validate the target reference.
     */
    public ParameterTargetRef
    {
        kind = Objects.requireNonNull (kind, "kind");
        identity = Objects.requireNonNull (identity, "identity").strip ();
        if (identity.isEmpty ())
            throw new IllegalArgumentException ("parameter target identity must not be blank");
    }
}
