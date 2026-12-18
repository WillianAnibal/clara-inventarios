package com.clara.inventario.ui;

import android.app.Activity;
import android.text.InputFilter;
import android.widget.AutoCompleteTextView;

import androidx.appcompat.app.AlertDialog;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Repo;

import java.util.List;
import java.util.Locale;

/** Ayudas para los campos de lista (presentación, bodega, usuario). */
public final class Listas {

    private Listas() {}

    public interface Elegido { void ok(String valor); }

    public static String nombreLista(String tipo) {
        switch (tipo) {
            case DbHelper.CAT_PRESENTACION: return "presentaciones";
            case DbHelper.CAT_BODEGA: return "bodegas";
            case DbHelper.CAT_USUARIO: return "usuarios";
            default: return tipo.toLowerCase(Locale.ROOT);
        }
    }

    /** Conecta el campo con la lista filtrable. Muestra toda la lista al tocarlo. */
    public static void configurar(AutoCompleteTextView campo, List<String> valores) {
        campo.setAdapter(new FiltroAdapter(campo.getContext(), valores));
        campo.setThreshold(1);
        campo.setFilters(new InputFilter[]{new InputFilter.AllCaps()});
        campo.setOnClickListener(v -> mostrar(campo));
        campo.setOnFocusChangeListener((v, tieneFoco) -> { if (tieneFoco) mostrar(campo); });
    }

    public static void mostrar(AutoCompleteTextView campo) {
        if (campo.getAdapter() == null || campo.getWindowToken() == null) return;
        // Al tocar el campo se muestra todo si está vacío, o lo que coincida con lo escrito
        campo.post(() -> {
            try {
                if (campo.getText().length() == 0) {
                    ((FiltroAdapter) campo.getAdapter()).getFilter().filter(null, c -> campo.showDropDown());
                } else {
                    ((FiltroAdapter) campo.getAdapter()).getFilter().filter(campo.getText(), c -> campo.showDropDown());
                }
            } catch (Exception ignorado) { }
        });
    }

    /**
     * Verifica que el valor exista en la lista. Si no existe, pregunta si se agrega.
     * Llama a {@code ok} con el valor tal como está guardado en la lista.
     */
    public static void validar(Activity act, Repo repo, String tipo, String texto, Elegido ok, Runnable cancelado) {
        String v = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        if (v.isEmpty()) {
            if (cancelado != null) cancelado.run();
            return;
        }
        String existe = repo.buscarEnCatalogo(tipo, v);
        if (existe != null) {
            ok.ok(existe);
            return;
        }
        new AlertDialog.Builder(act)
                .setTitle("No está en la lista")
                .setMessage("\"" + v + "\" no está en la lista de " + nombreLista(tipo) + ".\n\n¿Desea agregarlo a la lista?")
                .setPositiveButton("Sí, agregar", (d, w) -> {
                    repo.agregarCatalogo(tipo, v);
                    ok.ok(v);
                })
                .setNegativeButton("No", (d, w) -> { if (cancelado != null) cancelado.run(); })
                .setOnCancelListener(d -> { if (cancelado != null) cancelado.run(); })
                .show();
    }
}
