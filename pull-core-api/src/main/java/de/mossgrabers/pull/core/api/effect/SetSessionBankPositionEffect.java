// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

/** Absolute position for the visible Session window. Minus one leaves that axis unchanged. */
public record SetSessionBankPositionEffect (long generation, int trackPosition, int scenePosition) implements CoreEffect
{
    public SetSessionBankPositionEffect
    {
        if (generation < 0 || trackPosition < -1 || scenePosition < -1 || trackPosition == -1 && scenePosition == -1)
            throw new IllegalArgumentException ("Invalid Session bank position");
    }
}
