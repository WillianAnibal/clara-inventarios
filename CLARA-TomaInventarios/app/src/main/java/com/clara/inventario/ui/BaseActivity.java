package com.clara.inventario.ui;

import android.content.Context;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Base de todas las pantallas. Limita la "letra grande" y el "tamaño de pantalla" del sistema
 * para que los textos y botones siempre se vean completos en la TC22.
 */
public class BaseActivity extends AppCompatActivity {

    /** Ancho mínimo (dp) con el que se diseñaron las pantallas. */
    private static final int ANCHO_MINIMO_DP = 360;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(ajustar(base));
    }

    public static Context ajustar(Context base) {
        Configuration actual = base.getResources().getConfiguration();
        Configuration c = new Configuration(actual);
        boolean cambio = false;
        if (c.fontScale > 1.0f) {
            c.fontScale = 1.0f;
            cambio = true;
        }
        int sw = c.smallestScreenWidthDp;
        if (sw > 0 && sw < ANCHO_MINIMO_DP && c.densityDpi > 0) {
            float f = (float) sw / ANCHO_MINIMO_DP;
            c.densityDpi = Math.max(120, Math.round(c.densityDpi * f));
            c.smallestScreenWidthDp = ANCHO_MINIMO_DP;
            c.screenWidthDp = Math.round(c.screenWidthDp / f);
            c.screenHeightDp = Math.round(c.screenHeightDp / f);
            cambio = true;
        }
        return cambio ? base.createConfigurationContext(c) : base;
    }
}
