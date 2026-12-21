package com.clara.inventario.ui;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.Filter;

import androidx.annotation.NonNull;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adaptador para listas desplegables que filtra mientras se escribe.
 * Coincide en cualquier parte del texto, sin importar mayúsculas ni tildes
 * (p. ej. "tira 1" muestra TIRA DE 10, TIRA DE 12, TIRA DE 15...).
 */
public class FiltroAdapter extends ArrayAdapter<String> {

    private final List<String> todos;
    private final List<String> visibles;

    public FiltroAdapter(Context ctx, List<String> valores) {
        this(ctx, valores, new ArrayList<>(valores));
    }

    private FiltroAdapter(Context ctx, List<String> valores, List<String> visibles) {
        super(ctx, com.clara.inventario.R.layout.item_dropdown, visibles);
        this.todos = new ArrayList<>(valores);
        this.visibles = visibles;
    }

    static String normal(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT).trim();
    }

    @NonNull
    @Override
    public Filter getFilter() {
        return new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence q) {
                List<String> res = new ArrayList<>();
                String consulta = normal(q == null ? "" : q.toString());
                if (consulta.isEmpty()) {
                    res.addAll(todos);
                } else {
                    String[] partes = consulta.split("\\s+");
                    List<String> empiezan = new ArrayList<>();
                    for (String v : todos) {
                        String nv = normal(v);
                        boolean ok = true;
                        for (String p : partes) {
                            if (!nv.contains(p)) { ok = false; break; }
                        }
                        if (ok) {
                            if (nv.startsWith(consulta)) empiezan.add(v); else res.add(v);
                        }
                    }
                    res.addAll(0, empiezan);
                }
                FilterResults fr = new FilterResults();
                fr.values = res;
                fr.count = res.size();
                return fr;
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void publishResults(CharSequence q, FilterResults r) {
                visibles.clear();
                if (r.values != null) visibles.addAll((List<String>) r.values);
                notifyDataSetChanged();
            }

            @Override
            public CharSequence convertResultToString(Object resultValue) {
                return (String) resultValue;
            }
        };
    }
}
