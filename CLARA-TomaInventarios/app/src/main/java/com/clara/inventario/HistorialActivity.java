package com.clara.inventario;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.clara.inventario.db.Item;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.export.Compartir;
import com.clara.inventario.export.Exportador;
import com.clara.inventario.ui.FilaAdapter;
import com.clara.inventario.util.DateUtil;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Inventarios grabados: ver, volver a enviar, guardar de nuevo en el teléfono, continuar o reabrir. */
public class HistorialActivity extends AppCompatActivity {

    private Repo repo;
    private FilaAdapter<Sesion> adapter;
    private EditText edtBuscar;
    private TextView txtResumen, txtVacio;
    private List<Sesion> todas = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista);
        setTitle("Inventarios grabados");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        repo = new Repo(this);

        edtBuscar = findViewById(R.id.edtBuscar);
        ((TextInputLayout) findViewById(R.id.tilBuscar)).setHint("Buscar por usuario, laboratorio o bodega");
        txtResumen = findViewById(R.id.txtResumen);
        txtVacio = findViewById(R.id.txtVacio);
        RecyclerView lista = findViewById(R.id.lista);
        lista.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FilaAdapter<>(new FilaAdapter.Presentador<Sesion>() {
            public String titulo(Sesion s) {
                return (s.abierta() ? "● EN CURSO · " : "") + s.usuario + " · Lab. " + s.laboratorio;
            }
            public String detalle(Sesion s) {
                return s.bodega + "\nInicio: " + DateUtil.fechaCorta(s.inicio)
                        + (s.fin > 0 ? "\nFin: " + DateUtil.fechaCorta(s.fin) : "")
                        + "\n" + s.lineas + " líneas · " + Item.formatoCantidad(s.unidades) + " unidades"
                        + (s.archivo.isEmpty() ? "" : "\nArchivo: " + s.archivo + ".xlsx");
            }
            public String valor(Sesion s) { return ""; }
        }, this::opciones);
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
        todas = repo.sesiones();
        filtrar();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void filtrar() {
        String q = edtBuscar.getText().toString().trim().toUpperCase(Locale.ROOT);
        List<Sesion> vis = new ArrayList<>();
        for (Sesion s : todas) {
            String t = (s.usuario + " " + s.laboratorio + " " + s.bodega + " " + s.archivo).toUpperCase(Locale.ROOT);
            if (q.isEmpty() || t.contains(q)) vis.add(s);
        }
        adapter.poner(vis);
        txtResumen.setText(vis.size() + " tomas de inventario");
        txtVacio.setVisibility(vis.isEmpty() ? View.VISIBLE : View.GONE);
        txtVacio.setText("No hay inventarios grabados.");
    }

    private void opciones(Sesion s) {
        List<String> ops = new ArrayList<>();
        List<Runnable> acciones = new ArrayList<>();
        ops.add("Ver registros");
        acciones.add(() -> {
            Intent i = new Intent(this, RegistrosActivity.class);
            i.putExtra(RegistrosActivity.EXTRA_SESION, s.id);
            startActivity(i);
        });
        if (s.abierta()) {
            ops.add("Continuar la toma");
            acciones.add(() -> {
                Intent i = new Intent(this, InventarioActivity.class);
                i.putExtra(InventarioActivity.EXTRA_SESION, s.id);
                startActivity(i);
            });
        } else {
            ops.add("Enviar / reenviar archivo");
            acciones.add(() -> exportar(s, true));
            ops.add("Guardar Excel y CSV en el teléfono");
            acciones.add(() -> exportar(s, false));
            ops.add("Reabrir la toma (para corregir)");
            acciones.add(() -> reabrir(s));
        }
        new AlertDialog.Builder(this)
                .setTitle(s.usuario + " · Lab. " + s.laboratorio)
                .setItems(ops.toArray(new String[0]), (d, w) -> acciones.get(w).run())
                .setNegativeButton("Cerrar", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void exportar(Sesion s, boolean enviar) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Generando archivos…");
        pd.setCancelable(false);
        pd.show();
        Context app = getApplicationContext();
        new Thread(() -> {
            Exportador.Resultado r = null;
            String err = null;
            try {
                r = Exportador.exportar(app, s.id);
            } catch (Exception e) {
                err = e.getMessage();
            }
            final Exportador.Resultado res = r;
            final String error = err;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                pd.dismiss();
                if (res == null) {
                    new AlertDialog.Builder(this).setTitle("Error").setMessage("No se pudo generar el archivo: " + error)
                            .setPositiveButton("Aceptar", null).show();
                } else if (enviar) {
                    Compartir.elegirYEnviar(this, res, null);
                } else {
                    new AlertDialog.Builder(this).setTitle("Archivos guardados")
                            .setMessage("Se guardaron en la memoria del teléfono:\n\n" + res.rutaVisible
                                    + "\nDescargas/" + Exportador.CARPETA + "/" + res.nombreBase + ".csv")
                            .setPositiveButton("Aceptar", null).show();
                }
            });
        }).start();
    }

    private void reabrir(Sesion s) {
        Sesion abierta = repo.sesionAbierta();
        if (abierta != null) {
            new AlertDialog.Builder(this).setTitle("Hay una toma en curso")
                    .setMessage("Finalice primero la toma en curso (" + abierta.usuario + " · Lab. " + abierta.laboratorio + ").")
                    .setPositiveButton("Aceptar", null).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("¿Reabrir la toma?")
                .setMessage("Podrá agregar, corregir o eliminar registros. Al finalizarla de nuevo se actualizará la fecha de cierre y se regenerará el archivo.")
                .setPositiveButton("Reabrir", (d, w) -> {
                    repo.reabrirSesion(s.id);
                    Intent i = new Intent(this, InventarioActivity.class);
                    i.putExtra(InventarioActivity.EXTRA_SESION, s.id);
                    startActivity(i);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
