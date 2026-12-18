package com.clara.inventario.db;

/** Encabezado de una toma de inventario. */
public class Sesion {
    public static final String ABIERTA = "ABIERTA";
    public static final String CERRADA = "CERRADA";

    public long id;
    public String bodega = "";
    public String usuario = "";
    public String laboratorio = "";
    public long inicio;
    public long fin;          // 0 = aún abierta
    public String estado = ABIERTA;
    public String archivo = ""; // nombre base del archivo generado al cerrar

    // Resumen (sólo lectura, para listados)
    public int lineas;
    public double unidades;

    public boolean abierta() {
        return ABIERTA.equals(estado);
    }
}
