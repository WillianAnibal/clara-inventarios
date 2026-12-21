package com.clara.inventario.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.export.Exportador;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Respaldos locales de la base de datos (no necesitan Internet).
 * Cada respaldo se guarda en dos lugares:
 *  - Descargas/CLARA_Inventarios/Respaldos (visible y copiable a una PC), y
 *  - una carpeta privada de la app.
 * Los respaldos nunca se borran automáticamente.
 */
public final class Respaldo {

    public static final String SUBCARPETA = Exportador.CARPETA + "/Respaldos";
    private static final String PREFS = "respaldo";
    private static final String K_ULTIMO = "ultimo_auto";

    private Respaldo() {}

    public static File carpetaInterna(Context ctx) {
        File base = ctx.getExternalFilesDir("respaldos");
        if (base == null) base = new File(ctx.getFilesDir(), "respaldos");
        //noinspection ResultOfMethodCallIgnored
        base.mkdirs();
        return base;
    }

    /** Crea un respaldo y devuelve el archivo interno generado. */
    public static synchronized File crear(Context ctx, String motivo) throws IOException {
        File db = ctx.getDatabasePath(DbHelper.NOMBRE);
        if (!db.exists()) throw new IOException("Aún no hay datos para respaldar.");
        // Asegura que todo esté escrito en el archivo principal
        try (Cursor c = DbHelper.get(ctx).getWritableDatabase().rawQuery("PRAGMA wal_checkpoint(FULL)", null)) {
            c.moveToFirst();
        } catch (Exception ignorado) { }

        String nombre = "CLARA_respaldo_" + DateUtil.marcaRespaldo(System.currentTimeMillis())
                + (motivo == null || motivo.isEmpty() ? "" : "_" + motivo) + ".db";
        File destino = new File(carpetaInterna(ctx), nombre);
        copiar(db, destino);
        try {
            Exportador.guardarEnDescargas(ctx, destino, "application/octet-stream", SUBCARPETA);
        } catch (Exception ignorado) {
            // Si Descargas no está disponible queda al menos la copia interna
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(K_ULTIMO, System.currentTimeMillis()).apply();
        return destino;
    }

    /** Respaldo automático: como máximo uno cada 24 horas al abrir la app. */
    public static void automatico(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long ultimo = p.getLong(K_ULTIMO, 0);
        if (System.currentTimeMillis() - ultimo < 24L * 3600 * 1000) return;
        try {
            if (ctx.getDatabasePath(DbHelper.NOMBRE).exists()) crear(ctx, "auto");
        } catch (Exception ignorado) { }
    }

    public static File[] listar(Context ctx) {
        File[] f = carpetaInterna(ctx).listFiles((d, n) -> n.endsWith(".db"));
        if (f == null) return new File[0];
        Arrays.sort(f, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return f;
    }

    public static void restaurarDesdeArchivo(Context ctx, File origen) throws IOException {
        try (InputStream is = new FileInputStream(origen)) {
            restaurar(ctx, is);
        }
    }

    public static void restaurarDesdeUri(Context ctx, Uri uri) throws IOException {
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IOException("No se pudo abrir el archivo.");
            restaurar(ctx, is);
        }
    }

    /** Valida el respaldo, guarda una copia de seguridad de los datos actuales y lo restaura. */
    private static synchronized void restaurar(Context ctx, InputStream is) throws IOException {
        File temp = new File(ctx.getCacheDir(), "restaurar.db");
        try (OutputStream os = new FileOutputStream(temp)) {
            copiar(is, os);
        }
        if (!esRespaldoValido(temp)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException("El archivo elegido no es un respaldo válido de CLARA.");
        }
        // Antes de reemplazar, respaldar lo que hay ahora (nunca se pierde información)
        try { crear(ctx, "antes_de_restaurar"); } catch (Exception ignorado) { }

        DbHelper.cerrar();
        File db = ctx.getDatabasePath(DbHelper.NOMBRE);
        for (String suf : new String[]{"-wal", "-shm", "-journal"}) {
            //noinspection ResultOfMethodCallIgnored
            new File(db.getPath() + suf).delete();
        }
        copiar(temp, db);
        //noinspection ResultOfMethodCallIgnored
        temp.delete();
        DbHelper.get(ctx).getWritableDatabase(); // reabrir
    }

    private static boolean esRespaldoValido(File f) {
        SQLiteDatabase db = null;
        try {
            db = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('catalogo','sesion','item')", null)) {
                return c.moveToFirst() && c.getInt(0) == 3;
            }
        } catch (Exception e) {
            return false;
        } finally {
            if (db != null) db.close();
        }
    }

    private static void copiar(File a, File b) throws IOException {
        try (InputStream is = new FileInputStream(a); OutputStream os = new FileOutputStream(b)) {
            copiar(is, os);
        }
    }

    private static void copiar(InputStream is, OutputStream os) throws IOException {
        byte[] buf = new byte[32 * 1024];
        int n;
        while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        os.flush();
    }
}
