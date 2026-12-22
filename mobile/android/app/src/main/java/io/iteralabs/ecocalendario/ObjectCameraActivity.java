package io.iteralabs.ecocalendario;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-app rear camera. No image files, camera intents, audio capture or network clients. */
public final class ObjectCameraActivity extends Activity implements TextureView.SurfaceTextureListener {
    static final String QUERY = "query", LABEL = "label";
    private boolean label;
    static final int UNAVAILABLE = RESULT_FIRST_USER;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private CameraDevice device;
    private Surface surface;
    private TextureView preview;
    private Button analyze;
    private TextView status;
    private boolean running, busy, opening;
    private int generation;
    private int rotation;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            // A 180° rotation need not resize the window or recreate this Activity.
            if (running && !busy && preview.isAvailable() && rotation != displayRotation()) {
                close();
                open();
            }
        }
    };

    private int displayRotation() {
        return getWindowManager().getDefaultDisplay().getRotation() * 90;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        label = getIntent().getBooleanExtra(LABEL,false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root = MainActivity.readableColumn(this);
        setContentView(root, new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        MainActivity.fitSafeArea(this,root);
        int inset = Math.round(16 * getResources().getDisplayMetrics().density);
        boolean landscape = getResources().getConfiguration().orientation
            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (landscape) root.setOrientation(LinearLayout.HORIZONTAL);
        preview = new TextureView(this) {
            @Override protected void onMeasure(int width, int height) {
                int side = Math.min(MeasureSpec.getSize(width), MeasureSpec.getSize(height));
                setMeasuredDimension(side,side);
            }
        };
        preview.setSurfaceTextureListener(this);
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout viewfinder = new FrameLayout(this);
        viewfinder.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        if (label) {
            View frame = new View(this) {
                final android.graphics.Paint edge = new android.graphics.Paint();
                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    int size = Math.min(getWidth(),getHeight());
                    android.graphics.Rect rect = LabelOcr.region(size);
                    rect.offset((getWidth()-size)/2,(getHeight()-size)/2);
                    edge.setColor(0x88000000);
                    canvas.drawRect(0,0,getWidth(),rect.top,edge);
                    canvas.drawRect(0,rect.bottom,getWidth(),getHeight(),edge);
                    canvas.drawRect(0,rect.top,rect.left,rect.bottom,edge);
                    canvas.drawRect(rect.right,rect.top,getWidth(),rect.bottom,edge);
                    edge.setColor(0xffffffff);
                    edge.setStyle(android.graphics.Paint.Style.STROKE);
                    edge.setStrokeWidth(5);
                    canvas.drawRect(rect,edge);
                    edge.setStyle(android.graphics.Paint.Style.FILL);
                }
            };
            frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            viewfinder.addView(frame,new FrameLayout.LayoutParams(-1,-1));
        }
        root.addView(viewfinder,landscape ? new LinearLayout.LayoutParams(0,-1,1)
            : new LinearLayout.LayoutParams(-1,0,1));

        ScrollView controls = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(inset, inset, inset, inset);
        controls.addView(panel);
        status = new TextView(this);
        status.setText(label ? "Centra un solo codice nella fascia. Controlla le avvertenze sull’etichetta. La foto viene letta qui, senza salvarla."
                : "Centra un solo oggetto. L’IA sul dispositivo può sbagliare. Verifica sempre materiale e condizioni.");
        status.setTextSize(15);
        status.setTextColor(0xFF152F2C);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(status);
        analyze = new Button(this);
        analyze.setAllCaps(false);
        analyze.setText(label ? "Leggi codice" : "Analizza oggetto");
        analyze.setEnabled(false);
        analyze.setOnClickListener(v -> analyze());
        panel.addView(analyze);
        Button cancel = new Button(this, null, android.R.attr.borderlessButtonStyle);
        cancel.setText(label ? "Scrivi a mano" : "Torna alla ricerca");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> finish());
        panel.addView(cancel);
        root.addView(controls,landscape ? new LinearLayout.LayoutParams(0,-1,0.86f)
            : new LinearLayout.LayoutParams(-1,0,0.65f));
    }

    @Override protected void onResume() {
        super.onResume();
        running = true;
        getSystemService(DisplayManager.class).registerDisplayListener(displayListener,null);
        if (preview.isAvailable()) open();
    }

    @Override protected void onPause() {
        running = false;
        getSystemService(DisplayManager.class).unregisterDisplayListener(displayListener);
        close();
        super.onPause();
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void close() {
        generation++;
        opening = false;
        analyze.setEnabled(false);
        if (device != null) { device.close(); device = null; }
        if (surface != null) { surface.release(); surface = null; }
    }

    private void unavailable() {
        close();
        setResult(UNAVAILABLE);
        finish();
    }

    private void open() {
        if (!running || opening || busy || device != null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            unavailable();
            return;
        }
        try {
            CameraManager manager = getSystemService(CameraManager.class);
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics info = manager.getCameraCharacteristics(id);
                if (!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(info.get(CameraCharacteristics.LENS_FACING))) continue;
                Size chosen = null;
                int targetWidth = label ? 1920 : 960;
                for (Size s : info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(SurfaceTexture.class)) {
                    if (s.getWidth() > 1920 || s.getHeight() > 1080) continue;
                    if (chosen == null || Math.abs(s.getWidth()-targetWidth) < Math.abs(chosen.getWidth()-targetWidth)) chosen = s;
                }
                if (chosen == null) continue;
                SurfaceTexture texture = preview.getSurfaceTexture();
                texture.setDefaultBufferSize(chosen.getWidth(),chosen.getHeight());
                surface = new Surface(texture);
                rotation = displayRotation();
                int angle = (info.get(CameraCharacteristics.SENSOR_ORIENTATION) - rotation + 360) % 360;
                int width = preview.getWidth(), height = preview.getHeight();
                float w = angle % 180 == 0 ? chosen.getWidth() : chosen.getHeight();
                float h = angle % 180 == 0 ? chosen.getHeight() : chosen.getWidth();
                float zoom = Math.max(width/w, height/h);
                Matrix transform = new Matrix();
                transform.setRotate(-rotation, width/2f, height/2f);
                boolean swapped = rotation % 180 != 0;
                transform.postScale(zoom*w/(swapped ? height : width),zoom*h/(swapped ? width : height),width/2f,height/2f);
                preview.setTransform(transform);
                opening = true;
                int ticket = generation;
                manager.openCamera(id, new CameraDevice.StateCallback() {
                    @Override public void onOpened(CameraDevice camera) {
                        if (ticket != generation) { camera.close(); return; }
                        opening = false;
                        device = camera;
                        startPreview(ticket);
                    }
                    @Override public void onDisconnected(CameraDevice camera) { releaseCamera(camera); }
                    @Override public void onError(CameraDevice camera, int code) { releaseCamera(camera); }
                    private void releaseCamera(CameraDevice camera) {
                        camera.close();
                        if (ticket == generation) unavailable();
                    }
                }, null);
                return;
            }
        } catch (CameraAccessException | RuntimeException ignored) {
            // Access revoked, camera busy or not supported.
        }
        unavailable();
    }

    private void startPreview(int ticket) {
        try {
            CaptureRequest.Builder request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            device.createCaptureSession(Collections.singletonList(surface), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (ticket != generation) { session.close(); return; }
                    try {
                        session.setRepeatingRequest(request.build(),null,null);
                    } catch (CameraAccessException | RuntimeException error) { unavailable(); }
                }
                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    if (ticket == generation) unavailable();
                }
            }, null);
        } catch (CameraAccessException | RuntimeException error) { unavailable(); }
    }

    private String objectQuery(int[] pixels) throws IOException {
        if (!CameraGuide.hasDetail(pixels)) return null;
        try (var weights = getAssets().open("mobilenet.weights");
             var objects = getAssets().open("waste-head.weights")) {
            return CameraGuide.recognize(MobileNet.classify(weights,pixels),new WasteHead(objects));
        }
    }

    private void analyze() {
        if (busy || device == null || !preview.isAvailable()) return;
        busy = true;
        status.setText("Analisi sul dispositivo…");
        int size = label ? LabelOcr.SIZE : MobileNet.SIZE;
        int[] pixels = new int[size*size];
        // TextureView returns the same transformed square that the user frames.
        Bitmap frame = null;
        try {
            frame = preview.getBitmap(size,size);
            if (frame == null) { unavailable(); return; }
            frame.getPixels(pixels,0,size,0,0,size,size);
        } catch (RuntimeException error) {
            unavailable();
            return;
        } finally {
            if (frame != null) frame.recycle();
        }
        close();
        worker.execute(() -> {
            try {
                String query = label ? LabelOcr.read(pixels,Packaging.rules(this)) : objectQuery(pixels);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setResult(RESULT_OK,new Intent().putExtra(QUERY,query));
                    finish();
                });
            } catch (IOException | RuntimeException | LinkageError error) {
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) unavailable(); });
            } finally { java.util.Arrays.fill(pixels,0); }
        });
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h) { open(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h) { close(); open(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { close(); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {
        if (device != null && !busy) analyze.setEnabled(true);
    }
}
