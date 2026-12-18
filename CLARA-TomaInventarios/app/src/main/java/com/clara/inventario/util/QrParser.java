package com.clara.inventario.util;

/**
 * Interpreta el texto del QR. Formato (separado por ";"):
 * <pre>
 * 0 Código artículo
 * 1 Descripción
 * 2 Número de orden de compra
 * 3 Lote
 * 4 Fecha de vencimiento dd/mm/aaaa
 * 5 TRUE / FALSE (acepta devolución)
 * 6 Sede (C = Central, A = Aguilar)
 * 7 Inicial de quien elaboró el QR
 * 8 Código de bodega donde se colocó el QR
 * </pre>
 * Si la descripción llegara a traer un ";" extra, los campos se toman desde el final
 * para no desordenar la información.
 */
public final class QrParser {

    public static final int CAMPOS = 9;

    private QrParser() {}

    public static final class QrException extends Exception {
        public QrException(String msg) { super(msg); }
    }

    public static QrData parse(String raw) throws QrException {
        if (raw == null) throw new QrException("No se recibió información del código.");
        String limpio = raw.replace("\r", "").replace("\n", "").replace("\t", " ").trim();
        // Quitar caracteres de control que algunos escáneres agregan (prefijos/sufijos)
        StringBuilder sb = new StringBuilder();
        for (char ch : limpio.toCharArray()) {
            if (ch >= 32 || ch == ';') sb.append(ch);
        }
        limpio = sb.toString().trim();
        while (limpio.endsWith(";")) limpio = limpio.substring(0, limpio.length() - 1).trim();
        if (limpio.isEmpty()) throw new QrException("El código leído está vacío.");

        String[] p = limpio.split(";", -1);
        for (int i = 0; i < p.length; i++) p[i] = p[i].trim();
        if (p.length < CAMPOS) {
            throw new QrException("Código no válido: se esperaban " + CAMPOS
                    + " datos separados por \";\" y se leyeron " + p.length + ".\n\nLeído: " + limpio);
        }
        int n = p.length;
        QrData d = new QrData();
        d.raw = limpio;
        d.codigo = p[0];
        d.bodega = p[n - 1];
        d.inicial = p[n - 2];
        d.sede = p[n - 3];
        d.devolucion = p[n - 4];
        String fecha = p[n - 5];
        d.lote = p[n - 6];
        d.ordenCompra = p[n - 7];
        StringBuilder desc = new StringBuilder();
        for (int i = 1; i <= n - 8; i++) {
            if (desc.length() > 0) desc.append(';');
            desc.append(p[i]);
        }
        d.descripcion = desc.toString().trim();

        String norm = DateUtil.normalizar(fecha);
        if (norm != null) {
            d.vencimiento = norm;
            d.vencimientoValido = true;
        } else {
            d.vencimiento = fecha;
            d.vencimientoValido = false;
        }
        if (d.codigo.isEmpty()) throw new QrException("El código del producto viene vacío en el QR.");
        return d;
    }
}
