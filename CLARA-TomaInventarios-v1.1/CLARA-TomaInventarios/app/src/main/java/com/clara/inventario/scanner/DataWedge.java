package com.clara.inventario.scanner;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import java.util.ArrayList;

/**
 * Integración con el escáner Zebra (TC22) mediante la API de DataWedge.
 * La app crea/actualiza automáticamente su propio perfil "CLARA_Inventario":
 *  - Escáner habilitado con lectura de QR (y demás simbologías por defecto).
 *  - Salida por Intent (broadcast) hacia esta app.
 *  - Salida por teclado deshabilitada (evita que el texto caiga en otros campos).
 */
public final class DataWedge {

    public static final String PERFIL = "CLARA_Inventario";
    public static final String ACCION_LECTURA = "com.clara.inventario.ESCANEO";

    private static final String API = "com.symbol.datawedge.api.ACTION";
    private static final String EXTRA_DATOS = "com.symbol.datawedge.data_string";
    private static final String EXTRA_DATOS_LEGACY = "com.motorolasolutions.emdk.datawedge.data_string";

    private DataWedge() {}

    /** Crea y configura el perfil. Es seguro llamarlo varias veces; en equipos no Zebra no hace nada. */
    public static void configurar(Context ctx) {
        Intent crear = new Intent(API);
        crear.putExtra("com.symbol.datawedge.api.CREATE_PROFILE", PERFIL);
        ctx.sendBroadcast(crear);

        Bundle perfil = new Bundle();
        perfil.putString("PROFILE_NAME", PERFIL);
        perfil.putString("PROFILE_ENABLED", "true");
        perfil.putString("CONFIG_MODE", "UPDATE");

        Bundle app = new Bundle();
        app.putString("PACKAGE_NAME", ctx.getPackageName());
        app.putStringArray("ACTIVITY_LIST", new String[]{"*"});
        perfil.putParcelableArray("APP_LIST", new Bundle[]{app});

        ArrayList<Bundle> plugins = new ArrayList<>();

        Bundle barcode = new Bundle();
        barcode.putString("PLUGIN_NAME", "BARCODE");
        barcode.putString("RESET_CONFIG", "false");
        Bundle bProps = new Bundle();
        bProps.putString("scanner_selection", "auto");
        bProps.putString("scanner_input_enabled", "true");
        bProps.putString("decoder_qrcode", "true");
        bProps.putString("decoder_datamatrix", "true");
        bProps.putString("decoder_code128", "true");
        // Códigos de barra de productos (modo BARRA)
        bProps.putString("decoder_ean13", "true");
        bProps.putString("decoder_ean8", "true");
        bProps.putString("decoder_upca", "true");
        bProps.putString("decoder_upce0", "true");
        bProps.putString("decoder_code39", "true");
        bProps.putString("decoder_i2of5", "true");
        // Enviar el código completo (con dígito verificador y el sistema numérico de UPC-A)
        bProps.putString("decoder_upca_report_check_digit", "true");
        bProps.putString("decoder_upca_preamble", "1");
        barcode.putBundle("PARAM_LIST", bProps);
        plugins.add(barcode);

        Bundle intent = new Bundle();
        intent.putString("PLUGIN_NAME", "INTENT");
        intent.putString("RESET_CONFIG", "true");
        Bundle iProps = new Bundle();
        iProps.putString("intent_output_enabled", "true");
        iProps.putString("intent_action", ACCION_LECTURA);
        iProps.putString("intent_delivery", "2"); // 2 = Broadcast
        intent.putBundle("PARAM_LIST", iProps);
        plugins.add(intent);

        Bundle teclado = new Bundle();
        teclado.putString("PLUGIN_NAME", "KEYSTROKE");
        teclado.putString("RESET_CONFIG", "true");
        Bundle kProps = new Bundle();
        kProps.putString("keystroke_output_enabled", "false");
        teclado.putBundle("PARAM_LIST", kProps);
        plugins.add(teclado);

        perfil.putParcelableArrayList("PLUGIN_CONFIG", plugins);

        Intent set = new Intent(API);
        set.putExtra("com.symbol.datawedge.api.SET_CONFIG", perfil);
        ctx.sendBroadcast(set);
    }

    /** Activa/desactiva el láser desde un botón en pantalla (equivale al gatillo). */
    public static void gatilloSuave(Context ctx) {
        Intent i = new Intent(API);
        i.putExtra("com.symbol.datawedge.api.SOFT_SCAN_TRIGGER", "TOGGLE_SCANNING");
        ctx.sendBroadcast(i);
    }

    public static String datos(Intent i) {
        if (i == null) return null;
        String s = i.getStringExtra(EXTRA_DATOS);
        if (s == null) s = i.getStringExtra(EXTRA_DATOS_LEGACY);
        return s;
    }
}
