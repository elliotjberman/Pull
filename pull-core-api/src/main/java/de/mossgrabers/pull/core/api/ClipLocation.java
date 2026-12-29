// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.api;

import java.util.Objects;

/**
 * One launcher slot: the permanent channel ID of its track and the position of its scene.
 *
 * <p>Bitwig gives scenes no ID, and adding or removing one moves the scenes after it. The position
 * therefore only counts while the project still has the number of scenes it was read with. Moving a
 * scene to another place cannot be noticed this way.</p>
 */
public record ClipLocation (String channelId, int scene, int sceneCount)
{
    public ClipLocation
    {
        if (Objects.requireNonNull (channelId, "channelId").isBlank () || scene < 0 || sceneCount < 0)
            throw new IllegalArgumentException ("a clip location needs a track and a scene");
    }
}
