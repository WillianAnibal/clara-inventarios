package com.clara.inventario.barras;

import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

/**
 * Lector de archivos Excel (.xlsx) por flujo (SAX), sin librerías externas.
 * Lee la primera hoja y entrega cada fila como lista de textos.
 * Soporta textos compartidos, texto en línea, números (sin notación científica) y fórmulas.
 */
public final class LectorXlsx {

    /** Recibe cada fila. Devolver false para detener la lectura. */
    public interface Fila {
        boolean fila(int numero, List<String> celdas) throws Exception;
    }

    /** Máximo de columnas que se leen (los archivos a veces traen 256 columnas vacías). */
    private final int maxColumnas;

    public LectorXlsx(int maxColumnas) {
        this.maxColumnas = maxColumnas;
    }

    public static boolean esXlsx(File f) {
        try (InputStream is = new java.io.FileInputStream(f)) {
            return is.read() == 'P' && is.read() == 'K';
        } catch (IOException e) {
            return false;
        }
    }

    public void leer(File archivo, Fila receptor) throws Exception {
        try (ZipFile zip = new ZipFile(archivo)) {
            List<String> compartidos = leerCompartidos(zip);
            String hoja = rutaPrimeraHoja(zip);
            ZipEntry e = zip.getEntry(hoja);
            if (e == null) throw new IOException("El archivo no tiene hojas de cálculo.");
            try (InputStream is = zip.getInputStream(e)) {
                parser().parse(is, new HojaHandler(compartidos, receptor, maxColumnas));
            } catch (Detener ignorado) {
                // lectura detenida por el receptor
            }
        } catch (java.util.zip.ZipException z) {
            throw new IOException("El archivo no es un Excel (.xlsx) válido.");
        }
    }

    private static SAXParser parser() throws Exception {
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(false);
        return f.newSAXParser();
    }

    static String local(String qName, String localName) {
        String n = (qName != null && !qName.isEmpty()) ? qName : localName;
        if (n == null) return "";
        int i = n.indexOf(':');
        return i >= 0 ? n.substring(i + 1) : n;
    }

    // ------------------------------------------------------------------ hoja

    private static String rutaPrimeraHoja(ZipFile zip) throws Exception {
        String rid = null;
        ZipEntry wb = zip.getEntry("xl/workbook.xml");
        if (wb != null) {
            final String[] id = {null};
            try (InputStream is = zip.getInputStream(wb)) {
                parser().parse(is, new DefaultHandler() {
                    @Override
                    public void startElement(String uri, String ln, String qn, Attributes a) {
                        if (id[0] == null && local(qn, ln).equals("sheet")) {
                            for (int i = 0; i < a.getLength(); i++) {
                                if (local(a.getQName(i), a.getLocalName(i)).equals("id")) id[0] = a.getValue(i);
                            }
                        }
                    }
                });
            }
            rid = id[0];
        }
        ZipEntry rels = zip.getEntry("xl/_rels/workbook.xml.rels");
        if (rid != null && rels != null) {
            final String buscado = rid;
            final String[] destino = {null};
            try (InputStream is = zip.getInputStream(rels)) {
                parser().parse(is, new DefaultHandler() {
                    @Override
                    public void startElement(String uri, String ln, String qn, Attributes a) {
                        if (local(qn, ln).equals("Relationship") && buscado.equals(a.getValue("Id"))) {
                            destino[0] = a.getValue("Target");
                        }
                    }
                });
            }
            if (destino[0] != null) {
                String t = destino[0];
                if (t.startsWith("/")) t = t.substring(1);
                else if (!t.startsWith("xl/")) t = "xl/" + t;
                if (zip.getEntry(t) != null) return t;
            }
        }
        if (zip.getEntry("xl/worksheets/sheet1.xml") != null) return "xl/worksheets/sheet1.xml";
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            String n = en.nextElement().getName();
            if (n.startsWith("xl/worksheets/") && n.endsWith(".xml") && !n.contains("_rels")) return n;
        }
        return "xl/worksheets/sheet1.xml";
    }

    // ------------------------------------------------------------------ textos compartidos

    private static List<String> leerCompartidos(ZipFile zip) throws Exception {
        List<String> out = new ArrayList<>();
        ZipEntry e = zip.getEntry("xl/sharedStrings.xml");
        if (e == null) return out;
        try (InputStream is = zip.getInputStream(e)) {
            parser().parse(is, new DefaultHandler() {
                final StringBuilder si = new StringBuilder();
                boolean enT = false, enFonetica = false;

                @Override
                public void startElement(String uri, String ln, String qn, Attributes a) {
                    String n = local(qn, ln);
                    if (n.equals("si")) si.setLength(0);
                    else if (n.equals("rPh")) enFonetica = true;
                    else if (n.equals("t") && !enFonetica) enT = true;
                }

                @Override
                public void endElement(String uri, String ln, String qn) {
                    String n = local(qn, ln);
                    if (n.equals("si")) out.add(si.toString());
                    else if (n.equals("rPh")) enFonetica = false;
                    else if (n.equals("t")) enT = false;
                }

                @Override
                public void characters(char[] ch, int start, int length) {
                    if (enT) si.append(ch, start, length);
                }
            });
        }
        return out;
    }

    // ------------------------------------------------------------------ handler de hoja

    private static final class Detener extends SAXException {
        Detener() { super("detener"); }
    }

    private static final class HojaHandler extends DefaultHandler {
        private final List<String> compartidos;
        private final Fila receptor;
        private final int maxCol;
        private final List<String> fila = new ArrayList<>();
        private final StringBuilder valor = new StringBuilder();
        private int numFila = 0;
        private int col = -1;
        private String tipo = null;
        private boolean enValor = false;

        HojaHandler(List<String> compartidos, Fila receptor, int maxCol) {
            this.compartidos = compartidos;
            this.receptor = receptor;
            this.maxCol = maxCol;
        }

        @Override
        public void startElement(String uri, String ln, String qn, Attributes a) {
            String n = local(qn, ln);
            switch (n) {
                case "row": {
                    fila.clear();
                    String r = a.getValue("r");
                    numFila = r != null ? parseEntero(r, numFila + 1) : numFila + 1;
                    break;
                }
                case "c": {
                    String ref = a.getValue("r");
                    col = ref != null ? columna(ref) : fila.size();
                    tipo = a.getValue("t");
                    valor.setLength(0);
                    break;
                }
                case "v":
                case "t":
                    if (col >= 0) enValor = true;
                    break;
                default:
                    break;
            }
        }

        @Override
        public void endElement(String uri, String ln, String qn) throws SAXException {
            String n = local(qn, ln);
            switch (n) {
                case "v":
                case "t":
                    enValor = false;
                    break;
                case "c":
                    if (col >= 0 && col < maxCol) {
                        String v = interpretar(valor.toString(), tipo);
                        while (fila.size() <= col) fila.add("");
                        fila.set(col, v);
                    }
                    col = -1;
                    break;
                case "row":
                    try {
                        if (!receptor.fila(numFila, new ArrayList<>(fila))) throw new Detener();
                    } catch (SAXException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new SAXException(e);
                    }
                    break;
                default:
                    break;
            }
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (enValor) valor.append(ch, start, length);
        }

        private String interpretar(String v, String t) {
            if (t == null || t.equals("n")) return numero(v);
            switch (t) {
                case "s":
                    try {
                        int i = Integer.parseInt(v.trim());
                        return i >= 0 && i < compartidos.size() ? compartidos.get(i) : "";
                    } catch (NumberFormatException e) {
                        return "";
                    }
                case "b":
                    return "1".equals(v.trim()) ? "TRUE" : "FALSE";
                default: // str, inlineStr, e
                    return v;
            }
        }
    }

    /** Convierte un número de Excel a texto sin notación científica ni ".0" (ej. 7.401004071417E12 → 7401004071417). */
    static String numero(String v) {
        String s = v == null ? "" : v.trim();
        if (s.isEmpty()) return "";
        try {
            BigDecimal b = new BigDecimal(s).stripTrailingZeros();
            if (b.scale() < 0) b = b.setScale(0);
            return b.toPlainString();
        } catch (NumberFormatException e) {
            return s;
        }
    }

    /** "E8" → 4 (columna base 0). */
    static int columna(String ref) {
        int c = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = ref.charAt(i);
            if (ch >= 'A' && ch <= 'Z') c = c * 26 + (ch - 'A' + 1);
            else if (ch >= 'a' && ch <= 'z') c = c * 26 + (ch - 'a' + 1);
            else break;
        }
        return c - 1;
    }

    private static int parseEntero(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
