package com.clara.inventario.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Interpreta el texto del QR. Formato esperado (separado por ";"):
 * <pre>
 * 0 Código artículo (6 dígitos)   — puede faltar
 * 1 Descripción
 * 2 Número de orden de compra
 * 3 Lote
 * 4 Fecha de vencimiento dd/mm/aaaa
 * 5 TRUE / FALSE (acepta devolución)
 * 6 Sede (C = Central, A = Aguilar)
 * 7 Inicial de quien elaboró el QR
 * 8 Código de bodega (C-8, C-10…)
 * </pre>
 * Como las etiquetas no siempre traen los 9 datos, la lectura se ANCLA EN LA FECHA:
 * <ul>
 *   <li>Antes de la fecha: descripción, orden de compra y lote (el lote es el dato anterior a la fecha).</li>
 *   <li>Si el primer dato no es un número de 6 dígitos, el QR no trae código y se empieza por la descripción.</li>
 *   <li>Después de la fecha: TRUE/FALSE, sede, inicial y bodega. Si faltan datos se llenan los que alcancen
 *       y el resto queda vacío. Un dato con forma "C-8", "C-10" siempre es la bodega.</li>
 * </ul>
 * También acepta separadores parecidos al ";" (punto y coma griego, de ancho completo, árabe)
 * y saltos de línea usados como separador.
 */
public final class QrParser {

    public static final int CAMPOS = 9;

    private static final Pattern CODIGO = Pattern.compile("\\d{6}");
    private static final Pattern BODEGA = Pattern.compile("[A-Z]{1,3}\\s*-\\s*\\d{1,4}");

    private QrParser() {}

    public static final class QrException extends Exception {
        public QrException(String msg) { super(msg); }
    }

    /** true si el texto leído parece un QR de etiqueta (tiene separadores) y no un código de barras. */
    public static boolean pareceQr(String raw) {
        return raw != null && normalizarSeparadores(raw).contains(";");
    }

    static String normalizarSeparadores(String raw) {
        String s = raw
                .replace('\u037E', ';')   // ; punto y coma griego (idéntico a la vista)
                .replace('\uFF1B', ';')   // ； ancho completo
                .replace('\uFE54', ';')   // ﹔ pequeño
                .replace('\u061B', ';')   // ؛ árabe
                .replace('\u204F', ';')   // ⁏ invertido
                .replace('\u00A0', ' ');  // espacio no separable
        // Saltos de línea: si no hay ";" al lado, actúan como separador
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                char antes = ultimoNoEspacio(sb);
                char despues = siguienteNoEspacio(s, i + 1);
                if (antes != ';' && despues != ';' && antes != 0 && despues != 0) sb.append(';');
                continue;
            }
            if (c == '\t') { sb.append(' '); continue; }
            if (c < 32) continue; // caracteres de control que agregan algunos escáneres
            sb.append(c);
        }
        return sb.toString();
    }

    private static char ultimoNoEspacio(CharSequence s) {
        for (int i = s.length() - 1; i >= 0; i--) if (s.charAt(i) != ' ') return s.charAt(i);
        return 0;
    }

    private static char siguienteNoEspacio(String s, int desde) {
        for (int i = desde; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\n' && c != '\r') return c;
        }
        return 0;
    }

    public static QrData parse(String raw) throws QrException {
        if (raw == null) throw new QrException("No se recibió información del código.");
        String limpio = normalizarSeparadores(raw).trim();
        while (limpio.endsWith(";")) limpio = limpio.substring(0, limpio.length() - 1).trim();
        while (limpio.startsWith(";")) limpio = limpio.substring(1).trim();
        if (limpio.isEmpty()) throw new QrException("El código leído está vacío.");

        List<String> p = new ArrayList<>();
        for (String s : limpio.split(";", -1)) p.add(s.trim());

        QrData d = new QrData();
        d.raw = limpio;

        // ¿Trae código de artículo?
        int inicio = 0;
        if (CODIGO.matcher(p.get(0)).matches()) {
            d.codigo = p.get(0);
            inicio = 1;
        }

        // Buscar la fecha de vencimiento (ancla). La descripción nunca es la fecha.
        int iFecha = -1;
        for (int i = inicio + 1; i < p.size(); i++) {
            if (DateUtil.normalizar(p.get(i)) != null) { iFecha = i; break; }
        }

        if (iFecha < 0) {
            if (p.size() < 4) {
                throw new QrException("Código no válido: no se encontró la fecha de vencimiento ni los datos "
                        + "separados por \";\".\n\nLeído: " + limpio);
            }
            // Sin fecha reconocible: se llena por posición y la fecha queda para corregir
            List<String> antes = p.subList(inicio, p.size());
            llenarAntesDeFecha(d, antes.subList(0, Math.min(antes.size(), 3)));
            if (antes.size() > 3) d.vencimiento = antes.get(3);
            if (antes.size() > 4) llenarDespuesDeFecha(d, antes.subList(4, antes.size()));
            d.vencimientoValido = false;
            return d;
        }

        llenarAntesDeFecha(d, p.subList(inicio, iFecha));
        d.vencimiento = DateUtil.normalizar(p.get(iFecha));
        d.vencimientoValido = true;
        llenarDespuesDeFecha(d, p.subList(iFecha + 1, p.size()));
        return d;
    }

    /** Descripción ; orden de compra ; lote  (el lote es siempre el último antes de la fecha). */
    private static void llenarAntesDeFecha(QrData d, List<String> a) {
        int n = a.size();
        if (n == 0) return;
        if (n == 1) {
            d.descripcion = a.get(0);
        } else if (n == 2) {
            d.descripcion = a.get(0);
            d.lote = a.get(1);
        } else {
            d.lote = a.get(n - 1);
            d.ordenCompra = a.get(n - 2);
            StringBuilder desc = new StringBuilder();
            for (int i = 0; i < n - 2; i++) {
                if (desc.length() > 0) desc.append("; ");
                desc.append(a.get(i));
            }
            d.descripcion = desc.toString();
        }
    }

    /** TRUE/FALSE ; sede ; inicial ; bodega — se llena lo que alcance. */
    private static void llenarDespuesDeFecha(QrData d, List<String> b) {
        List<String> resto = new ArrayList<>();
        for (String s : b) if (!s.isEmpty()) resto.add(s);
        if (!resto.isEmpty() && esLogico(resto.get(0))) {
            d.devolucion = resto.remove(0).toUpperCase(Locale.ROOT);
        }
        // Un dato con forma C-8 / C-10 siempre es la bodega (se toma el último que aparezca)
        for (int i = resto.size() - 1; i >= 0; i--) {
            String v = resto.get(i).toUpperCase(Locale.ROOT);
            if (BODEGA.matcher(v).matches()) {
                d.bodega = v.replace(" ", "");
                resto.remove(i);
                break;
            }
        }
        if (!resto.isEmpty()) d.sede = resto.get(0);
        if (resto.size() > 1) d.inicial = resto.get(1);
        if (d.bodega.isEmpty() && resto.size() > 2) d.bodega = resto.get(resto.size() - 1);
    }

    private static boolean esLogico(String s) {
        String v = s.trim().toUpperCase(Locale.ROOT);
        return v.equals("TRUE") || v.equals("FALSE") || v.equals("VERDADERO") || v.equals("FALSO")
                || v.equals("SI") || v.equals("SÍ") || v.equals("NO");
    }
}
