// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.ui.page;

import de.mossgrabers.pull.core.api.ParameterAutomation;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.DisplayTextFit;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.testing.MixerTextStressFixture;
import de.mossgrabers.pull.core.ui.component.VerticalMeter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MixerDisplaySceneTest
{
    private static final RgbColor WHITE = new RgbColor (255, 255, 255);

    @Test
    void longTextFitsAndPositiveNumbersLoseTheirSign ()
    {
        final List<DisplayCommand> commands = draw (0, 8);
        final Set<String> texts = texts (commands).stream ().map (DisplayCommand.TextBox::text).collect (Collectors.toSet ());

        assertTrue (texts.containsAll (Set.of ("Volume", "Pan", "3.0", "23", "-123.456", "123.456", "12345.678", "-9876.543", "100.000", "On", "dB", "R", "kHz", "ms", "ct")));
        assertFalse (texts.stream ().anyMatch (text -> text.startsWith ("+")));
        assertTrue (texts (draw (0, 1)).stream ().anyMatch (text -> "3.0".equals (text.text ()) && text.width () == 58 && text.maximumFontSize () == 19 && text.fit () == DisplayTextFit.SHRINK));
        assertTrue (texts (commands).stream ().anyMatch (text -> "Very Long Project Macro Name".equals (text.text ()) && text.maximumFontSize () == 15 && text.minimumFontSize () == 9 && text.fit () == DisplayTextFit.SHRINK_ELLIPSIS));
        assertTrue (texts (draw (2, 3)).stream ().anyMatch (text -> "-123.456".equals (text.text ()) && text.width () == 64 && text.maximumFontSize () == 30 && text.minimumFontSize () == 12 && text.fit () == DisplayTextFit.SHRINK));
        for (int column = 0; column < 8; column++)
            for (final DisplayCommand.TextBox text: texts (draw (column, column + 1)))
                assertTrue (text.x () >= column * 120 && text.x () + text.width () <= (column + 1) * 120, text.text ());
    }

    @Test
    void theFaderAndThePanMarkerStandAtTheValue ()
    {
        assertTrue (draw (0, 1).containsAll (List.of (new DisplayCommand.Rectangle (63, 100, 6, 2, MixerTextStressFixture.ACCENT), new DisplayCommand.Rectangle (69, 100, 2, 40, MixerTextStressFixture.ACCENT))));
        assertTrue (draw (1, 2).stream ().anyMatch (command -> command instanceof final DisplayCommand.Rectangle rectangle && rectangle.width () == 3 && rectangle.height () == 16));
        assertTrue (draw (2, 3).stream ().anyMatch (DisplayCommand.DottedArc.class::isInstance));
    }

    @ParameterizedTest
    @CsvSource ({ "0, 100, L", "506, 1, L", "511, C,", "512, C,", "517, 1, R", "1023, 100, R" })
    void panNamesItsSideOnlyWhenItIsNotZero (final int step, final String amount, final String side)
    {
        final List<DisplayCommand> commands = new ArrayList<> ();
        MixerDisplayScene.append (commands, new MixerControl (0, MixerControl.Kind.PAN, "", step / 1023.0, -1, "", true, ParameterAutomation.NONE, WHITE, VerticalMeter.Stereo.SILENT));

        assertEquals (side == null ? List.of ("Pan", amount) : List.of ("Pan", amount, side), texts (commands).stream ().map (DisplayCommand.TextBox::text).toList ());
    }

    @Test
    void theLineStandsAtThePeakAndTheCapMarksOnlyTheSideWhichClipped ()
    {
        final List<DisplayCommand> commands = draw (0, 1);
        final double left = MixerControlStyle.CONTENT_LEFT;
        final double right = left + MixerControlStyle.METER_WIDTH + MixerControlStyle.METER_GAP;

        assertTrue (commands.contains (new DisplayCommand.Rectangle (left, 100, 24, VerticalMeter.LINE_HEIGHT, WHITE)));
        assertTrue (commands.contains (new DisplayCommand.Rectangle (right, 80, 24, VerticalMeter.LINE_HEIGHT, WHITE)));
        assertEquals (List.of (new DisplayCommand.Rectangle (right, 60, 24, VerticalMeter.CAP_HEIGHT, VerticalMeter.CLIPPED)), commands.stream ().filter (command -> command instanceof final DisplayCommand.Rectangle rectangle && rectangle.color ().equals (VerticalMeter.CLIPPED)).toList ());
    }

    private static List<DisplayCommand> draw (final int from, final int to)
    {
        final List<DisplayCommand> commands = new ArrayList<> ();
        MixerTextStressFixture.controls ().subList (from, to).forEach (control -> MixerDisplayScene.append (commands, control));
        return commands;
    }

    private static List<DisplayCommand.TextBox> texts (final List<DisplayCommand> commands) { return commands.stream ().filter (DisplayCommand.TextBox.class::isInstance).map (DisplayCommand.TextBox.class::cast).toList (); }
}
