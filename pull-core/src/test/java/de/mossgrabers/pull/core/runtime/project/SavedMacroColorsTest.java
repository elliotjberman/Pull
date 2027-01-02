// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.project;

import de.mossgrabers.pull.core.api.AutomationSnapshot;
import de.mossgrabers.pull.core.api.ClipCatalogSnapshot;
import de.mossgrabers.pull.core.api.ControllerBridgeSnapshot;
import de.mossgrabers.pull.core.api.ControllerSnapshot;
import de.mossgrabers.pull.core.api.MasterSnapshot;
import de.mossgrabers.pull.core.api.ParameterBridgeSnapshot;
import de.mossgrabers.pull.core.api.ParameterSlot;
import de.mossgrabers.pull.core.api.ParameterTargetIdentitySnapshot;
import de.mossgrabers.pull.core.api.ParameterTargetKind;
import de.mossgrabers.pull.core.api.ParameterTargetRef;
import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.ShellCapabilities;
import de.mossgrabers.pull.core.api.output.DisplayCommand;
import de.mossgrabers.pull.core.api.output.RgbColor;
import de.mossgrabers.pull.core.runtime.view.AutomationOverrides;
import de.mossgrabers.pull.core.runtime.view.ProjectMacroControlsView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Saves small projects to disk and checks the colors that reach the Push display. */
class SavedMacroColorsTest
{
    private static final RgbColor RED = new RgbColor (255, 0, 0);
    private static final RgbColor GREEN = new RgbColor (0, 255, 0);
    private static final RgbColor BLUE_TEXT = new RgbColor (95, 118, 124);
    private static final String FIRST_TRACK = "PARENT_TRACK/0/DEVICE_CHAIN/0/CUTOFF";

    @TempDir
    private Path folder;
    private Path openProjects;
    private Path song;
    private final Queue<Runnable> background = new ArrayDeque<> ();
    private ProjectMacroControlsView view;
    private long now;

    @BeforeEach
    void openProject () throws IOException
    {
        this.openProjects = Files.createDirectory (this.folder.resolve ("undo-history"));
        this.song = this.folder.resolve ("Song.bwproject");
        this.open ("1", this.song);
        this.view = new ProjectMacroControlsView (new AutomationOverrides (), new SavedMacroColors (this.openProjects, this.background::add));
    }


    @Test
    void ringNameAndValueTakeTheColorOfTheTrackTheMacroControls () throws IOException
    {
        this.save (this.song, RED, new SavedMacro (0, "Cutoff", FIRST_TRACK));
        assertEquals (Set.of (BLUE_TEXT), this.textColors ("Song", "Cutoff"), "The file has not been read yet");
        this.readFiles ();
        assertEquals (Set.of (RED), this.textColors ("Song", "Cutoff"));
        assertTrue (this.display ("Song", "Cutoff").stream ().anyMatch (command -> command instanceof final DisplayCommand.DottedArc ring && ring.toString ().contains (RED.toString ())));
    }


    @Test
    void groupedTracksAndUnnamedMacrosResolve () throws IOException
    {
        this.save (this.song, RED, new SavedMacro (0, "", "PARENT_TRACK/1/0/DEVICE_CHAIN/0/CUTOFF"));
        this.observeAndRead ("Song");
        assertEquals (Set.of (GREEN), this.textColors ("Song", "Any parameter name"));
    }


    @Test
    void laterSaveChangesTheColorAndNothingElseDoes () throws IOException
    {
        this.save (this.song, RED, new SavedMacro (0, "Cutoff", FIRST_TRACK));
        this.observeAndRead ("Song");
        assertEquals (Set.of (BLUE_TEXT), this.textColors ("Song", "Renamed since the save"));

        this.save (this.song, RED, new SavedMacro (0, "Renamed since the save", "PARENT_TRACK/1/0/VOLUME"));
        this.textColors ("Song", "Cutoff");
        assertTrue (this.background.isEmpty (), "The file is checked once a second");
        this.observeAndRead ("Song");
        assertEquals (Set.of (GREEN), this.textColors ("Song", "Renamed since the save"));
    }


    @Test
    void anythingUnclearStaysBlue () throws IOException
    {
        this.save (this.song, null, new SavedMacro (0, "Cutoff", FIRST_TRACK));
        this.assertBlue ("a track without a color");
        this.save (this.song, RED, new SavedMacro (0, "Cutoff", "PARENT_TRACK/9/VOLUME"));
        this.assertBlue ("a track which is not there");
        this.save (this.song, RED, new SavedMacro (0, "Cutoff", "PROJECT/TEMPO"));
        this.assertBlue ("no track at all");
        this.save (this.song, RED, new SavedMacro (1, "Cutoff", FIRST_TRACK));
        this.assertBlue ("another macro");
        Files.writeString (this.song, "BtWg00030002 a newer format nobody has seen");
        this.assertBlue ("an unknown format");
        Files.delete (this.song);
        this.assertBlue ("no file");

        this.save (this.song, RED, new SavedMacro (0, "Cutoff", FIRST_TRACK));
        this.observeAndRead ("Song");
        assertEquals (Set.of (RED), this.textColors ("Song", "Cutoff"), "A good save is picked up again");
        assertEquals (Set.of (BLUE_TEXT), this.textColors ("Other", "Cutoff"), "Another project tab never shows this project's colors");
        this.readFiles ();
        final Path copy = Files.createDirectory (this.folder.resolve ("copy")).resolve ("Song.bwproject");
        this.save (copy, GREEN, new SavedMacro (0, "Cutoff", FIRST_TRACK));
        this.open ("2", copy);
        this.assertBlue ("two open projects with the same name");
    }


    private void assertBlue (final String reason)
    {
        this.observeAndRead ("Song");
        assertEquals (Set.of (BLUE_TEXT), this.textColors ("Song", "Cutoff"), reason);
    }


    private void observeAndRead (final String project)
    {
        this.now += 1_000_000_000L;
        this.display (project, "Cutoff");
        this.readFiles ();
    }


    private void readFiles ()
    {
        while (!this.background.isEmpty ())
            this.background.remove ().run ();
    }


    private Set<RgbColor> textColors (final String project, final String macro)
    {
        final List<RgbColor> colors = this.display (project, macro).stream ().filter (DisplayCommand.TextBox.class::isInstance).map (command -> ((DisplayCommand.TextBox) command).color ()).toList ();
        assertEquals (3, colors.size (), "name, value and unit");
        return colors.stream ().collect (Collectors.toSet ());
    }


    private List<DisplayCommand> display (final String project, final String macro)
    {
        final ControllerBridgeSnapshot empty = ControllerBridgeSnapshot.empty ();
        final ParameterTargetSnapshot target = new ParameterTargetSnapshot (new ParameterTargetRef (ParameterTargetKind.LIVE, "macro"), macro, 64, 65, "50 %", 128, 0, Optional.empty (), new ParameterTargetIdentitySnapshot ("project-remote", project, 0, 0));
        final MasterSnapshot master = new MasterSnapshot (true, project, project, true, false, false, false, false, "Master", RED, true, false, false, 0, 0);
        final ControllerBridgeSnapshot bridge = new ControllerBridgeSnapshot (empty.transport (), empty.selectedTrack (), empty.sessionBank (), empty.layout (), empty.noteView (), empty.noteRepeat (), empty.drum (), new ParameterBridgeSnapshot (Map.of (ParameterSlot.projectRemote (0), target), Map.of (), Set.of ()), empty.controllerMappingFeedback (), master, empty.project (), new AutomationSnapshot (project, false, false));
        final ControllerSnapshot snapshot = new ControllerSnapshot (1, this.now, new ShellCapabilities (Map.of ()), bridge, new ClipCatalogSnapshot (0, List.of ()), Map.of (), Map.of (), Optional.empty (), Set.of (), Set.of ());
        this.view.reconcile (snapshot);
        return this.view.render (snapshot).display ().commands ();
    }


    private void open (final String number, final Path project) throws IOException
    {
        final Writer info = new Writer ();
        info.text (project.toString ());
        info.text (project.getParent ().toString ());
        Files.write (Files.createDirectory (this.openProjects.resolve (number)).resolve ("document-info"), info.bytes ());
    }


    private record SavedMacro (int slot, String name, String target) { }

    /** A first track, then a group around a green track. The master track is written first and referred to later. */
    private void save (final Path file, final RgbColor firstTrack, final SavedMacro macro)
    {
        final Writer project = new Writer ();
        project.object (46, () -> {
            project.field (1, 9);
            project.object (144, () -> {
                project.color (null);
                project.field (13771, 9);
                project.object (4725, () -> project.nested (407, 4729, () -> project.nested (6789, 1917, () -> {
                    project.field (6782, 18);
                    project.object (1915, () -> {
                        project.field (6778, 18);
                        project.object (1916, () -> {
                            project.field (6779, 8);
                            project.text (macro.name ());
                            project.field (6780, 8);
                            project.text (macro.target ());
                            project.field (6792, 1);
                            project.write (out -> out.writeByte (macro.slot ()));
                        });
                        project.number (3);
                    });
                    project.number (3);
                })));
            });
            project.nested (2, 477, () -> {
                project.field (1246, 18);
                project.object (144, () -> project.color (firstTrack));
                project.object (477, () -> {
                    project.field (1246, 18);
                    project.object (144, () -> project.color (GREEN));
                    project.number (3);
                });
                project.number (3);
                project.field (1248, 11);
                project.number (2);
            });
        });
        final byte [] header = "BtWg00030002000000000018".getBytes (StandardCharsets.US_ASCII);
        final byte [] body = project.bytes ();
        final byte [] bytes = java.util.Arrays.copyOf (header, header.length + body.length);
        System.arraycopy (body, 0, bytes, header.length, body.length);
        try
        {
            Files.write (file, bytes);
            Files.setLastModifiedTime (file, java.nio.file.attribute.FileTime.fromMillis (++this.saves * 1000L));
        }
        catch (final IOException failure)
        {
            throw new UncheckedIOException (failure);
        }
    }

    private int saves;

    private interface Output { void write (DataOutputStream out) throws IOException; }

    private static final class Writer
    {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream ();
        private final DataOutputStream out = new DataOutputStream (this.bytes);

        void write (final Output output)
        {
            try { output.write (this.out); }
            catch (final IOException failure) { throw new UncheckedIOException (failure); }
        }

        void number (final int value) { this.write (out -> out.writeInt (value)); }

        void field (final int number, final int kind) { this.number (number); this.write (out -> out.writeByte (kind)); }

        void text (final String value)
        {
            final byte [] encoded = value.getBytes (StandardCharsets.UTF_8);
            this.number (encoded.length);
            this.write (out -> out.write (encoded));
        }

        void object (final int type, final Runnable fields) { this.number (type); fields.run (); this.number (0); }

        void nested (final int field, final int type, final Runnable fields) { this.field (field, 9); this.object (type, fields); }

        void color (final RgbColor color)
        {
            this.field (1356, 22);
            this.write (out -> {
                out.writeFloat (color == null ? 0 : color.red () / 255f);
                out.writeFloat (color == null ? 0 : color.green () / 255f);
                out.writeFloat (color == null ? 0 : color.blue () / 255f);
                out.writeFloat (color == null ? 0 : 1);
            });
        }

        byte [] bytes () { return this.bytes.toByteArray (); }
    }
}
