package com.clara.inventario.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.clara.inventario.R;

import java.util.ArrayList;
import java.util.List;

/** Adaptador genérico de filas (título, detalle y valor a la derecha). */
public class FilaAdapter<T> extends RecyclerView.Adapter<FilaAdapter.VH> {

    public interface Presentador<T> {
        String titulo(T t);
        String detalle(T t);
        String valor(T t);
    }

    public interface AlTocar<T> { void tocar(T t); }

    private final List<T> datos = new ArrayList<>();
    private final Presentador<T> presentador;
    private final AlTocar<T> alTocar;

    public FilaAdapter(Presentador<T> presentador, AlTocar<T> alTocar) {
        this.presentador = presentador;
        this.alTocar = alTocar;
    }

    @SuppressWarnings("NotifyDataSetChanged")
    public void poner(List<T> nuevos) {
        datos.clear();
        datos.addAll(nuevos);
        notifyDataSetChanged();
    }

    public static class VH extends RecyclerView.ViewHolder {
        final TextView titulo, detalle, valor;
        VH(View v) {
            super(v);
            titulo = v.findViewById(R.id.txtTitulo);
            detalle = v.findViewById(R.id.txtDetalle);
            valor = v.findViewById(R.id.txtValor);
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_fila, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        T t = datos.get(pos);
        h.titulo.setText(presentador.titulo(t));
        String d = presentador.detalle(t);
        h.detalle.setText(d);
        h.detalle.setVisibility(d == null || d.isEmpty() ? View.GONE : View.VISIBLE);
        String v = presentador.valor(t);
        h.valor.setText(v);
        h.valor.setVisibility(v == null || v.isEmpty() ? View.GONE : View.VISIBLE);
        h.itemView.setOnClickListener(x -> {
            int p = h.getBindingAdapterPosition();
            if (p != RecyclerView.NO_POSITION && alTocar != null) alTocar.tocar(datos.get(p));
        });
    }

    @Override
    public int getItemCount() {
        return datos.size();
    }
}
