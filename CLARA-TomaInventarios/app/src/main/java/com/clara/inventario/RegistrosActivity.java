package com.clara.inventario;

import com.clara.inventario.ui.BaseActivity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Item;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.ui.Aviso;
import com.clara.inventario.ui.FilaAdapter;
import com.clara.inventario.ui.Listas;
import com.clara.inventario.ui.SelectorFecha;
import com.clara.inventario.util.DateUtil;
import com.clara.inventario.util.QrData;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Registros de una toma: buscar, corregir y eliminar (sólo si la toma está abierta). */
public class RegistrosActivity extends BaseActivity {

    public static final String EXTRA_SESION = "sesion_id";

    private Repo repo;
    private long sesionId;
    private boolean editable;
    private FilaAdapter<Item> adapter;
    private EditText edtBuscar;
    private TextView txtResumen, txtVacio;
    private List<Item> todos = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        repo = new Repo(this);
        sesionId = getIntent().getLongExtra(EXTRA_SESION, -1);

        edtBuscar = findViewById(R.id.edtBuscar);
        ((TextInputLayout) findViewById(R.id.tilBuscar)).setHint("Buscar por código, descripción o lote");
        txtResumen = findViewById(R.id.txtResumen);
        txtVacio = findViewById(R.id.txtVacio);
        RecyclerView lista = findViewById(R.id.lista);
        lista.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FilaAdapter<>(new FilaAdapter.Presentador<Item>() {
            public String titulo(Item i) { return i.codigo + " · " + i.descripcion; }
            public String detalle(Item i) {
                return "Lote " + i.lote + " · Vence " + i.vencimiento + " · " + i.presentacion;
            }
            public String valor(Item i) { return Item.formatoCantidad(i.cantidad); }
        }, this::tocar);
        lista.setAdapter(adapter);

        edtBuscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { filtrar(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        cargar();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void cargar() {
        Sesion s = repo.sesion(sesionId);
        if (s == null) { finish(); return; }
        editable = s.abierta();
        setTitle(editable ? "Registros (toque para corregir)" : "Registros de la toma");
        todos = repo.items(sesionId);
        filtrar();
    }

    private void filtrar() {
        String q = edtBuscar.getText().toString().trim().toUpperCase(Locale.ROOT);
        List<Item> vis = new ArrayList<>();
        double total = 0;
        for (Item i : todos) {
            if (q.isEmpty() || i.codigo.toUpperCase(Locale.ROOT).contains(q)
                    || i.descripcion.toUpperCase(Locale.ROOT).contains(q)
                    || i.lote.toUpperCase(Locale.ROOT).contains(q)) {
                vis.add(i);
                total += i.cantidad;
            }
        }
        adapter.poner(vis);
        txtResumen.setText(vis.size() + " líneas · " + Item.formatoCantidad(total) + " unidades"
                + (q.isEmpty() ? "" : " (filtrado)"));
        txtVacio.setVisibility(vis.isEmpty() ? View.VISIBLE : View.GONE);
        txtVacio.setText(todos.isEmpty() ? "Aún no hay productos registrados." : "Sin coincidencias.");
    }

    private String detalleCompleto(Item i) {
        return i.codigo + " · " + i.descripcion
                + "\nLaboratorio: " + i.laboratorio
                + (i.ordenCompra.isEmpty() ? "" : "\nOrden de compra: " + i.ordenCompra)
                + (i.devolucion.isEmpty() ? "" : "\nAcepta devolución: " + QrData.devolucionTexto(i.devolucion))
                + (i.sede.isEmpty() ? "" : "\nSede: " + QrData.sedeTexto(i.sede))
                + (i.bodegaQr.isEmpty() ? "" : "\nBodega QR: " + i.bodegaQr)
                + (i.inicial.isEmpty() ? "" : "\nElaboró QR: " + i.inicial)
                + "\nRegistrado: " + DateUtil.fechaHora(i.creado);
    }

    private void tocar(Item i) {
        if (!editable) {
            new AlertDialog.Builder(this)
                    .setTitle("Detalle")
                    .setMessage(detalleCompleto(i) + "\n\nPresentación: " + i.presentacion + "\nLote: " + i.lote
                            + "\nVence: " + i.vencimiento + "\nCantidad: " + Item.formatoCantidad(i.cantidad))
                    .setPositiveButton("Cerrar", null)
                    .show();
            return;
        }
        View v = LayoutInflater.from(this).inflate(R.layout.dialogo_item, null);
        ((TextView) v.findViewById(R.id.txtProducto)).setText(detalleCompleto(i));
        MaterialAutoCompleteTextView pres = v.findViewById(R.id.edtPresentacion);
        EditText lote = v.findViewById(R.id.edtLote);
        EditText venc = v.findViewById(R.id.edtVencimiento);
        EditText cant = v.findViewById(R.id.edtCantidad);
        TextInputLayout tilVenc = v.findViewById(R.id.tilVencimiento);
        TextInputLayout tilCant = v.findViewById(R.id.tilCantidad);
        TextInputLayout tilPres = v.findViewById(R.id.tilPresentacion);
        Listas.configurar(pres, repo.nombres(DbHelper.CAT_PRESENTACION));
        pres.setText(i.presentacion, false);
        lote.setText(i.lote);
        venc.setText(i.vencimiento);
        cant.setText(Item.formatoCantidad(i.cantidad));
        venc.setOnClickListener(x -> SelectorFecha.mostrar(this, venc.getText().toString(), f -> {
            venc.setText(f);
            tilVenc.setError(null);
        }));

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Corregir registro")
                .setView(v)
                .setPositiveButton("Guardar", null)
                .setNeutralButton("Eliminar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
                tilVenc.setError(null);
                tilCant.setError(null);
                tilPres.setError(null);
                String f = DateUtil.normalizar(venc.getText().toString());
                Double c = InventarioActivity.numero(cant.getText().toString());
                if (f == null) { tilVenc.setError("Fecha no válida (dd/mm/aaaa)"); return; }
                if (c == null || c <= 0) { tilCant.setError("Cantidad mayor que cero"); return; }
                String l = lote.getText().toString().trim().toUpperCase(Locale.ROOT);
                Listas.validar(this, repo, DbHelper.CAT_PRESENTACION, pres.getText().toString(), p -> {
                    Item otro = repo.duplicado(sesionId, i.codigo, i.descripcion, l, f, i.id);
                    if (otro != null) {
                        Aviso.alerta(this);
                        new AlertDialog.Builder(this)
                                .setTitle("Ya existe")
                                .setMessage("Ya hay otro registro con el mismo código, lote y vencimiento (cantidad "
                                        + Item.formatoCantidad(otro.cantidad) + ").\n\n¿Desea unirlos sumando las cantidades?")
                                .setPositiveButton("Sí, unir", (q, w) -> {
                                    repo.sumarCantidad(otro.id, c);
                                    repo.eliminarItem(i.id);
                                    d.dismiss();
                                    cargar();
                                })
                                .setNegativeButton("No", null)
                                .show();
                        return;
                    }
                    i.presentacion = p;
                    i.lote = l;
                    i.vencimiento = f;
                    i.cantidad = c;
                    repo.actualizar(i);
                    Aviso.ok(this);
                    d.dismiss();
                    cargar();
                }, () -> tilPres.setError("Elija una presentación de la lista"));
            });
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(b ->
                    new AlertDialog.Builder(this)
                            .setTitle("¿Eliminar registro?")
                            .setMessage(i.codigo + " · Lote " + i.lote + " · Cantidad " + Item.formatoCantidad(i.cantidad))
                            .setPositiveButton("Eliminar", (q, w) -> {
                                repo.eliminarItem(i.id);
                                d.dismiss();
                                cargar();
                            })
                            .setNegativeButton("Cancelar", null)
                            .show());
        });
        d.show();
    }
}
