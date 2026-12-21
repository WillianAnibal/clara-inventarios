package com.clara.inventario.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Base de datos SQLite local. Toda la información queda en el dispositivo. */
public class DbHelper extends SQLiteOpenHelper {

    public static final String NOMBRE = "clara_inventario.db";
    private static final int VERSION = 2;

    public static final String T_CATALOGO = "catalogo";
    public static final String T_SESION = "sesion";
    public static final String T_ITEM = "item";
    public static final String T_BARRA = "barra";

    public static final String CAT_PRESENTACION = "PRESENTACION";
    public static final String CAT_BODEGA = "BODEGA";
    public static final String CAT_USUARIO = "USUARIO";

    private static DbHelper instancia;

    public static synchronized DbHelper get(Context ctx) {
        if (instancia == null) instancia = new DbHelper(ctx.getApplicationContext());
        return instancia;
    }

    /** Cierra la conexión (se usa antes de restaurar un respaldo). */
    public static synchronized void cerrar() {
        if (instancia != null) {
            instancia.close();
            instancia = null;
        }
    }

    private DbHelper(Context ctx) {
        super(ctx, NOMBRE, null, VERSION);
        // Modo de diario clásico: cada registro queda escrito en el archivo .db al confirmar,
        // y el archivo se puede copiar completo como respaldo.
        setWriteAheadLoggingEnabled(false);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_CATALOGO + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "tipo TEXT NOT NULL,"
                + "nombre TEXT NOT NULL COLLATE NOCASE,"
                + "UNIQUE(tipo, nombre))");
        db.execSQL("CREATE TABLE " + T_SESION + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "bodega TEXT NOT NULL,"
                + "usuario TEXT NOT NULL,"
                + "laboratorio TEXT NOT NULL,"
                + "inicio INTEGER NOT NULL,"
                + "fin INTEGER NOT NULL DEFAULT 0,"
                + "estado TEXT NOT NULL DEFAULT 'ABIERTA',"
                + "archivo TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE " + T_ITEM + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "sesion_id INTEGER NOT NULL REFERENCES " + T_SESION + "(id),"
                + "codigo TEXT NOT NULL,"
                + "descripcion TEXT NOT NULL DEFAULT '',"
                + "presentacion TEXT NOT NULL DEFAULT '',"
                + "lote TEXT NOT NULL DEFAULT '',"
                + "vencimiento TEXT NOT NULL DEFAULT '',"
                + "cantidad REAL NOT NULL DEFAULT 0,"
                + "laboratorio TEXT NOT NULL DEFAULT '',"
                + "orden_compra TEXT NOT NULL DEFAULT '',"
                + "devolucion TEXT NOT NULL DEFAULT '',"
                + "sede TEXT NOT NULL DEFAULT '',"
                + "inicial TEXT NOT NULL DEFAULT '',"
                + "bodega_qr TEXT NOT NULL DEFAULT '',"
                + "qr_raw TEXT NOT NULL DEFAULT '',"
                + "creado INTEGER NOT NULL,"
                + "modificado INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX ix_item_clave ON " + T_ITEM + "(sesion_id, codigo, lote, vencimiento)");
        db.execSQL("CREATE INDEX ix_item_codigo ON " + T_ITEM + "(codigo)");
        crearTablaBarras(db);

        sembrar(db, CAT_PRESENTACION, new String[]{
                "4 TABS.", "6 TABS.", "AMPOLLA", "BANDEJA", "BOLSA", "BOTE", "BOTELLA", "BURBUJA",
                "CAJA", "CARTON", "CEPILLO", "CIENTO", "DISPENSADOR", "DOCENA", "FARDO", "FRASCO",
                "GRUESA X 144", "JABON", "LATA", "LIBRA", "OFERTA", "PACHA", "PAQUETE", "ROLLO",
                "SACO PEQ.", "SOBRE", "SOBRE DE 2", "SOBRE DE 4", "SOBRE DE 45", "SOBRE DE 5",
                "SOBRE DE 6", "SPRAY", "TABLETA", "TARRO", "TIRA", "TIRA DE 10", "TIRA DE 12",
                "TIRA DE 15", "TIRA DE 16", "TIRA DE 2", "TIRA DE 20", "TIRA DE 4", "TIRA DE 5",
                "TIRA DE 6", "TIRA DE 7", "TIRA DE 8", "TUBO", "UNIDAD"});
        sembrar(db, CAT_BODEGA, new String[]{
                "VENCIDOS", "VENCIDOS SUC.", "DESTRUCCION Z6", "DESTRUCCION Z12"});
        sembrar(db, CAT_USUARIO, new String[]{
                "ACXEL MORALES", "ALLAN LOPEZ", "EMERSON XOCOY", "FREDY SUBUYUJ", "JEFFERSON HERNADEZ",
                "JENNIFER ALISTUN", "JULIO GARCIA", "LILIAN GALLINA", "LUIS LUX", "LUIS MORALES",
                "MARCOS ALVAREZ"});
    }

    private static void sembrar(SQLiteDatabase db, String tipo, String[] valores) {
        for (String v : valores) {
            ContentValues cv = new ContentValues();
            cv.put("tipo", tipo);
            cv.put("nombre", v);
            db.insertWithOnConflict(T_CATALOGO, null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    /** Base de códigos de barra (se alimenta del Excel de Google Drive). */
    private static void crearTablaBarras(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + T_BARRA + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "art_codigo TEXT NOT NULL DEFAULT '',"
                + "art_descripcion TEXT NOT NULL DEFAULT '',"
                + "pre_codigo TEXT NOT NULL DEFAULT '',"
                + "pre_descripcion TEXT NOT NULL DEFAULT '',"
                + "codigobarras TEXT NOT NULL DEFAULT '',"
                + "codigobarrasalt TEXT NOT NULL DEFAULT '',"
                + "cb_norm TEXT NOT NULL DEFAULT '',"
                + "cb_alt_norm TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX IF NOT EXISTS ix_barra_cb ON " + T_BARRA + "(cb_norm)");
        db.execSQL("CREATE INDEX IF NOT EXISTS ix_barra_alt ON " + T_BARRA + "(cb_alt_norm)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Sólo se agregan tablas; nunca se borran datos automáticamente.
        if (oldVersion < 2) crearTablaBarras(db);
    }
}
