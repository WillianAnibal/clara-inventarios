package com.clara.inventario.ui;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** Indicadores de sonido y vibración para confirmar o alertar en bodega. */
public final class Aviso {

    private static ToneGenerator tono;

    private Aviso() {}

    private static synchronized ToneGenerator tono() {
        if (tono == null) {
            try {
                tono = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
            } catch (RuntimeException e) {
                tono = null;
            }
        }
        return tono;
    }

    public static void ok(Context ctx) {
        ToneGenerator t = tono();
        if (t != null) t.startTone(ToneGenerator.TONE_PROP_ACK, 150);
        vibrar(ctx, 60);
    }

    public static void error(Context ctx) {
        ToneGenerator t = tono();
        if (t != null) t.startTone(ToneGenerator.TONE_SUP_ERROR, 400);
        vibrar(ctx, 400);
    }

    public static void alerta(Context ctx) {
        ToneGenerator t = tono();
        if (t != null) t.startTone(ToneGenerator.TONE_PROP_BEEP2, 250);
        vibrar(ctx, 200);
    }

    private static void vibrar(Context ctx, long ms) {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignorado) { }
    }
}
