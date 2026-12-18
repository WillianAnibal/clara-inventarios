package com.clara.inventario.export;

import com.clara.inventario.db.Item;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.util.DateUtil;
import com.clara.inventario.util.QrData;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;

/** Arma el contenido de los archivos Excel y CSV de una toma de inventario (Java puro). */
public final class Reporte {

    private Reporte() {}

    public static final String[] COLUMNAS = {
            "CODIGO", "DESCRIPCION", "PRESENTACION", "LOTE", "FECHA VENCIMIENTO",
            "CANTIDAD FISICA", "LABORATORIO", "ORDEN DE COMPRA", "ACEPTA DEVOLUCION",
            "SEDE", "INICIAL QR", "BODEGA QR", "FECHA REGISTRO"
    };

    /** Nombre del archivo: usuario_laboratorio_fecha de cierre (sin extensión). */
    public static String nombreArchivo(Sesion s) {
        long cierre = s.fin > 0 ? s.fin : System.currentTimeMillis();
        return limpiar(s.usuario) + "_" + limpiar(s.laboratorio) + "_" + DateUtil.fechaArchivo(cierre);
    }

    /** Deja sólo letras, dígitos, espacios, punto, guion y guion bajo (seguro para cualquier app). */
    static String limpiar(String v) {
        if (v == null) return "";
        String s = Normalizer.normalize(v.trim(), Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '.' || c == '-') sb.append(c);
            else if (c == '/' || c == '\\' || c == '_') sb.append('-');
        }
        String r = sb.toString().replaceAll("\\s+", " ").trim();
        return r.isEmpty() ? "SIN-DATO" : r;
    }

    private static Object[] fila(Item it) {
        return new Object[]{
                it.codigo, it.descripcion, it.presentacion, it.lote, it.vencimiento,
                it.cantidad, it.laboratorio, it.ordenCompra, QrData.devolucionTexto(it.devolucion),
                QrData.sedeTexto(it.sede), it.inicial, it.bodegaQr, DateUtil.fechaHora(it.creado)
        };
    }

    public static void escribirXlsx(Sesion s, List<Item> items, OutputStream os) throws IOException {
        XlsxWriter x = new XlsxWriter("Inventario");
        double total = 0;
        for (Item it : items) total += it.cantidad;
        x.fila(XlsxWriter.TITULO, "CLARA - TOMA DE INVENTARIO FISICO");
        x.fila(XlsxWriter.ETIQUETA, "Bodega:", s.bodega, null, "Usuario responsable:", s.usuario);
        x.fila(XlsxWriter.ETIQUETA, "Laboratorio:", s.laboratorio, null, "Estado:", s.estado);
        x.fila(XlsxWriter.ETIQUETA, "Inicio:", DateUtil.fechaHora(s.inicio), null, "Fin:",
                s.fin > 0 ? DateUtil.fechaHora(s.fin) : "(en curso)");
        x.fila(XlsxWriter.ETIQUETA, "Lineas:", items.size(), null, "Total unidades:", total);
        x.fila(XlsxWriter.NORMAL);
        int enc = x.fila(XlsxWriter.ENCABEZADO, (Object[]) COLUMNAS);
        for (Item it : items) x.fila(XlsxWriter.NORMAL, fila(it));
        x.anchos(12, 42, 16, 14, 18, 16, 13, 17, 19, 11, 11, 12, 20);
        x.filtro(enc, COLUMNAS.length, enc + items.size());
        x.congelar(enc);
        x.escribir(os);
    }

    /** CSV en UTF-8 con BOM (Excel lo abre con tildes correctas). Separador: coma. */
    public static void escribirCsv(Sesion s, List<Item> items, OutputStream os) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        String[] extra = {"BODEGA", "USUARIO RESPONSABLE", "LABORATORIO ENCABEZADO", "INICIO", "FIN"};
        boolean primero = true;
        for (String c : COLUMNAS) { if (!primero) sb.append(','); sb.append(csv(c)); primero = false; }
        for (String c : extra) sb.append(',').append(csv(c));
        sb.append("\r\n");
        String ini = DateUtil.fechaHora(s.inicio);
        String fin = s.fin > 0 ? DateUtil.fechaHora(s.fin) : "";
        for (Item it : items) {
            Object[] f = fila(it);
            for (int i = 0; i < f.length; i++) {
                if (i > 0) sb.append(',');
                Object v = f[i];
                sb.append(v instanceof Double ? Item.formatoCantidad((Double) v) : csv(String.valueOf(v)));
            }
            sb.append(',').append(csv(s.bodega)).append(',').append(csv(s.usuario))
              .append(',').append(csv(s.laboratorio)).append(',').append(csv(ini))
              .append(',').append(csv(fin)).append("\r\n");
        }
        os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        os.flush();
    }

    static String csv(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r") || v.contains(";")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
