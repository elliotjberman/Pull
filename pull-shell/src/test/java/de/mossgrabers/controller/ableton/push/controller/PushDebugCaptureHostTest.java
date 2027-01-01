// (c) 2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.controller.ableton.push.controller;

import de.mossgrabers.framework.graphics.IBitmap;
import de.mossgrabers.framework.graphics.IEncoder;
import de.mossgrabers.framework.graphics.IRenderer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;


/** Request identity and exact-frame contracts for the Push debugger capture transport. */
class PushDebugCaptureHostTest
{
    @TempDir
    Path debugDirectory;


    @Test
    void publishesOnlyTheRequestedFramebufferUnderItsRequestID () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.STATUS_FILE), "stale\tREADY\tdisplay-stale.png\t\n");
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "frame-1\n");

        host.observeFrame (new FakeBitmap (new byte []
        {
            3, 2, 1, (byte) 255
        }, 1, 1));

        final List<String> status = this.status ();
        assertEquals (List.of ("frame-1", "READY", "display-frame-1.png", "-"), status);
        final Path output = this.debugDirectory.resolve (status.get (2));
        assertTrue (Files.isRegularFile (output));
        assertEquals (0xFF010203, ImageIO.read (output.toFile ()).getRGB (0, 0));
    }


    @Test
    void invalidRequestCannotProduceAnUncorrelatedImage () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "../escape\n");

        host.observeFrame (new FakeBitmap (new byte [4], 1, 1));

        final List<String> status = this.status ();
        assertEquals ("invalid", status.get (0));
        assertEquals ("FAILED", status.get (1));
        assertTrue (status.get (3).contains ("invalid capture request"));
        try (Stream<Path> files = Files.list (this.debugDirectory))
        {
            assertEquals (0L, files.filter (path -> path.getFileName ().toString ().startsWith ("display-")).count ());
        }
    }


    @Test
    void shutdownFailsAClaimedRequestWithoutCapturing () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "closing-frame\n");
        host.pollForTest ();

        host.close ();

        final List<String> status = this.status ();
        assertEquals ("closing-frame", status.get (0));
        assertEquals ("FAILED", status.get (1));
        assertTrue (status.get (3).contains ("closing"));
    }


    @Test
    void publishesEveryFrameByDefaultWithObservableCostMetrics () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);

        host.observeFrame (new FakeBitmap (new byte []
        {
            3, 2, 1, (byte) 255
        }, 1, 1));
        host.observeFrame (new FakeBitmap (new byte []
        {
            6, 5, 4, (byte) 255
        }, 1, 1));

        final Path latest = this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE);
        assertEquals (0xFF040506, ImageIO.read (latest.toFile ()).getRGB (0, 0));
        final List<String> metrics = this.latestMetrics ();
        assertEquals ("2", metrics.get (0));
        assertEquals ("1", metrics.get (3));
        assertEquals ("2", metrics.get (4));
        assertEquals ("0", metrics.get (5));
        assertTrue (Long.parseLong (metrics.get (6)) >= 0);
        assertTrue (Long.parseLong (metrics.get (7)) >= 0);
    }


    @Test
    void requestReturnsCachedLatestFrameWithoutWaitingForAnotherFrame () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        host.observeFrame (new FakeBitmap (new byte []
        {
            9, 8, 7, (byte) 255
        }, 1, 1));
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "cached-frame\n");

        host.pollForTest ();
        host.pollForTest ();

        final List<String> status = this.status ();
        assertEquals (List.of ("cached-frame", "READY", "display-cached-frame.png", "-"), status);
        assertEquals (0xFF070809, ImageIO.read (this.debugDirectory.resolve (status.get (2)).toFile ()).getRGB (0, 0));
    }


    @Test
    void nextFrameRequestRejectsCachedPublicationAndBypassesSamplingInterval () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "600\n");
        host.pollForTest ();
        host.observeFrame (new FakeBitmap (new byte []
        {
            3, 2, 1, (byte) 255
        }, 1, 1));
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "post-navigation\tNEXT_FRAME\n");
        host.pollForTest ();

        host.observeFrame (new FakeBitmap (new byte []
        {
            9, 8, 7, (byte) 255
        }, 1, 1));

        final List<String> status = this.status ();
        assertEquals (List.of ("post-navigation", "READY", "display-post-navigation.png", "-"), status);
        assertEquals (0xFF070809, ImageIO.read (this.debugDirectory.resolve (status.get (2)).toFile ()).getRGB (0, 0));
        assertEquals ("2", this.latestMetrics ().get (0));
    }


    @Test
    void liveSampleRateCanReduceFramebufferCopies () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "3\n");
        host.pollForTest ();

        host.observeFrame (new FakeBitmap (new byte []
        {
            3, 2, 1, (byte) 255
        }, 1, 1));
        host.observeFrame (new FakeBitmap (new byte []
        {
            6, 5, 4, (byte) 255
        }, 1, 1));
        host.observeFrame (new FakeBitmap (new byte []
        {
            9, 8, 7, (byte) 255
        }, 1, 1));

        final List<String> metrics = this.latestMetrics ();
        assertEquals ("3", metrics.get (0));
        assertEquals ("3", metrics.get (3));
        assertEquals ("2", metrics.get (4));
        assertEquals (0xFF070809, ImageIO.read (this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE).toFile ()).getRGB (0, 0));
    }


    @Test
    void zeroDisablesCopiesAndExplicitCapturesFromStartup () throws IOException
    {
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "0\n");
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        host.observeFrame (uncapturableFrame ());
        for (final String suffix: List.of ("", "\tNEXT_FRAME"))
        {
            Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "disabled" + suffix + "\n");
            host.pollForTest ();
            host.pollForTest ();
            assertEquals ("FAILED", this.status ().get (1));
            assertTrue (this.status ().get (3).contains ("disabled"));
        }
        assertFalse (Files.exists (this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE)));
        assertFalse (Files.exists (this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_STATUS_FILE)));
        assertFalse (Files.exists (this.debugDirectory.resolve ("display-disabled.png")));
    }


    @Test
    void liveDisableFailsPendingCaptureAndCanResume () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        host.observeFrame (new FakeBitmap (new byte [] {3, 2, 1, (byte) 255}, 1, 1));
        final List<String> before = this.latestMetrics ();
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "pending\tNEXT_FRAME\n");
        host.pollForTest ();
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "0\n");
        host.pollForTest ();
        host.observeFrame (uncapturableFrame ());

        assertEquals ("FAILED", this.status ().get (1));
        assertFalse (Files.exists (this.debugDirectory.resolve ("display-pending.png")));
        assertEquals (before, this.latestMetrics ());
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "1\n");
        host.observeFrame (new FakeBitmap (new byte [] {6, 5, 4, (byte) 255}, 1, 1));
        assertEquals (0xFF040506, ImageIO.read (this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE).toFile ()).getRGB (0, 0));
    }


    @Test
    void disableDiscardsACachedCaptureQueuedForWriting () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        host.observeFrame (new FakeBitmap (new byte [4], 1, 1));
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "cached\n");
        host.pollForTest ();
        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.SAMPLE_RATE_FILE), "0\n");
        host.pollForTest ();
        assertEquals ("FAILED", this.status ().get (1));
        assertFalse (Files.exists (this.debugDirectory.resolve ("display-cached.png")));
    }


    @Test
    void unchangedObservationsAdvanceFreshnessWithoutRewritingPng () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        final FakeBitmap bitmap = new FakeBitmap (new byte [] {3, 2, 1, (byte) 255}, 1, 1);
        host.observeFrame (bitmap);
        final String content = this.latestMetrics ().get (8);
        final Path latest = this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE);
        final var marker = java.nio.file.attribute.FileTime.fromMillis (1000);
        Files.setLastModifiedTime (latest, marker);
        host.observeFrame (bitmap);
        assertEquals ("2", this.latestMetrics ().get (0));
        assertEquals ("2", this.latestMetrics ().get (4));
        assertEquals ("0", this.latestMetrics ().get (7));
        assertEquals (content, this.latestMetrics ().get (8));
        assertEquals (marker, Files.getLastModifiedTime (latest));

        Files.writeString (this.debugDirectory.resolve (PushDebugCaptureHost.REQUEST_FILE), "same-picture\tNEXT_FRAME\n");
        host.pollForTest ();
        assertFalse (Files.exists (this.debugDirectory.resolve ("display-same-picture.png")));
        host.observeFrame (bitmap);
        assertEquals ("3", this.latestMetrics ().get (0));
        assertEquals ("READY", this.status ().get (1));
        assertEquals (0xFF010203, ImageIO.read (this.debugDirectory.resolve ("display-same-picture.png").toFile ()).getRGB (0, 0));
        assertEquals (marker, Files.getLastModifiedTime (latest));

        bitmap.pixels ()[0] = 9;
        host.observeFrame (bitmap);
        assertFalse (content.equals (this.latestMetrics ().get (8)));
        assertEquals (0xFF010209, ImageIO.read (latest.toFile ()).getRGB (0, 0));
        host.close ();
    }


    @Test
    void snapshotKeepsItsPixelsWhenSourceChangesBeforePngEncoding () throws IOException
    {
        final byte [] pixels = {3, 2, 1, (byte) 255};
        final ByteBuffer source = ByteBuffer.wrap (pixels);
        final PushDebugFrame snapshot = PushDebugFrame.capture (source, 1, 1, null);
        pixels[0] = 99;
        assertEquals (0xFF010203, ImageIO.read (new ByteArrayInputStream (snapshot.png ())).getRGB (0, 0));
        final PushDebugFrame changed = PushDebugFrame.capture (source, 1, 1, snapshot);
        assertEquals (0xFF010263, ImageIO.read (new ByteArrayInputStream (changed.png ())).getRGB (0, 0));
    }


    @Test
    void pngKeepsEveryPixelInPlaceWithItsColorAndAlpha () throws IOException
    {
        final int [] argb = {0xFF010203, 0x80FF0000, 0xFF00FF00, 0x000000FF, 0xFFFFFFFF, 0x7F102030};
        final ByteBuffer source = ByteBuffer.allocate (argb.length * Integer.BYTES).order (ByteOrder.LITTLE_ENDIAN);
        source.asIntBuffer ().put (argb);
        final BufferedImage image = ImageIO.read (new ByteArrayInputStream (PushDebugFrame.capture (source, 3, 2, null).png ()));
        assertEquals (3, image.getWidth ());
        assertEquals (2, image.getHeight ());
        assertArrayEquals (argb, image.getRGB (0, 0, 3, 2, null, 0, 3));
    }


    @Test
    void dimensionAndAlphaChangesInvalidateContentAndMissingLatestIsRestored () throws IOException
    {
        final PushDebugCaptureHost host = new PushDebugCaptureHost (this.debugDirectory);
        final byte [] pixels = {3, 2, 1, (byte) 255, 9, 8, 7, (byte) 255};
        host.observeFrame (new FakeBitmap (pixels, 2, 1));
        final String horizontal = this.latestMetrics ().get (8);
        host.observeFrame (new FakeBitmap (pixels, 1, 2));
        assertFalse (horizontal.equals (this.latestMetrics ().get (8)));
        final Path latest = this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_IMAGE_FILE);
        assertEquals (2, ImageIO.read (latest.toFile ()).getHeight ());
        pixels[3] = 64;
        host.observeFrame (new FakeBitmap (pixels, 1, 2));
        assertEquals (0x40010203, ImageIO.read (latest.toFile ()).getRGB (0, 0));
        final String alpha = this.latestMetrics ().get (8);
        Files.delete (latest);
        host.observeFrame (new FakeBitmap (pixels, 1, 2));
        assertTrue (Files.isRegularFile (latest));
        assertFalse (alpha.equals (this.latestMetrics ().get (8)));
        host.close ();
        final PushDebugCaptureHost restarted = new PushDebugCaptureHost (this.debugDirectory);
        restarted.observeFrame (new FakeBitmap (pixels, 1, 2));
        assertFalse (horizontal.equals (this.latestMetrics ().get (8)));
        restarted.close ();
    }


    private static IBitmap uncapturableFrame ()
    {
        return new IBitmap ()
        {
            @Override
            public void render (final boolean antialias, final IRenderer renderer) { fail ("Capture must not render"); }

            @Override
            public void encode (final IEncoder encoder) { fail ("Disabled capture must not copy framebuffer pixels"); }
        };
    }


    private List<String> status () throws IOException
    {
        final String content = Files.readString (this.debugDirectory.resolve (PushDebugCaptureHost.STATUS_FILE));
        return List.of (content.substring (0, content.length () - 1).split ("\t", -1));
    }


    private List<String> latestMetrics () throws IOException
    {
        final String content = Files.readString (this.debugDirectory.resolve (PushDebugCaptureHost.LATEST_STATUS_FILE));
        return List.of (content.strip ().split ("\t"));
    }


    private record FakeBitmap (byte [] pixels, int width, int height) implements IBitmap
    {
        @Override
        public void render (final boolean enableAntialias, final IRenderer renderer)
        {
            // Not used.
        }


        @Override
        public void encode (final IEncoder encoder)
        {
            encoder.encode (ByteBuffer.wrap (this.pixels), this.width, this.height);
        }
    }
}
