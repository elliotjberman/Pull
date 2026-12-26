// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.api.output;

/**
 * Hardware-independent RGB color.
 *
 * @param red Red channel, 0 through 255
 * @param green Green channel, 0 through 255
 * @param blue Blue channel, 0 through 255
 */
public record RgbColor (int red, int green, int blue)
{
    /**
     * Validate channel values.
     */
    public RgbColor
    {
        validateChannel (red, "red");
        validateChannel (green, "green");
        validateChannel (blue, "blue");
    }


    /** Convert channels between 0 and 1, as Bitwig reports them; anything outside is clamped. */
    public static RgbColor ofNormalized (final double red, final double green, final double blue)
    {
        return new RgbColor (channel (red), channel (green), channel (blue));
    }


    private static int channel (final double value)
    {
        return Double.isFinite (value) ? (int) Math.round (255 * Math.max (0, Math.min (1, value))) : 0;
    }


    private static void validateChannel (final int value, final String name)
    {
        if (value < 0 || value > 255)
            throw new IllegalArgumentException (name + " must be between 0 and 255");
    }
}
