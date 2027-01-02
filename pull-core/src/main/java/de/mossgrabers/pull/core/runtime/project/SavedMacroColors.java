// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt
package de.mossgrabers.pull.core.runtime.project;

import de.mossgrabers.pull.core.api.ParameterTargetSnapshot;
import de.mossgrabers.pull.core.api.output.RgbColor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The color of the track each project macro controls, as of the last save.
 *
 * <p>Bitwig's API does not say what a macro controls, so this reads the saved project file instead:</p>
 * <ul>
 * <li>The file format is undocumented and may change with any Bitwig update.</li>
 * <li>A new, remapped or recolored macro only changes here once the project is saved.</li>
 * <li>A macro that cannot be resolved has no color, and its page keeps the usual blue. That covers a project
 * that was never saved, a track without a color, a file that cannot be found or read, and two open projects
 * of the same name.</li>
 * </ul>
 *
 * <p>All file access happens on a thread that ends with each check, so a replaced core leaves nothing running
 * and a late result only reaches the core that asked for it.</p>
 */
public final class SavedMacroColors
{
    private static final long CHECK_INTERVAL_NANOS = 1_000_000_000L;
    private static final long MAXIMUM_PROJECT_BYTES = 64L << 20;
    private static final int MAXIMUM_INFO_BYTES = 16384;

    private final Path openProjects;
    private final Executor background;
    private final AtomicBoolean checking = new AtomicBoolean ();
    private String checkedProject = "";
    private long checkedAt;
    private volatile Saved saved = Saved.NOTHING;

    private record Version (String project, Path file, FileTime modified, long size) { }

    private record Saved (Version version, Map<BitwigProjectFile.Position, BitwigProjectFile.Macro> macros)
    {
        private static final Saved NOTHING = new Saved (new Version ("", Path.of (""), FileTime.fromMillis (0), 0), Map.of ());
    }


    /**
     * @param openProjects Where Bitwig keeps one folder for each open project, naming its file
     * @param background Runs each check away from the controller thread
     */
    SavedMacroColors (final Path openProjects, final Executor background)
    {
        this.openProjects = openProjects;
        this.background = background;
    }


    /** Read the projects open in Bitwig on this Mac. */
    public static SavedMacroColors ofOpenProjects ()
    {
        return new SavedMacroColors (Path.of (System.getProperty ("user.home"), "Library", "Application Support", "Bitwig", "Bitwig Studio", "undo-history"), check -> {
            final Thread thread = new Thread (check, "Pull saved macro colors");
            thread.setDaemon (true);
            thread.start ();
        });
    }


    /** Look for a newer save, at most once a second unless the project changed. */
    public void observe (final String project, final long monotonicTimeNanos)
    {
        if (project.isBlank () || project.equals (this.checkedProject) && monotonicTimeNanos - this.checkedAt < CHECK_INTERVAL_NANOS || !this.checking.compareAndSet (false, true))
            return;
        this.checkedProject = project;
        this.checkedAt = monotonicTimeNanos;
        this.background.execute ( () -> {
            try
            {
                this.saved = this.read (project, this.saved);
            }
            catch (final IOException | RuntimeException unavailable)
            {
                this.saved = Saved.NOTHING;
            }
            finally
            {
                this.checking.set (false);
            }
        });
    }


    /** The track color of this macro, or nothing when the save does not clearly show it. */
    public Optional<RgbColor> of (final String project, final ParameterTargetSnapshot macro)
    {
        final Saved current = this.saved;
        if (!current.version ().project ().equals (project))
            return Optional.empty ();
        // Another name means the macro was changed since the save and may control something else.
        return Optional.ofNullable (current.macros ().get (new BitwigProjectFile.Position (macro.identity ().page (), macro.identity ().index ())))
            .filter (found -> found.name ().isEmpty () || found.name ().equals (macro.name ()))
            .map (BitwigProjectFile.Macro::color);
    }


    private Saved read (final String project, final Saved before) throws IOException
    {
        final Set<Path> files = new HashSet<> ();
        try (DirectoryStream<Path> folders = Files.newDirectoryStream (this.openProjects))
        {
            for (final Path folder: folders)
            {
                final Path info = folder.resolve ("document-info");
                if (!Files.isRegularFile (info))
                    continue;
                try (var input = Files.newInputStream (info))
                {
                    final Path file = Path.of (BitwigProjectFile.text (ByteBuffer.wrap (input.readNBytes (MAXIMUM_INFO_BYTES))));
                    if (file.endsWith (project + ".bwproject"))
                        files.add (file);
                }
            }
        }
        if (files.size () != 1)
            return Saved.NOTHING;

        final Path file = files.iterator ().next ();
        final BasicFileAttributes attributes = Files.readAttributes (file, BasicFileAttributes.class);
        final Version version = new Version (project, file, attributes.lastModifiedTime (), attributes.size ());
        if (version.equals (before.version ()))
            return before;
        try
        {
            return new Saved (version, attributes.size () > MAXIMUM_PROJECT_BYTES ? Map.of () : BitwigProjectFile.macros (Files.readAllBytes (file)));
        }
        catch (final RuntimeException unreadable)
        {
            // Remembering the version keeps a file that cannot be read from being read again every second.
            return new Saved (version, Map.of ());
        }
    }
}
