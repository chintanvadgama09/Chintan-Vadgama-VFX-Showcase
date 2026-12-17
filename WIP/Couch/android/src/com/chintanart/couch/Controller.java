package com.chintanart.couch;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

/**
 * A game controller connected to the phone (USB or Bluetooth), played as the PC's Xbox pad.
 *
 * The page sends the on-screen controls' state about every 16 ms (a STATE packet, see common.js).
 * Every one passes through here on its way to the PC, and the controller's state is mixed in:
 * buttons together, the further-pushed stick, the harder-pressed trigger. A controller's own
 * changes go out at once from here, without a trip through the page. One counter numbers them
 * all, because the PC drops a packet numbered lower than the last.
 */
final class Controller {
    static final int STATE = 1, LEN = 15;
    // Xbox (XUSB) button bits, as in common.js
    private static final int UP = 0x1, DOWN = 0x2, LEFT = 0x4, RIGHT = 0x8, MENU = 0x10, VIEW = 0x20,
            LS = 0x40, RS = 0x80, LB = 0x100, RB = 0x200, GUIDE = 0x400, A = 0x1000, B = 0x2000, X = 0x4000, Y = 0x8000;

    private int keys, hat, keyLt, keyRt;
    private int lt, rt, lx, ly, rx, ry;
    private final byte[] page = new byte[LEN];
    private final byte[] sent = new byte[LEN];
    private int seq;

    static boolean isController(InputDevice d) {
        if (d == null || d.isVirtual()) return false;
        int s = d.getSources();
        if ((s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) return true;
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                && d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0];
    }

    private static int bit(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return A;
            case KeyEvent.KEYCODE_BUTTON_B: return B;
            case KeyEvent.KEYCODE_BUTTON_X: return X;
            case KeyEvent.KEYCODE_BUTTON_Y: return Y;
            case KeyEvent.KEYCODE_BUTTON_L1: return LB;
            case KeyEvent.KEYCODE_BUTTON_R1: return RB;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return LS;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return RS;
            case KeyEvent.KEYCODE_BUTTON_START: return MENU;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BACK: return VIEW;      // some controllers' View button
            case KeyEvent.KEYCODE_BUTTON_MODE: return GUIDE;
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            default: return 0;
        }
    }

    /** A key from a controller. False if it isn't one of the pad's. */
    synchronized boolean key(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BUTTON_L2) {
            keyLt = down ? 255 : 0;
            return true;
        }
        if (code == KeyEvent.KEYCODE_BUTTON_R2) {
            keyRt = down ? 255 : 0;
            return true;
        }
        int b = bit(code);
        if (b == 0) return false;
        keys = down ? keys | b : keys & ~b;
        return true;
    }

    /** Sticks, triggers and a D-pad that reports as a hat. */
    synchronized void motion(MotionEvent e) {
        InputDevice d = e.getDevice();
        if (d == null) return;
        lx = stick(e, d, MotionEvent.AXIS_X);
        ly = -stick(e, d, MotionEvent.AXIS_Y);
        // The right stick is Z and RZ on most controllers, RX and RY on some.
        boolean z = has(d, MotionEvent.AXIS_Z) && has(d, MotionEvent.AXIS_RZ);
        rx = stick(e, d, z ? MotionEvent.AXIS_Z : MotionEvent.AXIS_RX);
        ry = -stick(e, d, z ? MotionEvent.AXIS_RZ : MotionEvent.AXIS_RY);
        if (has(d, MotionEvent.AXIS_LTRIGGER) || has(d, MotionEvent.AXIS_RTRIGGER)) {
            lt = trigger(e, MotionEvent.AXIS_LTRIGGER);
            rt = trigger(e, MotionEvent.AXIS_RTRIGGER);
        } else if (has(d, MotionEvent.AXIS_BRAKE) || has(d, MotionEvent.AXIS_GAS)) {
            lt = trigger(e, MotionEvent.AXIS_BRAKE);
            rt = trigger(e, MotionEvent.AXIS_GAS);
        }                                                 // else only the L2 and R2 keys, below
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        hat = (hx < -0.5f ? LEFT : hx > 0.5f ? RIGHT : 0) | (hy < -0.5f ? UP : hy > 0.5f ? DOWN : 0);
    }

    private static boolean has(InputDevice d, int axis) {
        return d.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK) != null;
    }

    private static int stick(MotionEvent e, InputDevice d, int axis) {
        InputDevice.MotionRange r = d.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK);
        if (r == null) return 0;
        float v = e.getAxisValue(axis);
        if (Math.abs(v) <= r.getFlat()) v = 0;          // the centre the controller itself reports
        return Math.round(Math.max(-1f, Math.min(1f, v)) * 32767);
    }

    private static int trigger(MotionEvent e, int axis) {
        return Math.round(Math.max(0f, Math.min(1f, e.getAxisValue(axis))) * 255);
    }

    /** Nothing held: the controller went away. */
    synchronized void reset() {
        keys = hat = keyLt = keyRt = lt = rt = lx = ly = rx = ry = 0;
    }

    /** What to send for a packet from the page; other kinds than STATE go as they are. */
    synchronized byte[] fromPage(byte[] b) {
        if (b.length < LEN || b[0] != STATE) return b;
        System.arraycopy(b, 0, page, 0, LEN);
        return send(build());
    }

    /** The mixed state, if the controller changed it since the last packet. Else null. */
    synchronized byte[] changed() {
        byte[] next = build();
        for (int i = 3; i < LEN; i++) {
            if (next[i] != sent[i]) return send(next);
        }
        return null;
    }

    private byte[] send(byte[] out) {
        seq = (seq + 1) & 0xffff;
        Proto.put16(out, 1, seq);
        System.arraycopy(out, 0, sent, 0, LEN);
        return out;
    }

    private byte[] build() {
        int pb = Proto.u16(page, 3), plt = page[5] & 0xff, prt = page[6] & 0xff;
        int plx = (short) Proto.u16(page, 7), ply = (short) Proto.u16(page, 9);
        int prx = (short) Proto.u16(page, 11), pry = (short) Proto.u16(page, 13);
        boolean left = Math.hypot(plx, ply) >= Math.hypot(lx, ly), right = Math.hypot(prx, pry) >= Math.hypot(rx, ry);
        byte[] out = new byte[LEN];
        out[0] = STATE;
        Proto.put16(out, 3, pb | keys | hat);
        out[5] = (byte) Math.max(plt, Math.max(lt, keyLt));
        out[6] = (byte) Math.max(prt, Math.max(rt, keyRt));
        Proto.put16(out, 7, left ? plx : lx);
        Proto.put16(out, 9, left ? ply : ly);
        Proto.put16(out, 11, right ? prx : rx);
        Proto.put16(out, 13, right ? pry : ry);
        return out;
    }
}
