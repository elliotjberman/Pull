// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.ableton.push.mode.track;

import de.mossgrabers.framework.controller.color.ColorEx;
import de.mossgrabers.framework.daw.resource.ChannelType;


/**
 * The sub-mode of this add-mode.
 *
 * @author Jürgen Moßgraber
 */
public enum AddMode
{
    /** Add an instrument track. */
    INSTRUMENT(ColorEx.YELLOW, ChannelType.INSTRUMENT),
    /** Add an audio track. */
    AUDIO(ColorEx.GREEN, ChannelType.AUDIO),
    /** Add an effect track. */
    EFFECT(ColorEx.BLUE, ChannelType.EFFECT),
    /** Add a device. */
    DEVICE(ColorEx.ORANGE, ChannelType.UNKNOWN);


    private final ColorEx     color;
    private final ChannelType channelType;


    /**
     * Constructor.
     *
     * @param color The color
     * @param channelType The type of the channel
     */
    private AddMode (final ColorEx color, final ChannelType channelType)
    {
        this.color = color;
        this.channelType = channelType;
    }


    /**
     * Get the color.
     *
     * @return The color
     */
    public ColorEx getColor ()
    {
        return this.color;
    }


    /**
     * Get the type of the channel to add.
     *
     * @return The channel type
     */
    public ChannelType getChannelType ()
    {
        return this.channelType;
    }
}
