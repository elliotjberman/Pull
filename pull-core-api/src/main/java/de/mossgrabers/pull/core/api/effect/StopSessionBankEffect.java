// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

/** Stop every track in the visible Session window without waiting for the launch quantization. */
public record StopSessionBankEffect (long generation) implements CoreEffect
{
    public StopSessionBankEffect
    {
        if (generation < 0)
            throw new IllegalArgumentException ("generation must not be negative");
    }
}
