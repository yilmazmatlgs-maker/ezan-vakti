package com.ezanvakti.turkiye;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NativeCompass")
public class CompassPlugin extends Plugin implements SensorEventListener {

    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private Sensor accelSensor;
    private Sensor magSensor;

    private final float[] rotMatrix = new float[9];
    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];
    private boolean hasGravity = false;
    private boolean hasMag = false;

    private boolean isArMode = false;
    private float declination = 5.5f; // Turkey default, updated with lat/lng
    private float smoothSin = 0f;
    private float smoothCos = 1f;
    private boolean initialized = false;
    private long lastEmitMs = 0;

    @PluginMethod
    public void start(PluginCall call) {
        Double lat = call.getDouble("lat", 37.9);
        Double lng = call.getDouble("lng", 41.0);
        String mode = call.getString("mode", "compass");
        isArMode = "ar".equals(mode);

        try {
            GeomagneticField gf = new GeomagneticField(
                lat.floatValue(), lng.floatValue(), 500f, System.currentTimeMillis()
            );
            declination = gf.getDeclination();
        } catch (Exception ignored) {
            declination = 5.5f;
        }

        if (sensorManager == null) {
            sensorManager = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        }
        stopInternal();

        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        } else {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            if (accelSensor != null) sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            if (magSensor != null) sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_UI);
        }

        JSObject ret = new JSObject();
        ret.put("started", true);
        ret.put("declination", declination);
        call.resolve(ret);
    }

    @PluginMethod
    public void setMode(PluginCall call) {
        String mode = call.getString("mode", "compass");
        isArMode = "ar".equals(mode);
        initialized = false;
        call.resolve();
    }

    @PluginMethod
    public void stop(PluginCall call) {
        stopInternal();
        call.resolve();
    }

    private void stopInternal() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        initialized = false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        boolean gotMatrix = false;

        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
            gotMatrix = true;
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravity, 0, 3);
            hasGravity = true;
            if (hasMag) gotMatrix = SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic);
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, geomagnetic, 0, 3);
            hasMag = true;
            if (hasGravity) gotMatrix = SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic);
        }

        if (!gotMatrix) return;

        // Exact world-frame projection:
        // Flat compass: device +Y axis in world (East = R[1], North = R[4])
        // Upright AR camera: device -Z axis (rear camera) in world (East = -R[2], North = -R[5])
        double east = isArMode ? -rotMatrix[2] : rotMatrix[1];
        double north = isArMode ? -rotMatrix[5] : rotMatrix[4];

        double magAzimuthRad = Math.atan2(east, north);
        double trueAzimuthDeg = (Math.toDegrees(magAzimuthRad) + declination + 360.0) % 360.0;
        double rad = Math.toRadians(trueAzimuthDeg);

        // Smooth circular low-pass filter
        float alpha = 0.22f;
        if (!initialized) {
            smoothSin = (float) Math.sin(rad);
            smoothCos = (float) Math.cos(rad);
            initialized = true;
        } else {
            smoothSin = smoothSin + alpha * ((float) Math.sin(rad) - smoothSin);
            smoothCos = smoothCos + alpha * ((float) Math.cos(rad) - smoothCos);
        }

        long now = System.currentTimeMillis();
        if (now - lastEmitMs < 40) return; // ~25 fps
        lastEmitMs = now;

        double smoothDeg = (Math.toDegrees(Math.atan2(smoothSin, smoothCos)) + 360.0) % 360.0;

        JSObject data = new JSObject();
        data.put("heading", smoothDeg);
        data.put("accuracy", event.accuracy);
        notifyListeners("heading", data);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    protected void handleOnDestroy() {
        stopInternal();
        super.handleOnDestroy();
    }
}
