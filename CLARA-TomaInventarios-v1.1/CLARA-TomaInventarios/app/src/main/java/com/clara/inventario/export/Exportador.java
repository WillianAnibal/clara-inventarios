package com.clara.inventario.export;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import com.clara.inventario.db.Item;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Genera los archivos .xlsx y .csv de una toma y los guarda:
 *  1) en la memoria del teléfono: carpeta "Descargas/CLARA_Inventarios" (visible en el administrador de archivos), y
 *  2) en una carpeta interna de la app, desde donde se comparten por Gmail, WhatsApp, etc.
 * No requiere Internet.
 */
public final class Exportador {

    public static final String CARPETA = "CLARA_Inventarios";
    public static final String MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String MIME_CSV = "text/csv";

    private Exportador() {}

    public static class Resultado {
        public File xlsx;
        public File csv;
        public String nombreBase;
        public String rutaVisible; // ruta descriptiva para el usuario
    }

    public static Resultado exportar(Context ctx, long sesionId) throws IOException {
        Repo repo = new Repo(ctx);
        Sesion s = repo.sesion(sesionId);
        if (s == null) throw new IOException("No se encontró la toma de inventario.");
        List<Item> items = repo.itemsParaExportar(sesionId);
        String base = (s.archivo != null && !s.archivo.isEmpty()) ? s.archivo : Reporte.nombreArchivo(s);

        File dir = new File(ctx.getFilesDir(), "exportados");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("No se pudo crear la carpeta de exportación.");
        Resultado r = new Resultado();
        r.nombreBase = base;
        r.xlsx = new File(dir, base + ".xlsx");
        r.csv = new File(dir, base + ".csv");
        try (OutputStream os = new FileOutputStream(r.xlsx)) {
            Reporte.escribirXlsx(s, items, os);
        }
        try (OutputStream os = new FileOutputStream(r.csv)) {
            Reporte.escribirCsv(s, items, os);
        }
        guardarEnDescargas(ctx, r.xlsx, MIME_XLSX, CARPETA);
        guardarEnDescargas(ctx, r.csv, MIME_CSV, CARPETA);
        r.rutaVisible = "Descargas/" + CARPETA + "/" + base + ".xlsx";
        return r;
    }

    /**
     * Copia un archivo a Descargas/&lt;subcarpeta&gt; usando MediaStore (Android 10+).
     * Si ya existe un archivo con el mismo nombre creado por esta app, se sobrescribe.
     */
    public static Uri guardarEnDescargas(Context ctx, File origen, String mime, String subcarpeta) throws IOException {
        ContentResolver cr = ctx.getContentResolver();
        String relativo = Environment.DIRECTORY_DOWNLOADS + "/" + subcarpeta + "/";
        Uri coleccion = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);

        Uri destino = null;
        try (Cursor c = cr.query(coleccion, new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                new String[]{relativo, origen.getName()}, null)) {
            if (c != null && c.moveToFirst()) {
                destino = Uri.withAppendedPath(coleccion, String.valueOf(c.getLong(0)));
            }
        } catch (Exception ignorado) {
            destino = null;
        }

        if (destino == null) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, origen.getName());
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, relativo);
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            destino = cr.insert(coleccion, cv);
            if (destino == null) throw new IOException("No se pudo crear el archivo en Descargas.");
        }

        try (OutputStream os = cr.openOutputStream(destino, "wt");
             InputStream is = new java.io.FileInputStream(origen)) {
            if (os == null) throw new IOException("No se pudo escribir en Descargas.");
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        }
        ContentValues fin = new ContentValues();
        fin.put(MediaStore.MediaColumns.IS_PENDING, 0);
        try {
            cr.update(destino, fin, null, null);
        } catch (Exception ignorado) {
            // ya estaba publicado
        }
        return destino;
    }
}
