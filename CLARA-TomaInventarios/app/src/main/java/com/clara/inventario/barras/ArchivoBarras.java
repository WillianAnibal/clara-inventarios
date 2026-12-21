package com.clara.inventario.barras;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Interpreta el Excel de presentaciones y códigos de barra.
 * Busca la fila de encabezados (art_codigo, art_descripcion, pre_codigo, pre_descripcion,
 * codigobarras, codigobarrasalt) aunque no esté en la primera fila.
 */
public final class ArchivoBarras {

    public static final class Registro {
        public String artCodigo = "";
        public String artDescripcion = "";
        public String preCodigo = "";
        public String preDescripcion = "";
        public String codigoBarras = "";
        public String codigoBarrasAlt = "";
    }

    public interface Receptor {
        void registro(Registro r) throws Exception;
    }

    public static final class Resumen {
        public int leidos;      // filas con datos
        public int conCodigo;   // filas con código de barras (principal o alterno)
    }

    private ArchivoBarras() {}

    /** Quita espacios y ceros a la izquierda para que 07590002012468 y 7590002012468 coincidan. */
    public static String normalizar(String codigo) {
        if (codigo == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < codigo.length(); i++) {
            char c = codigo.charAt(i);
            if (!Character.isWhitespace(c)) sb.append(Character.toUpperCase(c));
        }
        String s = sb.toString();
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        int i = 0;
        while (i < s.length() - 1 && s.charAt(i) == '0') i++;
        s = s.substring(i);
        return s.equals("0") ? "" : s;
    }

    public static Resumen leer(File xlsx, Receptor receptor) throws Exception {
        final int[] cols = {-1, -1, -1, -1, -1, -1};
        final boolean[] encabezado = {false};
        final Resumen res = new Resumen();
        new LectorXlsx(40).leer(xlsx, (numero, celdas) -> {
            if (!encabezado[0]) {
                for (int i = 0; i < celdas.size(); i++) {
                    String h = celdas.get(i).trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "");
                    switch (h) {
                        case "artcodigo": cols[0] = i; break;
                        case "artdescripcion": cols[1] = i; break;
                        case "precodigo": cols[2] = i; break;
                        case "predescripcion": cols[3] = i; break;
                        case "codigobarras": cols[4] = i; break;
                        case "codigobarrasalt": cols[5] = i; break;
                        default: break;
                    }
                }
                if (cols[4] >= 0 && cols[0] >= 0) encabezado[0] = true;
                else java.util.Arrays.fill(cols, -1);
                return numero < 200; // el encabezado debe estar en las primeras filas
            }
            Registro r = new Registro();
            r.artCodigo = celda(celdas, cols[0]);
            r.artDescripcion = celda(celdas, cols[1]);
            r.preCodigo = celda(celdas, cols[2]);
            r.preDescripcion = celda(celdas, cols[3]);
            r.codigoBarras = celda(celdas, cols[4]);
            r.codigoBarrasAlt = celda(celdas, cols[5]);
            if (r.artCodigo.isEmpty() && r.artDescripcion.isEmpty() && r.codigoBarras.isEmpty()) return true;
            res.leidos++;
            if (normalizar(r.codigoBarras).isEmpty() && normalizar(r.codigoBarrasAlt).isEmpty()) return true;
            res.conCodigo++;
            receptor.registro(r);
            return true;
        });
        if (!encabezado[0]) {
            throw new IllegalArgumentException("No se encontraron los encabezados art_codigo y codigobarras en el archivo.");
        }
        return res;
    }

    private static String celda(List<String> c, int i) {
        if (i < 0 || i >= c.size()) return "";
        String v = c.get(i);
        return v == null ? "" : v.trim();
    }
}
