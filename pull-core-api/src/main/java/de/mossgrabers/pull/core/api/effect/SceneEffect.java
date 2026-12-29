// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api.effect;

import java.util.Objects;

/**
 * One change to one scene in the visible Session window, named by its position and the number of
 * scenes at that time, for the reason given at {@link de.mossgrabers.pull.core.api.ClipLocation}.
 */
public record SceneEffect (int scene, int sceneCount, Action action) implements CoreEffect
{
    public SceneEffect
    {
        Objects.requireNonNull (action, "action");
        if (scene < 0 || sceneCount < 0)
            throw new IllegalArgumentException ("a scene change must name a scene");
    }

    public enum Action
    {
        LAUNCH,
        LAUNCH_ALTERNATIVE,
        /** Let go of a launched scene, in the way it was launched. Does nothing if it was not launched. */
        RELEASE,
        SELECT,
        REMOVE,
        DUPLICATE
    }
}
