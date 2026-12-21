package com.clara.inventario.db;

import java.util.Locale;

/** Una línea del inventario (producto + lote + vencimiento). */
public class Item {
    public long id;
    public long sesionId;
    public String codigo = "";
    public String descripcion = "";
    public String presentacion = "";
    public String lote = "";
    public String vencimiento = "";   // dd/MM/yyyy
    public double cantidad;
    public String laboratorio = "";   // primeros 3 caracteres del código
    public String ordenCompra = "";
    public String devolucion = "";    // TRUE / FALSE
    public String sede = "";          // C / A
    public String inicial = "";
    public String bodegaQr = "";
    public String qrRaw = "";
    public long creado;
    public long modificado;

    public static String formatoCantidad(double c) {
        if (c == Math.rint(c) && Math.abs(c) < 1e15) return String.valueOf((long) c);
        String s = String.format(Locale.US, "%.3f", c);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s;
    }
}
