// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.DisplayTextAlignment;
import de.mossgrabers.pull.core.api.output.DisplayTextFit;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.ui.component.AutomationDot;
import de.mossgrabers.pull.core.ui.component.ParameterValue;
import de.mossgrabers.pull.core.ui.component.RingMeter;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import de.mossgrabers.pull.core.ui.component.FaderMarker;
import de.mossgrabers.pull.core.ui.component.BipolarSlider;

import static de.mossgrabers.pull.core.ui.page.MixerControlStyle.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


/** Draws the knobs, pan sliders and volume faders of every page which shows parameters. */
public final class MixerDisplayScene
{
    private static final Pattern VALUE_UNIT_PATTERN = Pattern.compile ("^(.+?)(?:\\s*)(%|dB|kHz|Hz|ms|sec|s|st|ct|BPM|x|L|R)$");
    private static final Pattern PAN_VALUE = Pattern.compile ("[-+]?\\d+(?:[.,]\\d+)?");


    private MixerDisplayScene ()
    {
        // Utility class.
    }


    /** Append one control to a page. */
    public static void append (final List<DisplayCommand> commands, final MixerControl control)
    {
        final double left = control.column () * COLUMN_WIDTH;
        final boolean active = control.enabled ();
        final RgbColor textColor = active ? WHITE : DIM_WHITE;
        final RgbColor accent = active ? control.color () : dimToGray (control.color ());
        final double value = control.modulatedValue () == -1 ? control.value () : control.modulatedValue ();
        switch (control.kind ())
        {
            case VOLUME -> {
                drawLabelAt (commands, left, "Volume", textColor);
                drawValueAt (commands, left, control.displayedValue (), false, textColor);
                drawMeter (commands, left + CONTENT_LEFT, control.meter ().left (), active);
                drawMeter (commands, left + CONTENT_LEFT + METER_WIDTH + METER_GAP, control.meter ().right (), active);
                FaderMarker.append (commands, left + FADER_RAIL_LEFT, FADER_TOP, value, accent, VOLUME_FADER);
                AutomationDot.onFader (commands, left + FADER_RAIL_LEFT, FADER_TOP, VOLUME_FADER, control.automation ());
            }
            case PAN -> {
                drawLabelAt (commands, left, "Pan", textColor);
                drawValueAt (commands, left, formatPan (control.displayedValue (), value), true, textColor);
                BipolarSlider.append (commands, left + CONTENT_LEFT, CONTROL_CENTER_Y, value, accent, active ? DARKER_GRAY : dimToGray (DARKER_GRAY), PAN_SLIDER);
                AutomationDot.onSlider (commands, left + CONTENT_LEFT, CONTROL_CENTER_Y, PAN_SLIDER, control.automation ());
            }
            case KNOB -> {
                final double center = left + CONTENT_LEFT + KNOB_RING.radius ();
                drawLabelAt (commands, left, control.label (), textColor);
                drawValueAt (commands, left, control.displayedValue (), true, textColor);
                RingMeter.append (commands, center, CONTROL_CENTER_Y, value, active ? DARKER_GRAY : dimToGray (DARKER_GRAY), accent, KNOB_RING);
                AutomationDot.onCurve (commands, center, CONTROL_CENTER_Y, KNOB_RING.radius () + KNOB_RING.dotRadius (), control.automation ());
            }
        }
    }


    private static void drawLabelAt (final List<DisplayCommand> commands, final double left, final String text, final RgbColor color)
    {
        if (text == null || text.isBlank ())
            return;
        commands.add (new DisplayCommand.TextBox (text.trim (), left + CONTENT_LEFT, LABEL_TOP, COLUMN_WIDTH - 2 * CONTENT_LEFT, LABEL_HEIGHT, DisplayTextAlignment.LEFT, color, LABEL_FONT_SIZE, LABEL_MIN_FONT_SIZE, DisplayTextFit.SHRINK_ELLIPSIS));
    }


    private static void drawValueAt (final List<DisplayCommand> commands, final double left, final String text, final boolean large, final RgbColor color)
    {
        if (text == null || text.isBlank ())
            return;
        final Matcher matcher = VALUE_UNIT_PATTERN.matcher (text.trim ());
        final ParameterValue.Content value = matcher.matches () ? new ParameterValue.Content (normalizePositiveSign (matcher.group (1)), matcher.group (2)) : new ParameterValue.Content (normalizePositiveSign (text), "");
        ParameterValue.append (commands, value, left + CONTENT_LEFT, large ? PAN_VALUE_TOP : VALUE_TOP, color, large ? LARGE_VALUE : VALUE);
    }


    private static String normalizePositiveSign (final String text)
    {
        final String value = text.trim ();
        if (value.length () < 2 || value.charAt (0) != '+')
            return value;
        final char firstValueCharacter = value.charAt (1);
        final String unsigned = value.substring (1);
        if (Character.isDigit (firstValueCharacter) || firstValueCharacter == '.' || firstValueCharacter == ',' || "Inf".equalsIgnoreCase (unsigned) || "Infinity".equalsIgnoreCase (unsigned))
            return value.substring (1);
        return value;
    }


    private static void drawMeter (final List<DisplayCommand> commands, final double left, final VerticalMeter.Reading reading, final boolean active)
    {
        final RgbColor background = active ? DARKER_GRAY : dimToGray (DARKER_GRAY);
        final List<VerticalMeter.Band> bands = List.of (
            new VerticalMeter.Band (0, METER_ORANGE_START, active ? GREEN : dimToGray (GREEN)),
            new VerticalMeter.Band (METER_ORANGE_START, METER_RED_START, active ? ORANGE : dimToGray (ORANGE)),
            new VerticalMeter.Band (METER_RED_START, 1, active ? RED : dimToGray (RED)));
        VerticalMeter.append (commands, left, FADER_TOP, reading, background, bands, LEVEL_METER);
    }


    private static String formatPan (final String displayedValue, final double normalized)
    {
        final String text = displayedValue == null ? "" : displayedValue.trim ();
        if (text.equalsIgnoreCase ("C") || text.equalsIgnoreCase ("Center"))
            return "C";
        final Matcher matcher = PAN_VALUE.matcher (text);
        if (matcher.find ())
        {
            try
            {
                final double amount = Double.parseDouble (matcher.group ().replace (',', '.'));
                if (Math.abs (amount) < 0.005)
                    return "C";
                final String upper = text.toUpperCase ();
                final String direction = upper.contains ("L") ? "L" : upper.contains ("R") ? "R" : amount < 0 ? "L" : "R";
                return Math.round (Math.abs (amount)) + " " + direction;
            }
            catch (final NumberFormatException ignored)
            {
                // Fall through to the normalized read-back.
            }
        }
        final double bipolar = 2 * normalized - 1;
        final long amount = Math.round (100 * Math.abs (bipolar));
        return amount == 0 ? "C" : amount + (bipolar < 0 ? " L" : " R");
    }


    private static RgbColor dimToGray (final RgbColor color)
    {
        final int average = (color.red () + color.green () + color.blue ()) / 3;
        final int dimmed = (int) Math.round (average * 0.4);
        return new RgbColor (dimmed, dimmed, dimmed);
    }
}
