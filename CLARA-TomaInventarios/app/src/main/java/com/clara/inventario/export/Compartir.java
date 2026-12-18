package com.clara.inventario.export;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.ArrayList;

/**
 * Envío de los archivos. Orden de opciones solicitado:
 * 1) Gmail, 2) WhatsApp, 3) otras aplicaciones.
 */
public final class Compartir {

    public static final String GMAIL = "com.google.android.gm";
    public static final String WHATSAPP = "com.whatsapp";
    public static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";

    private Compartir() {}

    public interface AlTerminar { void listo(); }

    /** Muestra las opciones de envío. {@code alTerminar} se llama al elegir o cancelar. */
    public static void elegirYEnviar(Activity act, Exportador.Resultado r, AlTerminar alTerminar) {
        String[] opciones = {
                "1. Gmail (correo)",
                "2. WhatsApp",
                "3. Otras aplicaciones",
        };
        new AlertDialog.Builder(act)
                .setTitle("¿Cómo desea enviar el archivo?")
                .setItems(opciones, (d, which) -> {
                    if (which == 0) enviarGmail(act, r);
                    else if (which == 1) enviarWhatsApp(act, r);
                    else enviarOtras(act, r);
                    if (alTerminar != null) alTerminar.listo();
                })
                .setNegativeButton("Cancelar", (d, w) -> { if (alTerminar != null) alTerminar.listo(); })
                .setOnCancelListener(d -> { if (alTerminar != null) alTerminar.listo(); })
                .show();
    }

    private static Uri uri(Activity act, File f) {
        return FileProvider.getUriForFile(act, act.getPackageName() + ".archivos", f);
    }

    private static boolean instalada(Activity act, String paquete) {
        try {
            act.getPackageManager().getPackageInfo(paquete, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static Intent base(Activity act, Exportador.Resultado r, boolean incluirCsv) {
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(uri(act, r.xlsx));
        if (incluirCsv && r.csv != null && r.csv.exists()) uris.add(uri(act, r.csv));
        Intent i;
        if (uris.size() == 1) {
            i = new Intent(Intent.ACTION_SEND);
            i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        ClipData clip = ClipData.newRawUri(r.nombreBase, uris.get(0));
        for (int k = 1; k < uris.size(); k++) clip.addItem(new ClipData.Item(uris.get(k)));
        i.setClipData(clip);
        i.setType(uris.size() == 1 ? Exportador.MIME_XLSX : "*/*");
        i.putExtra(Intent.EXTRA_SUBJECT, "Toma de inventario " + r.nombreBase);
        i.putExtra(Intent.EXTRA_TEXT, "Se adjunta la toma de inventario " + r.nombreBase
                + " generada con CLARA Toma de inventarios.");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }

    public static void enviarGmail(Activity act, Exportador.Resultado r) {
        if (!instalada(act, GMAIL)) {
            Toast.makeText(act, "Gmail no está instalado. Elija otra aplicación.", Toast.LENGTH_LONG).show();
            enviarOtras(act, r);
            return;
        }
        Intent i = base(act, r, true);
        i.setPackage(GMAIL);
        lanzar(act, i, r);
    }

    public static void enviarWhatsApp(Activity act, Exportador.Resultado r) {
        String paquete = instalada(act, WHATSAPP) ? WHATSAPP : (instalada(act, WHATSAPP_BUSINESS) ? WHATSAPP_BUSINESS : null);
        if (paquete == null) {
            Toast.makeText(act, "WhatsApp no está instalado. Elija otra aplicación.", Toast.LENGTH_LONG).show();
            enviarOtras(act, r);
            return;
        }
        // WhatsApp envía mejor un solo documento: se manda el Excel.
        Intent i = base(act, r, false);
        i.setPackage(paquete);
        lanzar(act, i, r);
    }

    public static void enviarOtras(Activity act, Exportador.Resultado r) {
        Intent i = base(act, r, true);
        try {
            act.startActivity(Intent.createChooser(i, "Enviar inventario con…"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(act, "No hay aplicaciones para compartir.", Toast.LENGTH_LONG).show();
        }
    }

    private static void lanzar(Activity act, Intent i, Exportador.Resultado r) {
        try {
            act.startActivity(i);
        } catch (ActivityNotFoundException e) {
            enviarOtras(act, r);
        }
    }
}
