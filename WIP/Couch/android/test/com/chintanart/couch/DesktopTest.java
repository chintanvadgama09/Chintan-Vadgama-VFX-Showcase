package com.chintanart.couch;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.List;

/**
 * Runs the app's connection on a PC, against a Couch running there. Saves the video it gets to a
 * file, so FFmpeg can check every frame decodes, and prints what the app would show.
 *
 *   java DesktopTest <code from the link> <host:port> <seconds> <out.h264> [share of packets to drop]
 *       [--turn host:port user password] [--only internet|turn]
 *
 * Sends only "nothing pressed" controller states.
 */
public final class DesktopTest {
    public static void main(String[] args) throws Exception {
        String secret = args[0];
        String[] hp = args[1].split(":");
        double seconds = Double.parseDouble(args[2]);
        OutputStream out = new FileOutputStream(args[3]);
        Connection.testDrop = args.length > 4 ? Double.parseDouble(args[4]) : 0;
        List<InetSocketAddress> hints = Collections.singletonList(new InetSocketAddress(hp[0], Integer.parseInt(hp[1])));
        final Connection[] conn = new Connection[1];
        final int[] counts = new int[3];       // frames, key frames, broken
        final double t0 = Connection.now();
        Connection.Listener l = new Connection.Listener() {
            byte[] setup;

            public void onState(String s) {
                System.out.printf("%6.0f ms  state %s%n", Connection.now() - t0, s);
            }

            public void onWelcome(int slot, String host, String where) {
                System.out.printf("%6.0f ms  welcome: player %d on %s at %s%n", Connection.now() - t0, slot, host, where);
            }

            public void onCtrl(String json) {
                System.out.printf("%6.0f ms  ctrl %s%n", Connection.now() - t0, json);
            }

            public void onFrame(Assembler.Frame f) {
                try {
                    int at = 0;
                    if (f.key) {
                        int n = Proto.u16(f.data, 0);
                        List<byte[]> units = H264.setup(f.data, 2, n);
                        if (units == null) { counts[2]++; return; }
                        if (setup == null) {
                            int[] wh = H264.size(units.get(0));
                            System.out.printf("%6.0f ms  first picture %s%n", Connection.now() - t0,
                                    wh == null ? "?" : wh[0] + "x" + wh[1]);
                        }
                        setup = units.get(0);
                        for (byte[] u : units) out.write(u);
                        at = 2 + n;
                        counts[1]++;
                    }
                    if (!H264.toStartCodes(f.data, at, f.size)) { counts[2]++; return; }
                    out.write(f.data, at, f.size - at);
                    counts[0]++;
                    conn[0].shown(f, Connection.now());
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }

            public void onStats(String json) {
                System.out.printf("%6.0f ms  stats %s%n", Connection.now() - t0, json);
            }

            public void onCands(String json) {
                System.out.printf("%6.0f ms  cands %s%n", Connection.now() - t0, json);
            }

            public void onSound(byte[] b, int len) {
                // not played here
            }
        };
        conn[0] = new Connection(secret, "desktop-test", "Desktop test", "Test", hints, Integer.parseInt(hp[1]), l);
        for (int i = 5; i < args.length; i++) {
            if (args[i].equals("--turn")) {
                String[] s = args[i + 1].split(":");
                conn[0].setRelay(s[0], Integer.parseInt(s[1]), args[i + 2], args[i + 3]);
                i += 3;
            } else if (args[i].equals("--only")) {
                conn[0].setOnly(args[++i]);
            }
        }
        Turn.debug = System.out;
        conn[0].start();
        byte[] neutral = new byte[15];
        neutral[0] = 1;                      // a controller state with nothing pressed
        int seq = 0;
        while (Connection.now() - t0 < seconds * 1000) {
            Thread.sleep(16);
            neutral[1] = (byte) ++seq;
            neutral[2] = (byte) (seq >> 8);
            conn[0].sendInput(neutral);
        }
        conn[0].stop(true);
        Thread.sleep(200);
        out.close();
        Assembler a = conn[0].assembler;
        System.out.printf("done: %d frames (%d key), %d broken; pieces %d got, %d missing, %d repaired; %d frames lost%n",
                counts[0], counts[1], counts[2], a.piecesGot, a.piecesMissing, a.piecesFixed, a.framesLost);
    }
}
