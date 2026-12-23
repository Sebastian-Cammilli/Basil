package it.banta.basil;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Full-screen barcode scanner: Camera2 preview + Barcode decoder on the luminance plane.
 * Returns the code in the "code" extra. "Type the number" is always available as a fallback.
 */
public class ScanActivity extends Activity {
    static final int REQ_CAMERA = 71;

    TextureView preview;
    TextView status;
    CameraDevice camera;
    CameraCaptureSession session;
    ImageReader reader;
    HandlerThread thread;
    Handler bg;
    Size size = new Size(1280, 720);
    volatile boolean busy, done;
    String lastCode;
    boolean torch;
    CaptureRequest.Builder request;
    android.graphics.Rect activeArray; // sensor area, for tap-to-focus
    long lastDecode;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try { Prefs.ensureData(this); } catch (Exception ignored) { }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setFitsSystemWindows(true);
        preview = new TextureView(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        preview.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP) { focusAt(e.getX() / v.getWidth(), e.getY() / v.getHeight()); v.performClick(); }
                return true;
            }
        });
        root.addView(new Guide(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        bar.setPadding(dp(16), dp(16), dp(16), dp(24));
        status = text(Tr.t("Point the camera at the barcode"), 16);
        bar.addView(status);
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.CENTER);
        TextView type = button(Tr.t("Type the number"));
        type.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { typeCode(); } });
        TextView light = button("🔦");
        light.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { toggleTorch(); } });
        TextView close = button("✕");
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { setResult(RESULT_CANCELED); finish(); } });
        btns.addView(close); btns.addView(type); btns.addView(light);
        bar.addView(btns);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bar, lp);
        setContentView(root);
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(4, 0, 1, Color.BLACK);
        return t;
    }

    TextView button(String s) {
        TextView t = text(s, 16);
        t.setPadding(dp(18), dp(12), dp(18), dp(12));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0x66000000); g.setCornerRadius(dp(24)); g.setStroke(dp(1), 0x88FFFFFF);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(6), dp(12), dp(6), 0);
        t.setLayoutParams(lp);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] res) {
        if (code != REQ_CAMERA) return;
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) start();
        else { status.setText(Tr.t("Camera access is off. You can type the number instead.")); }
    }

    @Override
    protected void onPause() {
        stop();
        super.onPause();
    }

    /** Fold/unfold, split screen or a resized window: the view changes size, so the crop must be worked out again. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        preview.post(new Runnable() { public void run() { if (size != null) transform(); } });
    }

    void start() {
        if (thread != null) return;
        thread = new HandlerThread("scan");
        thread.start();
        bg = new Handler(thread.getLooper());
        if (preview.isAvailable()) open();
        else preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(); }
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { transform(); }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
            public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
    }

    void stop() {
        try { if (session != null) session.close(); } catch (Exception ignored) { }
        try { if (camera != null) camera.close(); } catch (Exception ignored) { }
        try { if (reader != null) reader.close(); } catch (Exception ignored) { }
        session = null; camera = null; reader = null;
        if (thread != null) { thread.quitSafely(); thread = null; bg = null; }
    }

    void open() {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String c : cm.getCameraIdList()) {
                Integer facing = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) { id = c; break; }
            }
            if (id == null) { status.setText(Tr.t("No back camera found. You can type the number instead.")); return; }
            StreamConfigurationMap map = cm.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            activeArray = cm.getCameraCharacteristics(id).get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (map != null) size = pick(map.getOutputSizes(ImageFormat.YUV_420_888));
            reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                public void onImageAvailable(ImageReader r) { frame(r); }
            }, bg);
            cm.openCamera(id, new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice c) { camera = c; session(); }
                public void onDisconnected(CameraDevice c) { c.close(); camera = null; }
                public void onError(CameraDevice c, int e) { c.close(); camera = null; fail(); }
            }, bg);
        } catch (SecurityException e) {
            fail();
        } catch (Exception e) {
            fail();
        }
    }

    /** A 16:9 size near 1280×720: enough detail for barcodes, cheap to scan. */
    static Size pick(Size[] sizes) {
        if (sizes == null || sizes.length == 0) return new Size(1280, 720);
        Size best = sizes[0];
        double bestScore = 1e18;
        for (Size s : sizes) {
            double score = Math.abs(s.getWidth() * s.getHeight() - 1280 * 720) + (Math.abs(s.getWidth() * 9 - s.getHeight() * 16) > 32 ? 5e5 : 0);
            if (score < bestScore) { bestScore = score; best = s; }
        }
        return best;
    }

    void fail() {
        runOnUiThread(new Runnable() { public void run() { status.setText(Tr.t("Camera unavailable. You can type the number instead.")); } });
    }

    void session() {
        try {
            SurfaceTexture st = preview.getSurfaceTexture();
            st.setDefaultBufferSize(size.getWidth(), size.getHeight());
            final Surface view = new Surface(st);
            request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(view);
            request.addTarget(reader.getSurface());
            request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Arrays.asList(view, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                public void onConfigured(CameraCaptureSession s) {
                    session = s;
                    try { s.setRepeatingRequest(request.build(), null, bg); } catch (Exception e) { fail(); }
                    runOnUiThread(new Runnable() { public void run() { transform(); } });
                }
                public void onConfigureFailed(CameraCaptureSession s) { fail(); }
            }, bg);
        } catch (Exception e) { fail(); }
    }

    /** Centre-crop the landscape camera buffer into the (usually portrait) view without stretching. */
    void transform() {
        int vw = preview.getWidth(), vh = preview.getHeight();
        if (vw == 0 || vh == 0 || size == null) return;
        int rot = getWindowManager().getDefaultDisplay().getRotation();
        boolean portrait = rot == Surface.ROTATION_0 || rot == Surface.ROTATION_180;
        float bw = portrait ? size.getHeight() : size.getWidth(), bh = portrait ? size.getWidth() : size.getHeight();
        float s = Math.max(vw / bw, vh / bh);
        Matrix m = new Matrix();
        m.setScale(bw * s / vw, bh * s / vh, vw / 2f, vh / 2f);
        if (rot == Surface.ROTATION_90 || rot == Surface.ROTATION_270) {
            RectF v = new RectF(0, 0, vw, vh), buf = new RectF(0, 0, vh, vw);
            buf.offset(v.centerX() - buf.centerX(), v.centerY() - buf.centerY());
            m = new Matrix();
            m.setRectToRect(v, buf, Matrix.ScaleToFit.FILL);
            float sc = Math.max((float) vh / size.getHeight(), (float) vw / size.getWidth());
            m.postScale(sc, sc, v.centerX(), v.centerY());
            m.postRotate(90 * (rot - 2), v.centerX(), v.centerY());
        }
        preview.setTransform(m);
    }

    void frame(ImageReader r) {
        Image img = null;
        try {
            img = r.acquireLatestImage();
            if (img == null || busy || done) return;
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastDecode < 100) return; // ~10 decodes a second is plenty and keeps the phone cool
            lastDecode = now;
            busy = true;
            Image.Plane p = img.getPlanes()[0];
            ByteBuffer buf = p.getBuffer();
            int w = img.getWidth(), h = img.getHeight(), stride = p.getRowStride();
            // only the guide's part of the frame: in portrait the guide spans the middle ~80% of the sensor rows
            int top = h / 10, rows = h - 2 * top;
            byte[] y = new byte[Math.min(Math.max(0, buf.remaining() - top * stride), stride * rows)];
            buf.position(Math.min(buf.limit(), top * stride));
            buf.get(y);
            h = Math.min(rows, y.length / Math.max(1, stride));
            img.close();
            img = null;
            String code = Barcode.decode(y, w, h, stride);
            if (code != null && code.equals(lastCode)) found(code); // same code on two frames in a row
            lastCode = code;
        } catch (Exception ignored) {
        } finally {
            if (img != null) img.close();
            busy = false;
        }
    }

    void found(final String code) {
        if (done) return;
        done = true;
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) { }
        runOnUiThread(new Runnable() {
            public void run() {
                setResult(RESULT_OK, new Intent().putExtra("code", code));
                finish();
            }
        });
    }

    /**
     * Tap-to-focus: one auto-focus run on the tapped spot (the sensor is landscape, the view usually portrait), then back
     * to continuous focus. fx, fy = tap position as a fraction of the view.
     */
    void focusAt(float fx, float fy) {
        if (session == null || request == null || activeArray == null) return;
        try {
            int rot = getWindowManager().getDefaultDisplay().getRotation();
            float sx = fx, sy = fy;
            if (rot == Surface.ROTATION_0) { sx = fy; sy = 1 - fx; }
            else if (rot == Surface.ROTATION_180) { sx = 1 - fy; sy = fx; }
            else if (rot == Surface.ROTATION_270) { sx = 1 - fx; sy = 1 - fy; }
            int cx = activeArray.left + Math.round(sx * activeArray.width()), cy = activeArray.top + Math.round(sy * activeArray.height());
            int half = Math.max(50, activeArray.width() / 10);
            android.graphics.Rect r = new android.graphics.Rect(Math.max(activeArray.left, cx - half), Math.max(activeArray.top, cy - half),
                    Math.min(activeArray.right, cx + half), Math.min(activeArray.bottom, cy + half));
            android.hardware.camera2.params.MeteringRectangle[] m = {new android.hardware.camera2.params.MeteringRectangle(r, android.hardware.camera2.params.MeteringRectangle.METERING_WEIGHT_MAX - 1)};
            session.stopRepeating();
            request.set(CaptureRequest.CONTROL_AF_REGIONS, m);
            request.set(CaptureRequest.CONTROL_AE_REGIONS, m);
            request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO);
            request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START);
            session.capture(request.build(), null, bg);
            request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
            session.setRepeatingRequest(request.build(), null, bg);
            status.setText(Tr.t("Focusing…"));
            preview.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            // back to continuous focus after a few seconds, keeping the region
            bg.postDelayed(new Runnable() {
                public void run() {
                    try {
                        request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        session.setRepeatingRequest(request.build(), null, bg);
                    } catch (Exception ignored) { }
                    runOnUiThread(new Runnable() { public void run() { if (!done) status.setText(Tr.t("Point the camera at the barcode")); } });
                }
            }, 3000);
        } catch (Exception ignored) { }
    }

    void toggleTorch() {
        if (session == null || request == null) return;
        torch = !torch;
        try {
            request.set(CaptureRequest.FLASH_MODE, torch ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            session.setRepeatingRequest(request.build(), null, bg);
        } catch (Exception ignored) { }
    }

    void typeCode() {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHint("8001234567890");
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e);
        new android.app.AlertDialog.Builder(this).setTitle(Tr.t("Type the barcode number")).setView(box)
                .setPositiveButton(Tr.t("Done"), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String c = Barcode.normalise(e.getText().toString());
                        if (c == null) { status.setText(Tr.t("That number isn't a valid barcode (check the digits).")); return; }
                        done = true;
                        setResult(RESULT_OK, new Intent().putExtra("code", c));
                        finish();
                    }
                }).setNegativeButton(Tr.t("Cancel"), null).show();
    }

    /** Frame guide in the middle of the screen. */
    static final class Guide extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Guide(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), gw = w * 0.8f, gh = Math.min(h * 0.22f, gw * 0.5f);
            RectF r = new RectF((w - gw) / 2, (h - gh) / 2, (w + gw) / 2, (h + gh) / 2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x77000000);
            c.drawRect(0, 0, w, r.top, p);
            c.drawRect(0, r.bottom, w, h, p);
            c.drawRect(0, r.top, r.left, r.bottom, p);
            c.drawRect(r.right, r.top, w, r.bottom, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(getResources().getDisplayMetrics().density * 3);
            p.setColor(0xFFFFFFFF);
            c.drawRoundRect(r, 24, 24, p);
            p.setColor(0xAAFF5252);
            p.setStrokeWidth(getResources().getDisplayMetrics().density * 2);
            c.drawLine(r.left + 20, h / 2, r.right - 20, h / 2, p);
        }
    }
}
