// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2017-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.framework.controller.color;

/**
 * Some helper constants for Color.
 *
 * @author Jürgen Moßgraber
 */
public class ColorEx
{
    /** Color black. */
    public static final ColorEx BLACK         = ColorEx.fromRGB (0, 0, 0);
    /** Color white. */
    public static final ColorEx WHITE         = ColorEx.fromRGB (255, 255, 255);
    /** Color light gray. */
    public static final ColorEx LIGHT_GRAY    = ColorEx.fromRGB (182, 182, 182);
    /** Color gray. */
    public static final ColorEx GRAY          = ColorEx.fromRGB (128, 128, 128);
    /** Color dark gray. */
    public static final ColorEx DARK_GRAY     = ColorEx.fromRGB (89, 89, 89);
    /** Color red. */
    public static final ColorEx RED           = ColorEx.fromRGB (255, 0, 0);
    /** Color green. */
    public static final ColorEx GREEN         = ColorEx.fromRGB (0, 255, 0);
    /** Color blue. */
    public static final ColorEx BLUE          = ColorEx.fromRGB (0, 0, 255);
    /** Color yellow. */
    public static final ColorEx YELLOW        = ColorEx.fromRGB (255, 255, 0);
    /** Color orange. */
    public static final ColorEx ORANGE        = ColorEx.fromRGB (255, 80, 0);
    /** Color dark orange. */
    public static final ColorEx DARK_ORANGE   = ColorEx.fromRGB (128, 65, 0);

    private static final double FACTOR        = 0.7;
    private static final double FACTOR2       = 0.4;

    private final double        redValue;
    private final double        greenValue;
    private final double        blueValue;


    /**
     * Constructor.
     *
     * @param red The red component (0..1)
     * @param green The green component (0..1)
     * @param blue The blue component (0..1)
     */
    public ColorEx (final double red, final double green, final double blue)
    {
        this.redValue = red;
        this.greenValue = green;
        this.blueValue = blue;
    }


    /**
     * Create a new color instance from 255 integers.
     *
     * @param red The red component
     * @param green The green component
     * @param blue The blue component
     * @return The new color
     */
    public static ColorEx fromRGB (final int red, final int green, final int blue)
    {
        return new ColorEx (red / 255.0, green / 255.0, blue / 255.0);
    }


    /**
     * Convert the internal color state to 3 integer RGB values.
     *
     * @return The 3 int (0-255) values
     */
    public int [] toIntRGB255 ()
    {
        return new int []
        {
            (int) Math.round (this.redValue * 255.0),
            (int) Math.round (this.greenValue * 255.0),
            (int) Math.round (this.blueValue * 255.0)
        };
    }


    /**
     * Convert the internal color state to 3 double RGB values.
     *
     * @return The 3 integer (0-1) values
     */
    public double [] toDoubleRGB ()
    {
        return new double []
        {
            this.redValue,
            this.greenValue,
            this.blueValue
        };
    }


    /**
     * Calculates a darker version of the given color.
     *
     * @param color A color
     * @return The darker version
     */
    public static ColorEx darker (final ColorEx color)
    {
        return new ColorEx (Math.max (color.getRed () * FACTOR, 0), Math.max (color.getGreen () * FACTOR, 0), Math.max (color.getBlue () * FACTOR, 0));
    }


    /**
     * Calculates a even more darker version of the given color.
     *
     * @param color A color
     * @return The even more darker version
     */
    public static ColorEx evenDarker (final ColorEx color)
    {
        return new ColorEx (Math.max (color.getRed () * FACTOR2, 0), Math.max (color.getGreen () * FACTOR2, 0), Math.max (color.getBlue () * FACTOR2, 0));
    }


    /**
     * Calculate the difference between colors. See https://www.compuphase.com/cmetric.htm
     *
     * @param color1 The first color
     * @param color2 The second color
     * @param useColorMetric If true uses color metrics to calculate the distance, see
     *            https://www.compuphase.com/cmetric.htm
     * @return The distance
     */
    public static double calcDistance (final ColorEx color1, final ColorEx color2, final boolean useColorMetric)
    {
        return calcDistance (color1.toDoubleRGB (), color2.toDoubleRGB (), useColorMetric);
    }


    /**
     * Calculate the difference between colors. See https://www.compuphase.com/cmetric.htm
     *
     * @param color1 The first color
     * @param color2 The second color
     * @param useColorMetric If true uses color metrics to calculate the distance, see
     *            https://www.compuphase.com/cmetric.htm
     * @return The distance
     */
    public static double calcDistance (final double [] color1, final double [] color2, final boolean useColorMetric)
    {
        final double deltaR = color1[0] - color2[0];
        final double deltaG = color1[1] - color2[1];
        final double deltaB = color1[2] - color2[2];

        if (useColorMetric)
        {
            final double rmean = (color1[0] + color2[0]) / 2.0;
            return Math.sqrt ((2.0 + rmean) * deltaR * deltaR + 4.0 * deltaG * deltaG + (2.99609375 - rmean) * deltaB * deltaB);
        }

        return Math.abs (deltaR) + Math.abs (deltaG) + Math.abs (deltaB);
    }


    /**
     * Calculates if the color white or black has a higher contrast to the given color.
     *
     * @param c A color
     * @return Black or white, depending on which one has the higher contrast
     */
    public static ColorEx calcContrastColor (final ColorEx c)
    {
        // The formula is based on the W3C Accessibility Guidelines - https://www.w3.org/TR/WCAG20/
        final double l = 0.2126 * c.getRed () + 0.7152 * c.getGreen () + 0.0722 * c.getBlue ();
        return l > 0.179 ? ColorEx.BLACK : ColorEx.WHITE;
    }


    /**
     * Get the red component.
     *
     * @return The red component
     */
    public double getRed ()
    {
        return this.redValue;
    }


    /**
     * Get the green component.
     *
     * @return The green component
     */
    public double getGreen ()
    {
        return this.greenValue;
    }


    /**
     * Get the blue component.
     *
     * @return The blue component
     */
    public double getBlue ()
    {
        return this.blueValue;
    }


    /** {@inheritDoc} */
    @Override
    public int hashCode ()
    {
        final int prime = 31;
        int result = 1;
        long temp;
        temp = Double.doubleToLongBits (this.blueValue);
        result = prime * result + (int) (temp ^ temp >>> 32);
        temp = Double.doubleToLongBits (this.greenValue);
        result = prime * result + (int) (temp ^ temp >>> 32);
        temp = Double.doubleToLongBits (this.redValue);
        result = prime * result + (int) (temp ^ temp >>> 32);
        return result;
    }


    /** {@inheritDoc} */
    @Override
    public boolean equals (final Object obj)
    {
        if (this == obj)
            return true;
        if (obj == null || this.getClass () != obj.getClass ())
            return false;
        final ColorEx other = (ColorEx) obj;
        if (Double.doubleToLongBits (this.blueValue) != Double.doubleToLongBits (other.blueValue) || Double.doubleToLongBits (this.greenValue) != Double.doubleToLongBits (other.greenValue))
            return false;
        return Double.doubleToLongBits (this.redValue) == Double.doubleToLongBits (other.redValue);
    }
}
