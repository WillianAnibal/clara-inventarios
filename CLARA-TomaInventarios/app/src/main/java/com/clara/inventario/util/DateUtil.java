package com.clara.inventario.util;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Utilidades de fechas. Formato oficial de vencimiento: dd/MM/yyyy. */
public final class DateUtil {

    private DateUtil() {}

    private static final String[] MESES = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN",
            "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};
    private static final String[] MESES_EN = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN",
            "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};

    private static final Pattern DMY = Pattern.compile("(?<!\\d)(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern YMD = Pattern.compile("(?<!\\d)(\\d{4})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)");
    private static final Pattern MY = Pattern.compile("(?<![\\d/\\-.])(\\d{1,2})[/\\-.](\\d{4})(?![\\d/\\-.])");
    private static final Pattern MON_Y = Pattern.compile("([A-Z]{3})[A-Z]*[\\s/\\-.]*(\\d{2,4})");

    /**
     * Convierte una fecha en dd/MM/yyyy. Acepta d/m/aaaa, dd-mm-aaaa, dd.mm.aa y aaaa-mm-dd.
     * Devuelve null si no es una fecha válida.
     */
    public static String normalizar(String s) {
        if (s == null) return null;
        String t = s.trim();
        Matcher m = YMD.matcher(t);
        if (m.matches()) return armar(m.group(3), m.group(2), m.group(1));
        m = DMY.matcher(t);
        if (m.matches()) return armar(m.group(1), m.group(2), m.group(3));
        return null;
    }

    public static boolean esValida(String s) {
        return normalizar(s) != null;
    }

    private static String armar(String dd, String mm, String yy) {
        try {
            int d = Integer.parseInt(dd);
            int mo = Integer.parseInt(mm);
            int y = Integer.parseInt(yy);
            if (yy.length() == 2) y += 2000;
            if (yy.length() == 3) return null;
            if (mo < 1 || mo > 12 || d < 1 || y < 1900 || y > 2200) return null;
            if (d > diasDelMes(mo, y)) return null;
            return String.format(Locale.US, "%02d/%02d/%04d", d, mo, y);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int diasDelMes(int m, int y) {
        switch (m) {
            case 2: return ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) ? 29 : 28;
            case 4: case 6: case 9: case 11: return 30;
            default: return 31;
        }
    }

    /**
     * Busca fechas dentro de un texto leído por OCR (etiquetas impresas).
     * Reconoce dd/mm/aaaa, aaaa-mm-dd, mm/aaaa (toma el último día del mes) y "DIC 2026".
     */
    public static List<String> buscarFechas(String texto) {
        List<String> out = new ArrayList<>();
        if (texto == null) return out;
        String t = texto.toUpperCase(Locale.ROOT);
        Matcher m = YMD.matcher(t);
        while (m.find()) agregar(out, armar(m.group(3), m.group(2), m.group(1)));
        m = DMY.matcher(t);
        while (m.find()) agregar(out, armar(m.group(1), m.group(2), m.group(3)));
        m = MY.matcher(t);
        while (m.find()) agregar(out, finDeMes(m.group(1), m.group(2)));
        m = MON_Y.matcher(t);
        while (m.find()) {
            int mes = mesDeTexto(m.group(1));
            if (mes > 0) agregar(out, finDeMes(String.valueOf(mes), m.group(2)));
        }
        return out;
    }

    private static int mesDeTexto(String abrev) {
        for (int i = 0; i < 12; i++) {
            if (MESES[i].equals(abrev) || MESES_EN[i].equals(abrev)) return i + 1;
        }
        return -1;
    }

    private static String finDeMes(String mm, String yy) {
        try {
            int mo = Integer.parseInt(mm);
            int y = Integer.parseInt(yy);
            if (yy.length() == 2) y += 2000;
            if (mo < 1 || mo > 12) return null;
            return armar(String.valueOf(diasDelMes(mo, y)), mm, String.valueOf(y));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void agregar(List<String> out, String f) {
        if (f != null && !out.contains(f)) out.add(f);
    }

    public static String fechaHora(long ms) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date(ms));
    }

    public static String fechaCorta(long ms) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date(ms));
    }

    /** Fecha para nombre de archivo (sin "/"): dd-MM-yyyy. */
    public static String fechaArchivo(long ms) {
        return new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(new Date(ms));
    }

    public static String marcaRespaldo(long ms) {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date(ms));
    }
}
