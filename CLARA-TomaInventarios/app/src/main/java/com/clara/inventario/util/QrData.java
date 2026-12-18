package com.clara.inventario.util;

/** Datos contenidos en el código QR de la etiqueta. */
public final class QrData {
    public String raw = "";
    public String codigo = "";
    public String descripcion = "";
    public String ordenCompra = "";
    public String lote = "";
    /** Fecha de vencimiento normalizada a dd/MM/yyyy (o el texto original si no es válida). */
    public String vencimiento = "";
    public boolean vencimientoValido = false;
    /** TRUE / FALSE tal como viene en el QR. */
    public String devolucion = "";
    /** C = Central, A = Aguilar. */
    public String sede = "";
    public String inicial = "";
    public String bodega = "";

    /** Laboratorio = primeros 3 caracteres del código del producto. */
    public String laboratorio() {
        return laboratorioDe(codigo);
    }

    public static String laboratorioDe(String codigo) {
        if (codigo == null) return "";
        String c = codigo.trim();
        return c.length() <= 3 ? c : c.substring(0, 3);
    }

    public String devolucionTexto() {
        return devolucionTexto(devolucion);
    }

    public static String devolucionTexto(String v) {
        if (v == null) return "";
        String s = v.trim().toUpperCase();
        if (s.equals("TRUE") || s.equals("VERDADERO") || s.equals("SI") || s.equals("1")) return "SI";
        if (s.equals("FALSE") || s.equals("FALSO") || s.equals("NO") || s.equals("0")) return "NO";
        return v.trim();
    }

    public String sedeTexto() {
        return sedeTexto(sede);
    }

    public static String sedeTexto(String v) {
        if (v == null) return "";
        String s = v.trim().toUpperCase();
        if (s.equals("C")) return "CENTRAL";
        if (s.equals("A")) return "AGUILAR";
        return v.trim();
    }
}
