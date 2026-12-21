package com.clara.inventario.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

/** Acceso a datos (catálogos, tomas de inventario y sus líneas). */
public class Repo {

    private final Context ctx;

    public Repo(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    private SQLiteDatabase db() {
        return DbHelper.get(ctx).getWritableDatabase();
    }

    // ------------------------------------------------------------------ Catálogos

    public static class Entrada {
        public long id;
        public String nombre;
        public Entrada(long id, String nombre) { this.id = id; this.nombre = nombre; }
    }

    public List<Entrada> catalogo(String tipo) {
        List<Entrada> out = new ArrayList<>();
        try (Cursor c = db().rawQuery("SELECT id, nombre FROM " + DbHelper.T_CATALOGO
                + " WHERE tipo=? ORDER BY nombre COLLATE NOCASE", new String[]{tipo})) {
            while (c.moveToNext()) out.add(new Entrada(c.getLong(0), c.getString(1)));
        }
        return out;
    }

    public List<String> nombres(String tipo) {
        List<String> out = new ArrayList<>();
        for (Entrada e : catalogo(tipo)) out.add(e.nombre);
        return out;
    }

    /** Devuelve el nombre tal como está guardado si existe (sin distinguir mayúsculas), o null. */
    public String buscarEnCatalogo(String tipo, String nombre) {
        try (Cursor c = db().rawQuery("SELECT nombre FROM " + DbHelper.T_CATALOGO
                + " WHERE tipo=? AND nombre=? COLLATE NOCASE", new String[]{tipo, nombre.trim()})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** @return false si ya existía. */
    public boolean agregarCatalogo(String tipo, String nombre) {
        ContentValues cv = new ContentValues();
        cv.put("tipo", tipo);
        cv.put("nombre", nombre.trim());
        return db().insertWithOnConflict(DbHelper.T_CATALOGO, null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    /** @return false si el nuevo nombre ya existe. */
    public boolean modificarCatalogo(long id, String nombre) {
        ContentValues cv = new ContentValues();
        cv.put("nombre", nombre.trim());
        try {
            return db().update(DbHelper.T_CATALOGO, cv, "id=?", new String[]{String.valueOf(id)}) > 0;
        } catch (SQLiteConstraintException e) {
            return false;
        }
    }

    public void eliminarCatalogo(long id) {
        db().delete(DbHelper.T_CATALOGO, "id=?", new String[]{String.valueOf(id)});
    }

    // ------------------------------------------------------------------ Sesiones

    private static final String SESION_COLS = "s.id, s.bodega, s.usuario, s.laboratorio, s.inicio, s.fin, s.estado, s.archivo, "
            + "(SELECT COUNT(*) FROM item i WHERE i.sesion_id=s.id), "
            + "(SELECT IFNULL(SUM(cantidad),0) FROM item i WHERE i.sesion_id=s.id)";

    private static Sesion leerSesion(Cursor c) {
        Sesion s = new Sesion();
        s.id = c.getLong(0);
        s.bodega = c.getString(1);
        s.usuario = c.getString(2);
        s.laboratorio = c.getString(3);
        s.inicio = c.getLong(4);
        s.fin = c.getLong(5);
        s.estado = c.getString(6);
        s.archivo = c.getString(7);
        s.lineas = c.getInt(8);
        s.unidades = c.getDouble(9);
        return s;
    }

    public long crearSesion(String bodega, String usuario, String laboratorio) {
        ContentValues cv = new ContentValues();
        cv.put("bodega", bodega);
        cv.put("usuario", usuario);
        cv.put("laboratorio", laboratorio);
        cv.put("inicio", System.currentTimeMillis());
        cv.put("estado", Sesion.ABIERTA);
        return db().insertOrThrow(DbHelper.T_SESION, null, cv);
    }

    public Sesion sesion(long id) {
        try (Cursor c = db().rawQuery("SELECT " + SESION_COLS + " FROM sesion s WHERE s.id=?",
                new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? leerSesion(c) : null;
        }
    }

    /** La toma en curso más reciente (para continuar después de cerrar la app o reiniciar). */
    public Sesion sesionAbierta() {
        try (Cursor c = db().rawQuery("SELECT " + SESION_COLS + " FROM sesion s WHERE s.estado=? ORDER BY s.id DESC LIMIT 1",
                new String[]{Sesion.ABIERTA})) {
            return c.moveToFirst() ? leerSesion(c) : null;
        }
    }

    public List<Sesion> sesiones() {
        List<Sesion> out = new ArrayList<>();
        try (Cursor c = db().rawQuery("SELECT " + SESION_COLS + " FROM sesion s ORDER BY s.id DESC", null)) {
            while (c.moveToNext()) out.add(leerSesion(c));
        }
        return out;
    }

    public void actualizarEncabezado(long id, String bodega, String usuario, String laboratorio) {
        ContentValues cv = new ContentValues();
        cv.put("bodega", bodega);
        cv.put("usuario", usuario);
        cv.put("laboratorio", laboratorio);
        db().update(DbHelper.T_SESION, cv, "id=?", new String[]{String.valueOf(id)});
    }

    public void cerrarSesion(long id, long fin, String archivo) {
        ContentValues cv = new ContentValues();
        cv.put("fin", fin);
        cv.put("estado", Sesion.CERRADA);
        cv.put("archivo", archivo);
        db().update(DbHelper.T_SESION, cv, "id=?", new String[]{String.valueOf(id)});
    }

    public void reabrirSesion(long id) {
        ContentValues cv = new ContentValues();
        cv.put("estado", Sesion.ABIERTA);
        db().update(DbHelper.T_SESION, cv, "id=?", new String[]{String.valueOf(id)});
    }

    // ------------------------------------------------------------------ Líneas

    private static final String ITEM_COLS = "id, sesion_id, codigo, descripcion, presentacion, lote, vencimiento, cantidad, "
            + "laboratorio, orden_compra, devolucion, sede, inicial, bodega_qr, qr_raw, creado, modificado";

    private static Item leerItem(Cursor c) {
        Item it = new Item();
        it.id = c.getLong(0);
        it.sesionId = c.getLong(1);
        it.codigo = c.getString(2);
        it.descripcion = c.getString(3);
        it.presentacion = c.getString(4);
        it.lote = c.getString(5);
        it.vencimiento = c.getString(6);
        it.cantidad = c.getDouble(7);
        it.laboratorio = c.getString(8);
        it.ordenCompra = c.getString(9);
        it.devolucion = c.getString(10);
        it.sede = c.getString(11);
        it.inicial = c.getString(12);
        it.bodegaQr = c.getString(13);
        it.qrRaw = c.getString(14);
        it.creado = c.getLong(15);
        it.modificado = c.getLong(16);
        return it;
    }

    private static ContentValues valores(Item it) {
        ContentValues cv = new ContentValues();
        cv.put("sesion_id", it.sesionId);
        cv.put("codigo", it.codigo);
        cv.put("descripcion", it.descripcion);
        cv.put("presentacion", it.presentacion);
        cv.put("lote", it.lote);
        cv.put("vencimiento", it.vencimiento);
        cv.put("cantidad", it.cantidad);
        cv.put("laboratorio", it.laboratorio);
        cv.put("orden_compra", it.ordenCompra);
        cv.put("devolucion", it.devolucion);
        cv.put("sede", it.sede);
        cv.put("inicial", it.inicial);
        cv.put("bodega_qr", it.bodegaQr);
        cv.put("qr_raw", it.qrRaw);
        cv.put("creado", it.creado);
        cv.put("modificado", it.modificado);
        return cv;
    }

    /** Líneas de una toma; la más reciente primero. */
    public List<Item> items(long sesionId) {
        List<Item> out = new ArrayList<>();
        try (Cursor c = db().rawQuery("SELECT " + ITEM_COLS + " FROM item WHERE sesion_id=? ORDER BY id DESC",
                new String[]{String.valueOf(sesionId)})) {
            while (c.moveToNext()) out.add(leerItem(c));
        }
        return out;
    }

    /** Líneas en orden de registro (para exportar). */
    public List<Item> itemsParaExportar(long sesionId) {
        List<Item> out = new ArrayList<>();
        try (Cursor c = db().rawQuery("SELECT " + ITEM_COLS + " FROM item WHERE sesion_id=? ORDER BY id ASC",
                new String[]{String.valueOf(sesionId)})) {
            while (c.moveToNext()) out.add(leerItem(c));
        }
        return out;
    }

    /**
     * Busca una línea con la misma combinación código + lote + vencimiento (excluyendo un id).
     * Si el producto no tiene código (QR sin código), se compara por descripción.
     */
    public Item duplicado(long sesionId, String codigo, String descripcion, String lote, String vencimiento, long excluirId) {
        String c = codigo == null ? "" : codigo.trim();
        String campo = c.isEmpty() ? "descripcion" : "codigo";
        String valor = c.isEmpty() ? (descripcion == null ? "" : descripcion.trim()) : c;
        if (valor.isEmpty()) return null;
        try (Cursor cur = db().rawQuery("SELECT " + ITEM_COLS + " FROM item WHERE sesion_id=? AND " + campo + "=? COLLATE NOCASE "
                        + (c.isEmpty() ? "AND codigo='' " : "")
                        + "AND lote=? COLLATE NOCASE AND vencimiento=? AND id<>? LIMIT 1",
                new String[]{String.valueOf(sesionId), valor, lote.trim(), vencimiento.trim(),
                        String.valueOf(excluirId)})) {
            return cur.moveToFirst() ? leerItem(cur) : null;
        }
    }

    public long insertar(Item it) {
        long ahora = System.currentTimeMillis();
        it.creado = ahora;
        it.modificado = ahora;
        it.id = db().insertOrThrow(DbHelper.T_ITEM, null, valores(it));
        return it.id;
    }

    public void actualizar(Item it) {
        it.modificado = System.currentTimeMillis();
        db().update(DbHelper.T_ITEM, valores(it), "id=?", new String[]{String.valueOf(it.id)});
    }

    /** Suma una cantidad a una línea existente (acumulación de producto + lote + vencimiento). */
    public void sumarCantidad(long itemId, double cantidad) {
        db().execSQL("UPDATE item SET cantidad = cantidad + ?, modificado=? WHERE id=?",
                new Object[]{cantidad, System.currentTimeMillis(), itemId});
    }

    public void eliminarItem(long id) {
        db().delete(DbHelper.T_ITEM, "id=?", new String[]{String.valueOf(id)});
    }

    /** Última presentación usada para un código (agiliza el registro). */
    public String ultimaPresentacion(String codigo) {
        try (Cursor c = db().rawQuery("SELECT presentacion FROM item WHERE codigo=? AND presentacion<>'' ORDER BY id DESC LIMIT 1",
                new String[]{codigo})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }
}
