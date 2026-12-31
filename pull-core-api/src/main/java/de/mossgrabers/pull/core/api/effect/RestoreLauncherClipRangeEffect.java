// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.effect;

/**
 * Give the clip with a temporary range its own loop and play range back. Nothing happens when no
 * clip has one.
 */
public record RestoreLauncherClipRangeEffect () implements CoreEffect
{
    // The shell knows the clip and its range
}
