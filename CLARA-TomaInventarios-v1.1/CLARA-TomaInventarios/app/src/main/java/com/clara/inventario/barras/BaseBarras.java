package com.clara.inventario.barras;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import android.net.Uri;

import com.clara.inventario.db.DbHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Base local de códigos de barra (funciona sin Internet).
 * Se actualiza desde un Excel en Google Drive (o desde un archivo del teléfono).
 */
public final class BaseBarras {

    public static final String ENLACE_INICIAL =
            "https://docs.google.com/spreadsheets/d/1zK8TdzdnoMJ4WoWvnoUP3cDVKOgAItr2/edit?usp=sharing&ouid=110865098466495831179&rtpof=true&sd=true";

    private static final String PREFS = "barras";
    private static final String K_ENLACE = "enlace";
    private static final String K_FECHA = "ultima_actualizacion";
    private static final String K_ORIGEN = "origen";

    private BaseBarras() {}

    public static final class Producto {
        public String artCodigo, artDescripcion, preCodigo, preDescripcion;

        @Override
        public String toString() {
            return artCodigo + " · " + artDescripcion + "\n" + preDescripcion;
        }
    }

    public interface Progreso { void mensaje(String texto); }

    // ------------------------------------------------------------------ configuración

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String enlace(Context c) {
        return prefs(c).getString(K_ENLACE, ENLACE_INICIAL);
    }

    public static void guardarEnlace(Context c, String enlace) {
        prefs(c).edit().putString(K_ENLACE, enlace.trim()).apply();
    }

    public static long ultimaActualizacion(Context c) {
        return prefs(c).getLong(K_FECHA, 0);
    }

    public static String origen(Context c) {
        return prefs(c).getString(K_ORIGEN, "");
    }

    /** Extrae el identificador de un enlace de Google Drive / Google Sheets. */
    public static String idDrive(String enlace) {
        if (enlace == null) return null;
        Matcher m = Pattern.compile("/d/([A-Za-z0-9_-]{15,})").matcher(enlace);
        if (m.find()) return m.group(1);
        m = Pattern.compile("[?&]id=([A-Za-z0-9_-]{15,})").matcher(enlace);
        if (m.find()) return m.group(1);
        return null;
    }

    public static boolean enlaceValido(String enlace) {
        if (enlace == null) return false;
        String e = enlace.trim();
        return idDrive(e) != null || e.startsWith("https://") || e.startsWith("http://");
    }

    // ------------------------------------------------------------------ consultas

    public static int cantidad(Context c) {
        try (Cursor cur = DbHelper.get(c).getReadableDatabase()
                .rawQuery("SELECT COUNT(*) FROM " + DbHelper.T_BARRA, null)) {
            return cur.moveToFirst() ? cur.getInt(0) : 0;
        }
    }

    /** Busca por código de barras principal o alterno. Puede devolver varias presentaciones. */
    public static List<Producto> buscar(Context c, String codigoLeido) {
        List<Producto> out = new ArrayList<>();
        String n = ArchivoBarras.normalizar(codigoLeido);
        if (n.isEmpty()) return out;
        Set<String> vistos = new LinkedHashSet<>();
        try (Cursor cur = DbHelper.get(c).getReadableDatabase().rawQuery(
                "SELECT art_codigo, art_descripcion, pre_codigo, pre_descripcion FROM " + DbHelper.T_BARRA
                        + " WHERE cb_norm=? OR cb_alt_norm=? ORDER BY (cb_norm=?) DESC, id",
                new String[]{n, n, n})) {
            while (cur.moveToNext()) {
                Producto p = new Producto();
                p.artCodigo = cur.getString(0);
                p.artDescripcion = cur.getString(1);
                p.preCodigo = cur.getString(2);
                p.preDescripcion = cur.getString(3);
                if (vistos.add(p.artCodigo + "|" + p.preDescripcion)) out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ importación

    /**
     * Reemplaza toda la base con el contenido del Excel. Si el archivo tiene algún problema,
     * la base anterior se conserva intacta.
     * @return cantidad de registros cargados.
     */
    public static int importar(Context c, File xlsx, String origen, Progreso progreso) throws Exception {
        if (!LectorXlsx.esXlsx(xlsx)) {
            throw new IOException("El archivo descargado no es un Excel (.xlsx). Revise el enlace y que el "
                    + "archivo esté compartido como \"Cualquier persona con el vínculo\".");
        }
        SQLiteDatabase db = DbHelper.get(c).getWritableDatabase();
        final int[] n = {0};
        final Set<String> presentaciones = new LinkedHashSet<>();
        db.beginTransaction();
        try {
            db.delete(DbHelper.T_BARRA, null, null);
            SQLiteStatement st = db.compileStatement("INSERT INTO " + DbHelper.T_BARRA
                    + " (art_codigo, art_descripcion, pre_codigo, pre_descripcion, codigobarras, codigobarrasalt, cb_norm, cb_alt_norm)"
                    + " VALUES (?,?,?,?,?,?,?,?)");
            ArchivoBarras.leer(xlsx, r -> {
                st.clearBindings();
                st.bindString(1, r.artCodigo);
                st.bindString(2, r.artDescripcion);
                st.bindString(3, r.preCodigo);
                st.bindString(4, r.preDescripcion);
                st.bindString(5, r.codigoBarras);
                st.bindString(6, r.codigoBarrasAlt);
                st.bindString(7, ArchivoBarras.normalizar(r.codigoBarras));
                st.bindString(8, ArchivoBarras.normalizar(r.codigoBarrasAlt));
                st.executeInsert();
                if (!r.preDescripcion.isEmpty()) presentaciones.add(r.preDescripcion.trim().toUpperCase());
                n[0]++;
                if (progreso != null && n[0] % 2000 == 0) progreso.mensaje("Cargando… " + n[0] + " códigos");
            });
            if (n[0] == 0) throw new IOException("El archivo no tiene códigos de barra.");
            // Las presentaciones del archivo se agregan a la lista de presentaciones
            for (String p : presentaciones) {
                ContentValues cv = new ContentValues();
                cv.put("tipo", DbHelper.CAT_PRESENTACION);
                cv.put("nombre", p);
                db.insertWithOnConflict(DbHelper.T_CATALOGO, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        prefs(c).edit().putLong(K_FECHA, System.currentTimeMillis()).putString(K_ORIGEN, origen).apply();
        return n[0];
    }

    public static int importarDesdeUri(Context c, Uri uri, Progreso progreso) throws Exception {
        File tmp = new File(c.getCacheDir(), "barras_archivo.xlsx");
        try (InputStream is = c.getContentResolver().openInputStream(uri);
             OutputStream os = new FileOutputStream(tmp)) {
            if (is == null) throw new IOException("No se pudo abrir el archivo.");
            copiar(is, os);
        }
        try {
            return importar(c, tmp, "Archivo del teléfono", progreso);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** Descarga el Excel desde el enlace configurado y lo carga. Necesita Internet. */
    public static int actualizarDesdeDrive(Context c, Progreso progreso) throws Exception {
        String enlace = enlace(c);
        File tmp = new File(c.getCacheDir(), "barras_drive.xlsx");
        try {
            if (progreso != null) progreso.mensaje("Descargando archivo de Google Drive…");
            descargar(enlace, tmp);
            if (progreso != null) progreso.mensaje("Leyendo archivo…");
            return importar(c, tmp, "Google Drive", progreso);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** Prueba varias direcciones de descarga de Google hasta obtener un .xlsx. */
    static void descargar(String enlace, File destino) throws IOException {
        List<String> urls = new ArrayList<>();
        String id = idDrive(enlace);
        if (id != null) {
            urls.add("https://drive.google.com/uc?export=download&confirm=t&id=" + id);
            urls.add("https://drive.usercontent.google.com/download?export=download&confirm=t&id=" + id);
            urls.add("https://docs.google.com/spreadsheets/d/" + id + "/export?format=xlsx");
        }
        if (enlace.startsWith("http") && !urls.contains(enlace)) urls.add(enlace);
        IOException ultimo = null;
        for (String u : urls) {
            try {
                bajar(u, destino);
                if (LectorXlsx.esXlsx(destino)) return;
                ultimo = new IOException("Google no entregó el archivo de Excel (revise los permisos de compartir).");
            } catch (IOException e) {
                ultimo = e;
            }
        }
        if (ultimo instanceof java.net.UnknownHostException || ultimo instanceof java.net.ConnectException) {
            throw new IOException("Sin conexión a Internet. Conéctese a una red e intente de nuevo.");
        }
        throw ultimo != null ? ultimo : new IOException("Enlace no válido.");
    }

    private static void bajar(String direccion, File destino) throws IOException {
        String actual = direccion;
        for (int saltos = 0; saltos < 8; saltos++) {
            HttpURLConnection con = (HttpURLConnection) new URL(actual).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(20000);
            con.setReadTimeout(120000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) CLARA-Inventario");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new IOException("Respuesta de redirección sin destino.");
                actual = new URL(new URL(actual), loc).toString();
                continue;
            }
            if (code != 200) {
                con.disconnect();
                throw new IOException("El servidor respondió con el código " + code
                        + (code == 401 || code == 403 || code == 404
                        ? ". Verifique que el archivo esté compartido como \"Cualquier persona con el vínculo\"." : "."));
            }
            try (InputStream is = con.getInputStream(); OutputStream os = new FileOutputStream(destino)) {
                copiar(is, os);
            } finally {
                con.disconnect();
            }
            return;
        }
        throw new IOException("Demasiadas redirecciones.");
    }

    private static void copiar(InputStream is, OutputStream os) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = is.read(buf)) > 0) os.write(buf, 0, r);
        os.flush();
    }
}
