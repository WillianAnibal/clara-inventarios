package com.clara.inventario.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.clara.inventario.R;
import com.clara.inventario.util.DateUtil;

import java.util.Calendar;
import java.util.Locale;

/**
 * Selector de fecha de vencimiento con tres rodillos (día, mes, año) que giran
 * como una máquina tragamonedas. Día preseleccionado: 1. Año preseleccionado: el actual.
 * Años disponibles: 2 antes del actual hasta 12 después.
 */
public final class SelectorFecha {

    public interface Elegida { void fecha(String ddMMyyyy); }

    private static final String[] MESES = {"01 ENE", "02 FEB", "03 MAR", "04 ABR", "05 MAY", "06 JUN",
            "07 JUL", "08 AGO", "09 SEP", "10 OCT", "11 NOV", "12 DIC"};
    private static final int ANIOS_ANTES = 2;
    private static final int ANIOS_DESPUES = 12;

    private SelectorFecha() {}

    /**
     * @param actual fecha que ya tiene el campo (dd/MM/yyyy) para mostrarla; si está vacía
     *               se preselecciona día 1, mes actual y año actual.
     */
    public static void mostrar(Context ctx, String actual, Elegida alGuardar) {
        Calendar hoy = Calendar.getInstance();
        int anioActual = hoy.get(Calendar.YEAR);
        int minAnio = anioActual - ANIOS_ANTES;
        int maxAnio = anioActual + ANIOS_DESPUES;

        int dia = 1, mes = hoy.get(Calendar.MONTH) + 1, anio = anioActual;
        String n = DateUtil.normalizar(actual);
        if (n != null) {
            int d = Integer.parseInt(n.substring(0, 2));
            int m = Integer.parseInt(n.substring(3, 5));
            int y = Integer.parseInt(n.substring(6, 10));
            if (y >= minAnio && y <= maxAnio) {
                dia = d;
                mes = m;
                anio = y;
            }
        }

        float dp = ctx.getResources().getDisplayMetrics().density;
        LinearLayout raiz = new LinearLayout(ctx);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setPadding((int) (12 * dp), (int) (8 * dp), (int) (12 * dp), 0);

        LinearLayout titulos = new LinearLayout(ctx);
        titulos.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout rodillos = new LinearLayout(ctx);
        rodillos.setOrientation(LinearLayout.HORIZONTAL);
        rodillos.setGravity(Gravity.CENTER);

        String[] dias = new String[31];
        for (int i = 0; i < 31; i++) dias[i] = String.format(Locale.US, "%02d", i + 1);
        NumberPicker pDia = rodillo(ctx, 1, 31, dias, dia);
        NumberPicker pMes = rodillo(ctx, 1, 12, MESES, mes);
        String[] anios = new String[maxAnio - minAnio + 1];
        for (int i = 0; i < anios.length; i++) anios[i] = String.valueOf(minAnio + i);
        NumberPicker pAnio = rodillo(ctx, 0, anios.length - 1, anios, anio - minAnio);

        agregar(ctx, titulos, rodillos, "DÍA", pDia, 1f);
        agregar(ctx, titulos, rodillos, "MES", pMes, 1.3f);
        agregar(ctx, titulos, rodillos, "AÑO", pAnio, 1.2f);
        raiz.addView(titulos);
        raiz.addView(rodillos);

        // Si el mes tiene menos días, el día se ajusta (ej. 31 → 28 en febrero)
        NumberPicker.OnValueChangeListener ajustar = (p, o, nv) -> {
            int max = diasDelMes(pMes.getValue(), minAnio + pAnio.getValue());
            if (pDia.getValue() > max) pDia.setValue(max);
            pDia.setMaxValue(max);
        };
        pMes.setOnValueChangedListener(ajustar);
        pAnio.setOnValueChangedListener(ajustar);
        ajustar.onValueChange(pMes, 0, 0);

        new AlertDialog.Builder(ctx)
                .setTitle("Fecha de vencimiento")
                .setView(raiz)
                .setPositiveButton("Guardar", (d, w) -> {
                    pDia.clearFocus();
                    pMes.clearFocus();
                    pAnio.clearFocus();
                    String f = String.format(Locale.US, "%02d/%02d/%04d",
                            pDia.getValue(), pMes.getValue(), minAnio + pAnio.getValue());
                    alGuardar.fecha(f);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private static NumberPicker rodillo(Context ctx, int min, int max, String[] textos, int valor) {
        NumberPicker p = new NumberPicker(ctx);
        p.setMinValue(min);
        p.setDisplayedValues(null);
        p.setMaxValue(max);
        p.setDisplayedValues(textos);
        p.setValue(Math.max(min, Math.min(max, valor)));
        p.setWrapSelectorWheel(true);
        p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS); // sólo girar, sin teclado
        try {
            p.setTextSize(22 * ctx.getResources().getDisplayMetrics().scaledDensity);
        } catch (Throwable ignorado) { }
        return p;
    }

    private static void agregar(Context ctx, LinearLayout titulos, LinearLayout rodillos, String titulo,
                                NumberPicker p, float peso) {
        TextView t = new TextView(ctx);
        t.setText(titulo);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(14);
        t.setTextColor(ContextCompat.getColor(ctx, R.color.verde));
        titulos.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso);
        rodillos.addView(p, lp);
    }

    private static int diasDelMes(int m, int y) {
        switch (m) {
            case 2: return ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) ? 29 : 28;
            case 4: case 6: case 9: case 11: return 30;
            default: return 31;
        }
    }
}
