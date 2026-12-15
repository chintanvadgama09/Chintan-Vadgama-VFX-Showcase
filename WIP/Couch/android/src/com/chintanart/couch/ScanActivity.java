package com.chintanart.couch;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Scans the QR code on the PC's Couch page with the camera, or reads it from a photo. Returns the
 * text of a Couch link to MainActivity. Started with mode "photo", it only asks for a photo.
 */
public final class ScanActivity extends Activity implements TextureView.SurfaceTextureListener {
    static final String MODE = "mode", TEXT = "text", ERROR = "error";
    private static final String TAG = "couch";
    private static final int ASK_CAMERA = 1, PICK = 2;
    private static final int INK = 0xFF17191E, TEXT_COLOR = 0xFFECEDF0, MUTED = 0xFF8D929D, LINE = 0xFF3A3F49;

    private TextureView view;
    private TextView note;
    private boolean photoOnly;
    private HandlerThread thread;
    private Handler work;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Size size;
    private int sensor;
    private boolean opening;
    private volatile boolean done, paused;
    private byte[] frame;
    private long lastNote;
    /** Turning the phone over (landscape to the other landscape) changes nothing else: watch for it. */
    private final DisplayManager.DisplayListener turned = new DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) {
        }

        public void onDisplayRemoved(int id) {
        }

        public void onDisplayChanged(int id) {
            fitPreview();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        photoOnly = "photo".equals(getIntent().getStringExtra(MODE));
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(INK);
        if (!photoOnly) {
            view = new TextureView(this);
            view.setSurfaceTextureListener(this);
            root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            root.addView(new Aim(this), new FrameLayout.LayoutParams(-1, -1));
        }
        note = new TextView(this);
        note.setTextColor(TEXT_COLOR);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        note.setGravity(Gravity.CENTER);
        note.setText(photoOnly ? "Reading the photo" : "Point at the QR code on the PC's Couch page");
        note.setShadowLayer(dp(6), 0, 0, 0xCC000000);
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        np.topMargin = dp(18);
        np.leftMargin = np.rightMargin = dp(24);
        root.addView(note, np);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        if (!photoOnly) bar.addView(button("Choose a photo", true, new View.OnClickListener() {
            public void onClick(View v) {
                pickPhoto();
            }
        }));
        bar.addView(button("Cancel", false, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bp.bottomMargin = dp(18);
        root.addView(bar, bp);
        setContentView(root);
        hideBars();
        if (photoOnly) {
            if (state == null) pickPhoto();
        } else if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.CAMERA}, ASK_CAMERA);
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button button(String text, boolean primary, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTextColor(primary ? INK : TEXT_COLOR);
        b.setStateListAnimator(null);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(primary ? TEXT_COLOR : 0xCC17191E);
        bg.setStroke(dp(1), primary ? TEXT_COLOR : LINE);
        b.setBackground(bg);
        b.setPadding(dp(22), 0, dp(22), 0);
        b.setMinHeight(dp(46));
        b.setMinimumHeight(dp(46));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(46));
        lp.leftMargin = lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        thread = new HandlerThread("scan");
        thread.start();
        work = new Handler(thread.getLooper());
        if (view != null && view.isAvailable()) openCamera();
        ((DisplayManager) getSystemService(Context.DISPLAY_SERVICE)).registerDisplayListener(turned, null);
    }

    @Override
    protected void onPause() {
        paused = true;
        ((DisplayManager) getSystemService(Context.DISPLAY_SERVICE)).unregisterDisplayListener(turned);
        closeCamera();
        thread.quitSafely();
        thread = null;
        work = null;
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code != ASK_CAMERA) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            if (view.isAvailable()) openCamera();
        } else {
            say("Couch needs the camera to scan. Allow it in the phone's settings, or choose a photo of the code.");
        }
    }

    private void say(final String text) {
        runOnUiThread(new Runnable() {
            public void run() {
                note.setText(text);
            }
        });
    }

    // -- camera ---------------------------------------------------------------------------------

    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        openCamera();
    }

    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        fitPreview();
    }

    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        return true;
    }

    public void onSurfaceTextureUpdated(SurfaceTexture st) {
    }

    private void openCamera() {
        if (camera != null || opening || paused || work == null || done) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            String id = null;
            for (String c : cm.getCameraIdList()) {
                Integer facing = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (id == null || facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) id = c;
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) break;
            }
            if (id == null) {
                say("This phone has no camera Couch can use. Choose a photo of the code instead.");
                return;
            }
            CameraCharacteristics ch = cm.getCameraCharacteristics(id);
            Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensor = so == null ? 90 : so;
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) return;
            size = pickSize(map.getOutputSizes(ImageFormat.YUV_420_888), map.getOutputSizes(SurfaceTexture.class));
            reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                public void onImageAvailable(ImageReader r) {
                    onFrame(r);
                }
            }, work);
            opening = true;
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice c) {
                    opening = false;
                    if (paused) {
                        c.close();
                        return;
                    }
                    camera = c;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice c) {
                    opening = false;
                    c.close();
                    if (camera == c) camera = null;
                }

                @Override
                public void onError(CameraDevice c, int error) {
                    opening = false;
                    c.close();
                    if (camera == c) camera = null;
                    say("The camera isn't available right now. Close other camera apps, or choose a photo of the code.");
                }
            }, work);
        } catch (CameraAccessException | SecurityException | IllegalArgumentException e) {
            opening = false;
            Log.w(TAG, "camera", e);
            say("The camera isn't available right now. Choose a photo of the code instead.");
        }
    }

    /** About 1280x720: plenty for a QR code on a screen, and quick to read. Same size for the preview. */
    private static Size pickSize(Size[] yuv, Size[] preview) {
        Size best = yuv[0];
        long bestScore = Long.MAX_VALUE;
        for (Size s : yuv) {
            if (!Arrays.asList(preview).contains(s)) continue;
            long score = Math.abs((long) s.getWidth() * s.getHeight() - 1280L * 720) + (s.getWidth() < s.getHeight() ? 1L << 40 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }

    @SuppressWarnings("deprecation")
    private void startPreview() {
        try {
            SurfaceTexture st = view.getSurfaceTexture();
            if (st == null) return;
            st.setDefaultBufferSize(size.getWidth(), size.getHeight());
            final Surface screen = new Surface(st);
            final CameraDevice cam = camera;
            cam.createCaptureSession(Arrays.asList(screen, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    if (camera != cam) return;
                    session = s;
                    try {
                        CaptureRequest.Builder b = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        b.addTarget(screen);
                        b.addTarget(reader.getSurface());
                        b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        s.setRepeatingRequest(b.build(), null, work);
                    } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) {
                        Log.w(TAG, "preview", e);
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                    say("The camera couldn't start. Choose a photo of the code instead.");
                }
            }, work);
            runOnUiThread(new Runnable() {
                public void run() {
                    fitPreview();
                }
            });
        } catch (CameraAccessException | IllegalStateException e) {
            Log.w(TAG, "preview", e);
        }
    }

    /** Fills the screen with the picture the right way up, cropping instead of squashing it. */
    @SuppressWarnings("deprecation")
    private void fitPreview() {
        if (size == null || view == null) return;
        int vw = view.getWidth(), vh = view.getHeight();
        if (vw == 0 || vh == 0) return;
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        float cx = vw / 2f, cy = vh / 2f;
        Matrix m = new Matrix();
        if (rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270) {
            RectF screen = new RectF(0, 0, vw, vh), buffer = new RectF(0, 0, size.getHeight(), size.getWidth());
            buffer.offset(cx - buffer.centerX(), cy - buffer.centerY());
            m.setRectToRect(screen, buffer, Matrix.ScaleToFit.FILL);
            float s = Math.max((float) vh / size.getHeight(), (float) vw / size.getWidth());
            m.postScale(s, s, cx, cy);
            m.postRotate(90 * (rot - 2), cx, cy);
        } else {
            float content = sensor % 180 == 0 ? (float) size.getWidth() / size.getHeight() : (float) size.getHeight() / size.getWidth();
            float screen = (float) vw / vh;
            if (content > screen) m.setScale(content / screen, 1, cx, cy);
            else m.setScale(1, screen / content, cx, cy);
            if (rot == Surface.ROTATION_180) m.postRotate(180, cx, cy);
        }
        view.setTransform(m);
    }

    private void closeCamera() {
        if (session != null) {
            try {
                session.close();
            } catch (IllegalStateException ignored) {
                // already closed
            }
            session = null;
        }
        if (camera != null) {
            camera.close();
            camera = null;
        }
        if (reader != null) {
            reader.close();
            reader = null;
        }
    }

    /** On the work thread. Frames that come while one is being read are dropped. */
    private void onFrame(ImageReader r) {
        Image img;
        try {
            img = r.acquireLatestImage();
        } catch (IllegalStateException e) {
            return;
        }
        if (img == null) return;
        int w, h;
        try {
            if (done) return;
            w = img.getWidth();
            h = img.getHeight();
            Image.Plane y = img.getPlanes()[0];
            ByteBuffer buf = y.getBuffer();
            int stride = y.getRowStride();
            if (frame == null || frame.length != w * h) frame = new byte[w * h];
            for (int row = 0; row < h; row++) {
                buf.position(row * stride);
                buf.get(frame, row * w, w);
            }
        } catch (RuntimeException e) {
            return;
        } finally {
            img.close();
        }
        String text = Qr.read(frame, w, h, w);
        if (text != null) found(text, false);
    }

    private void found(final String text, boolean fromPhoto) {
        if (done) return;
        if (MainActivity.linkHash(text).isEmpty()) {
            long now = System.currentTimeMillis();
            if (fromPhoto || now - lastNote > 2500) {
                lastNote = now;
                say(text.contains(".apk") || text.endsWith("/app")
                        ? "That code installs the app. On the PC's Couch page, pick Anywhere and scan that code."
                        : "That QR code isn't a Couch link. Scan the code on the PC's Couch page.");
            }
            if (photoOnly && fromPhoto) failed("That QR code isn't a Couch link. Use the code on the PC's Couch page.");
            return;
        }
        done = true;
        runOnUiThread(new Runnable() {
            public void run() {
                getWindow().getDecorView().performHapticFeedback(Build.VERSION.SDK_INT >= 30
                        ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
                setResult(RESULT_OK, new Intent().putExtra(TEXT, text));
                finish();
            }
        });
    }

    private void failed(final String why) {
        runOnUiThread(new Runnable() {
            public void run() {
                setResult(RESULT_CANCELED, new Intent().putExtra(ERROR, why));
                finish();
            }
        });
    }

    // -- photos ----------------------------------------------------------------------------------

    @SuppressWarnings("deprecation")
    private void pickPhoto() {
        Intent pick;
        if (Build.VERSION.SDK_INT >= 33) {
            pick = new Intent(MediaStore.ACTION_PICK_IMAGES);    // the photo picker: no permission needed
        } else {
            pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
        }
        try {
            startActivityForResult(pick, PICK);
        } catch (ActivityNotFoundException e) {
            if (photoOnly) failed("No app on this phone can choose a photo.");
            else say("No app on this phone can choose a photo.");
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK) return;
        final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (uri == null) {
            if (photoOnly) finish();
            return;
        }
        say("Reading the photo");
        new Thread(new Runnable() {
            public void run() {
                String text = null;
                try {
                    text = readPhoto(ScanActivity.this, uri);
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    Log.w(TAG, "photo", e);
                }
                if (text != null) {
                    found(text, true);
                } else if (photoOnly) {
                    failed("No QR code found in that picture. Use a screenshot or photo of the code on the PC's Couch page.");
                } else {
                    say("No QR code found in that picture. Try another, or point the camera at the PC.");
                }
            }
        }, "photo").start();
    }

    /** The text of a QR code in a picture from the phone, or null. */
    static String readPhoto(Context c, Uri uri) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        int side = Math.max(o.outWidth, o.outHeight);
        if (side <= 0) return null;
        o = new BitmapFactory.Options();
        o.inSampleSize = 1;
        while (side / o.inSampleSize > 2048) o.inSampleSize *= 2;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            b = BitmapFactory.decodeStream(in, null, o);
        }
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        b.recycle();
        byte[] lum = new byte[w * h];
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            lum[i] = (p >>> 24) < 128 ? (byte) 255      // see-through counts as white
                    : (byte) ((((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000);
        }
        return Qr.read(lum, w, h, w);
    }

    /** Darkens all but a square in the middle, where the code should go. */
    private static final class Aim extends View {
        private final Paint shade = new Paint(), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path hole = new Path();

        Aim(Context c) {
            super(c);
            shade.setColor(0x8C000000);
            edge.setColor(Color.WHITE);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(3 * c.getResources().getDisplayMetrics().density);
            edge.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h) * 0.62f;
            float l = (w - s) / 2, t = (h - s) / 2, r = l + s, b = t + s, k = s * 0.12f, rad = s * 0.06f;
            hole.reset();
            hole.setFillType(Path.FillType.EVEN_ODD);
            hole.addRect(0, 0, w, h, Path.Direction.CW);
            hole.addRoundRect(new RectF(l, t, r, b), rad, rad, Path.Direction.CW);
            c.drawPath(hole, shade);
            c.drawLine(l, t + k, l, t + rad, edge);
            c.drawLine(l + rad, t, l + k, t, edge);
            c.drawLine(r - k, t, r - rad, t, edge);
            c.drawLine(r, t + rad, r, t + k, edge);
            c.drawLine(r, b - k, r, b - rad, edge);
            c.drawLine(r - rad, b, r - k, b, edge);
            c.drawLine(l + k, b, l + rad, b, edge);
            c.drawLine(l, b - rad, l, b - k, edge);
            c.drawArc(new RectF(l, t, l + 2 * rad, t + 2 * rad), 180, 90, false, edge);
            c.drawArc(new RectF(r - 2 * rad, t, r, t + 2 * rad), 270, 90, false, edge);
            c.drawArc(new RectF(r - 2 * rad, b - 2 * rad, r, b), 0, 90, false, edge);
            c.drawArc(new RectF(l, b - 2 * rad, l + 2 * rad, b), 90, 90, false, edge);
        }
    }
}
