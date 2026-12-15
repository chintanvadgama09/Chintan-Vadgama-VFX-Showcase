package com.chintanart.couch;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.List;
import java.util.Random;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Desktop test for Qr.java, run with a JDK: Reed-Solomon repair, then QR pictures made by segno
 * (folder with manifest.tsv), each also turned, shrunk, tilted, blurred, noisy, badly lit and
 * JPEG-compressed. Not part of the app.
 *
 *   java -cp out com.chintanart.couch.QrTest folder [save-failures-folder]
 */
public final class QrTest {
    public static void main(String[] args) throws Exception {
        if (args[0].equals("--make")) {
            // Pictures for trying the app: a phone photo of a code (camera) and a page screenshot (gallery).
            BufferedImage src = ImageIO.read(new File(args[1]));
            ImageIO.write(jpeg(pixels(blur(tilt(turn(src, 12), new double[] {0.08, 0.1, 0.92, 0.02, 0.97, 0.95, 0.04, 0.88})), new Random(1), "photo"), 0.7f),
                    "jpg", new File(args[2], "camera.jpg"));
            ImageIO.write(busy(src, new Random(2)), "png", new File(args[2], "screenshot.png"));
            return;
        }
        reedSolomon();
        File dir = new File(args[0]);
        File fails = args.length > 1 ? new File(args[1]) : null;
        List<String> rows = Files.readAllLines(new File(dir, "manifest.tsv").toPath(), StandardCharsets.UTF_8);
        String[] kinds = {"clean", "small", "turn10", "turn30", "turn45", "turn90", "turn160", "turn270",
            "tilt", "tilt2", "blur", "noise", "shadow", "dim", "jpeg", "inverted", "busy", "photo"};
        int[] ok = new int[kinds.length], seen = new int[kinds.length];
        long ms = 0;
        int frames = 0;
        for (String row : rows) {
            String[] p = row.split("\t");
            String want = new String(Base64.getDecoder().decode(p[1]), StandardCharsets.UTF_8);
            BufferedImage src = ImageIO.read(new File(dir, p[0]));
            StringBuilder line = new StringBuilder();
            for (int k = 0; k < kinds.length; k++) {
                BufferedImage img = distort(src, kinds[k], new Random(p[0].hashCode() * 31 + k));
                int w = img.getWidth(), h = img.getHeight();
                byte[] lum = new byte[w * h];
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int c = img.getRGB(x, y);
                        lum[y * w + x] = (byte) ((((c >> 16) & 255) * 299 + ((c >> 8) & 255) * 587 + (c & 255) * 114) / 1000);
                    }
                }
                long t0 = System.nanoTime();
                String got = Qr.read(lum, w, h, w);
                ms += (System.nanoTime() - t0) / 1000000;
                frames++;
                seen[k]++;
                if (want.equals(got)) {
                    ok[k]++;
                } else {
                    line.append(' ').append(kinds[k]).append(got == null ? "" : "(WRONG TEXT)");
                    if (fails != null) {
                        fails.mkdirs();
                        ImageIO.write(img, "png", new File(fails, p[0].replace(".png", "") + "_" + kinds[k] + ".png"));
                    }
                }
            }
            if (line.length() > 0) System.out.println(p[0] + " (" + p[2] + "):" + line);
        }
        int all = 0, total = 0;
        StringBuilder sum = new StringBuilder();
        for (int k = 0; k < kinds.length; k++) {
            sum.append(String.format("%s %d/%d  ", kinds[k], ok[k], seen[k]));
            all += ok[k];
            total += seen[k];
        }
        System.out.println(sum);
        System.out.println("read " + all + " of " + total + " pictures, " + (ms / Math.max(1, frames)) + " ms each on average");
        noCode();
    }

    /** Camera frames without a code: nothing may come out, and fast, since most frames are like this. */
    private static void noCode() {
        Random r = new Random(5);
        int said = 0;
        long t0 = System.nanoTime();
        for (int n = 0; n < 200; n++) {
            BufferedImage o = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = o.createGraphics();
            g.setColor(new Color(r.nextInt(0xFFFFFF)));
            g.fillRect(0, 0, 1280, 720);
            for (int i = 0; i < 300; i++) {
                g.setColor(r.nextBoolean() ? Color.BLACK : Color.WHITE);
                int s = 2 + r.nextInt(30);
                g.fillRect(r.nextInt(1280), r.nextInt(720), s, r.nextBoolean() ? s : s * 3);   // squares: corner-square lookalikes
            }
            g.dispose();
            byte[] lum = new byte[1280 * 720];
            for (int y = 0; y < 720; y++) {
                for (int x = 0; x < 1280; x++) lum[y * 1280 + x] = (byte) (o.getRGB(x, y) & 255);
            }
            if (Qr.read(lum, 1280, 720, 1280) != null) said++;
        }
        System.out.println("no-code frames: " + said + " of 200 gave text (must be 0), "
                + (System.nanoTime() - t0) / 200 / 1000000 + " ms per 1280x720 frame with drawing");
        if (said > 0) throw new AssertionError("read text where there is no code");
    }

    // -- Reed-Solomon -----------------------------------------------------------------------------

    private static void reedSolomon() {
        Random r = new Random(1);
        int fixed = 0, refused = 0, wrong = 0;
        for (int round = 0; round < 3000; round++) {
            int ec = 7 + r.nextInt(24), data = 1 + r.nextInt(120);
            int[] msg = new int[data + ec];
            for (int i = 0; i < data; i++) msg[i] = r.nextInt(256);
            encode(msg, data, ec);
            int[] bad = msg.clone();
            int errors = round % 3 == 0 ? ec / 2 + 1 + r.nextInt(3) : r.nextInt(ec / 2 + 1);
            for (int e = 0; e < errors; e++) bad[r.nextInt(bad.length)] ^= 1 + r.nextInt(255);
            boolean ok = Qr.correct(bad, ec);
            if (ok && java.util.Arrays.equals(bad, msg)) fixed++;
            else if (!ok && errors > ec / 2) refused++;
            else if (ok && errors > ec / 2) wrong++;           // too many errors can look like another codeword
            else throw new AssertionError("Reed-Solomon failed with " + errors + " errors, ec " + ec + ", ok " + ok);
        }
        System.out.println("Reed-Solomon: fixed " + fixed + ", refused " + refused + " with too many errors, " + wrong + " miscorrected (expected rare)");
    }

    private static int gmul(int a, int b) {
        int p = 0;
        while (b > 0) {
            if ((b & 1) != 0) p ^= a;
            a <<= 1;
            if (a >= 256) a ^= 0x11D;
            b >>= 1;
        }
        return p;
    }

    /** Fills the last ec numbers with the check codewords, the way QR codes do. */
    private static void encode(int[] msg, int data, int ec) {
        int[] gen = {1};
        int root = 1;
        for (int i = 0; i < ec; i++) {
            int[] next = new int[gen.length + 1];
            for (int j = 0; j < gen.length; j++) {
                next[j] ^= gen[j];
                next[j + 1] ^= gmul(gen[j], root);
            }
            gen = next;
            root = gmul(root, 2);
        }
        int[] rem = new int[data + ec];
        System.arraycopy(msg, 0, rem, 0, data);
        for (int i = 0; i < data; i++) {
            int c = rem[i];
            if (c == 0) continue;
            for (int j = 0; j < gen.length; j++) rem[i + j] ^= gmul(gen[j], c);
        }
        System.arraycopy(rem, data, msg, data, ec);
    }

    // -- making pictures worse ------------------------------------------------------------------------

    private static BufferedImage distort(BufferedImage src, String kind, Random r) throws Exception {
        int w = src.getWidth(), h = src.getHeight();
        switch (kind) {
            case "clean": return rgb(src);
            case "small": return transform(src, AffineTransform.getScaleInstance(0.42, 0.42), (int) (w * 0.42), (int) (h * 0.42));
            case "turn10": return turn(src, 10);
            case "turn30": return turn(src, 30);
            case "turn45": return turn(src, 45);
            case "turn90": return turn(src, 90);
            case "turn160": return turn(src, 160);
            case "turn270": return turn(src, 270);
            case "tilt": return tilt(src, new double[] {0.12, 0.02, 0.88, 0.1, 0.97, 0.93, 0.03, 0.85});
            case "tilt2": return tilt(src, new double[] {0.2, 0.15, 0.8, 0.05, 0.95, 0.95, 0.1, 0.8});
            case "blur": return blur(blur(rgb(src)));
            case "noise": return pixels(rgb(src), r, "noise");
            case "shadow": return pixels(rgb(src), r, "shadow");
            case "dim": return pixels(rgb(src), r, "dim");
            case "jpeg": return jpeg(turn(src, 7), 0.3f);
            case "inverted": return pixels(rgb(src), r, "invert");
            case "busy": return busy(src, r);
            case "photo": return jpeg(pixels(blur(tilt(turn(src, 23), new double[] {0.05, 0.08, 0.9, 0.0, 1.0, 0.95, 0.0, 0.9})), r, "photo"), 0.6f);
            default: throw new IllegalArgumentException(kind);
        }
    }

    private static BufferedImage rgb(BufferedImage src) {
        BufferedImage o = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return o;
    }

    private static BufferedImage transform(BufferedImage src, AffineTransform t, int w, int h) {
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, t, null);
        g.dispose();
        return o;
    }

    private static BufferedImage turn(BufferedImage src, double deg) {
        int w = src.getWidth(), h = src.getHeight();
        int s = (int) Math.ceil(Math.hypot(w, h)) + 10;
        AffineTransform t = new AffineTransform();
        t.translate(s / 2.0, s / 2.0);
        t.rotate(Math.toRadians(deg));
        t.translate(-w / 2.0, -h / 2.0);
        return transform(src, t, s, s);
    }

    /** Seen at an angle: the picture's corners go to these spots (fractions of the output). */
    private static BufferedImage tilt(BufferedImage src, double[] q) {
        int w = src.getWidth(), h = src.getHeight(), ow = (int) (w * 1.1), oh = (int) (h * 1.1);
        double[] to = new double[8];
        for (int i = 0; i < 8; i++) to[i] = q[i] * (i % 2 == 0 ? ow : oh);
        // Solve picture -> output, then invert by solving output -> picture directly.
        double[] m = solve(new double[] {to[0], to[1], to[2], to[3], to[4], to[5], to[6], to[7]},
                new double[] {0, 0, w, 0, w, h, 0, h});
        BufferedImage o = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < oh; y++) {
            for (int x = 0; x < ow; x++) {
                double z = m[6] * x + m[7] * y + 1, sx = (m[0] * x + m[1] * y + m[2]) / z, sy = (m[3] * x + m[4] * y + m[5]) / z;
                o.setRGB(x, y, sample(src, sx, sy));
            }
        }
        return o;
    }

    private static int sample(BufferedImage s, double x, double y) {
        int x0 = (int) Math.floor(x - 0.5), y0 = (int) Math.floor(y - 0.5);
        double fx = x - 0.5 - x0, fy = y - 0.5 - y0, v = 0;
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 2; i++) {
                int xx = x0 + i, yy = y0 + j;
                int c = xx < 0 || yy < 0 || xx >= s.getWidth() || yy >= s.getHeight() ? 0xFFFFFF : s.getRGB(xx, yy);
                v += (c & 255) * (i == 0 ? 1 - fx : fx) * (j == 0 ? 1 - fy : fy);
            }
        }
        int g = (int) Math.round(v);
        return g << 16 | g << 8 | g;
    }

    private static double[] solve(double[] from, double[] to) {
        double[][] a = new double[8][];
        for (int i = 0; i < 4; i++) {
            double u = from[2 * i], v = from[2 * i + 1], x = to[2 * i], y = to[2 * i + 1];
            a[2 * i] = new double[] {u, v, 1, 0, 0, 0, -u * x, -v * x, x};
            a[2 * i + 1] = new double[] {0, 0, 0, u, v, 1, -u * y, -v * y, y};
        }
        for (int c = 0; c < 8; c++) {
            int p = c;
            for (int r = c + 1; r < 8; r++) if (Math.abs(a[r][c]) > Math.abs(a[p][c])) p = r;
            double[] t = a[c];
            a[c] = a[p];
            a[p] = t;
            for (int r = 0; r < 8; r++) {
                if (r == c) continue;
                double f = a[r][c] / a[c][c];
                for (int k = c; k < 9; k++) a[r][k] -= f * a[c][k];
            }
        }
        double[] m = new double[8];
        for (int i = 0; i < 8; i++) m[i] = a[i][8] / a[i][i];
        return m;
    }

    private static BufferedImage blur(BufferedImage s) {
        int w = s.getWidth(), h = s.getHeight();
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int sum = 0, n = 0;
                for (int j = -1; j <= 1; j++) {
                    for (int i = -1; i <= 1; i++) {
                        int xx = x + i, yy = y + j;
                        if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
                        sum += s.getRGB(xx, yy) & 255;
                        n++;
                    }
                }
                int g = sum / n;
                o.setRGB(x, y, g << 16 | g << 8 | g);
            }
        }
        return o;
    }

    private static BufferedImage pixels(BufferedImage s, Random r, String how) {
        int w = s.getWidth(), h = s.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double g = s.getRGB(x, y) & 255;
                switch (how) {
                    case "noise": g += r.nextGaussian() * 28; break;
                    case "shadow": g = g * (0.3 + 0.7 * x / w) * (0.6 + 0.4 * y / h); break;
                    case "dim": g = 95 + g * 70 / 255; break;
                    case "invert": g = 255 - g; break;
                    case "photo": g = 30 + g * (0.45 + 0.4 * x / w) + r.nextGaussian() * 9; break;
                    default: break;
                }
                int v = (int) Math.max(0, Math.min(255, Math.round(g)));
                s.setRGB(x, y, v << 16 | v << 8 | v);
            }
        }
        return s;
    }

    private static BufferedImage jpeg(BufferedImage s, float quality) throws Exception {
        ImageWriter wr = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageWriteParam p = wr.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(quality);
        MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes);
        wr.setOutput(out);
        wr.write(null, new IIOImage(s, null, null), p);
        out.close();
        wr.dispose();
        return ImageIO.read(new ByteArrayInputStream(bytes.toByteArray()));
    }

    /** The code small, off-centre, among other shapes and text, like a screenshot of a whole page. */
    private static BufferedImage busy(BufferedImage src, Random r) {
        int w = src.getWidth() * 2 + 300, h = src.getHeight() + 500;
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.setColor(new Color(0x16181d));
        g.fillRect(0, 0, w, h);
        for (int i = 0; i < 80; i++) {
            g.setColor(new Color(r.nextInt(0xFFFFFF)));
            g.fillRect(r.nextInt(w), r.nextInt(h), 5 + r.nextInt(120), 5 + r.nextInt(40));
        }
        g.setColor(Color.WHITE);
        for (int i = 0; i < 30; i++) g.drawString("Couch Chintan Same Wi-Fi Anywhere", r.nextInt(w), r.nextInt(h));
        int px = w - src.getWidth() - 60, py = 200;
        g.fillRect(px - 20, py - 20, src.getWidth() + 40, src.getHeight() + 40);
        g.drawImage(src, px, py, null);
        g.dispose();
        return o;
    }
}
