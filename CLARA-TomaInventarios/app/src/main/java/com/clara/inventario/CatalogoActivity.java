package com.clara.inventario;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Repo;
import com.clara.inventario.ui.FilaAdapter;
import com.clara.inventario.ui.Listas;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mantenimiento de listas: agregar, modificar y eliminar presentaciones, bodegas o usuarios. */
public class CatalogoActivity extends AppCompatActivity {

    public static final String EXTRA_TIPO = "tipo";

    private Repo repo;
    private String tipo;
    private FilaAdapter<Repo.Entrada> adapter;
    private EditText edtBuscar;
    private TextView txtResumen, txtVacio;
    private List<Repo.Entrada> todos = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        repo = new Repo(this);
        tipo = getIntent().getStringExtra(EXTRA_TIPO);
        if (tipo == null) tipo = DbHelper.CAT_PRESENTACION;
        String nombre = Listas.nombreLista(tipo);
        setTitle("Lista de " + nombre);

        edtBuscar = findViewById(R.id.edtBuscar);
        ((TextInputLayout) findViewById(R.id.tilBuscar)).setHint("Buscar en " + nombre);
        txtResumen = findViewById(R.id.txtResumen);
        txtVacio = findViewById(R.id.txtVacio);
        RecyclerView lista = findViewById(R.id.lista);
        lista.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FilaAdapter<>(new FilaAdapter.Presentador<Repo.Entrada>() {
            public String titulo(Repo.Entrada e) { return e.nombre; }
            public String detalle(Repo.Entrada e) { return ""; }
            public String valor(Repo.Entrada e) { return ""; }
        }, this::opciones);
        lista.setAdapter(adapter);

        MaterialButton btn = findViewById(R.id.btnAccion);
        btn.setVisibility(View.VISIBLE);
        btn.setText("Agregar");
        btn.setOnClickListener(v -> editar(null));

        edtBuscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { filtrar(); }
        });
        cargar();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void cargar() {
        todos = repo.catalogo(tipo);
        filtrar();
    }

    private static String normal(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }

    private void filtrar() {
        String q = normal(edtBuscar.getText().toString().trim());
        List<Repo.Entrada> vis = new ArrayList<>();
        for (Repo.Entrada e : todos) if (q.isEmpty() || normal(e.nombre).contains(q)) vis.add(e);
        adapter.poner(vis);
        txtResumen.setText(vis.size() + " de " + todos.size() + " · toque un elemento para modificarlo o eliminarlo");
        txtVacio.setVisibility(vis.isEmpty() ? View.VISIBLE : View.GONE);
        txtVacio.setText("Sin elementos. Use AGREGAR.");
    }

    private void opciones(Repo.Entrada e) {
        new AlertDialog.Builder(this)
                .setTitle(e.nombre)
                .setItems(new String[]{"Modificar", "Eliminar"}, (d, w) -> {
                    if (w == 0) editar(e);
                    else eliminar(e);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void eliminar(Repo.Entrada e) {
        new AlertDialog.Builder(this)
                .setTitle("¿Eliminar de la lista?")
                .setMessage("\"" + e.nombre + "\"\n\nLos registros ya guardados no se modifican.")
                .setPositiveButton("Eliminar", (d, w) -> {
                    repo.eliminarCatalogo(e.id);
                    cargar();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void editar(Repo.Entrada e) {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        campo.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(60)});
        campo.setTextSize(20);
        campo.setSingleLine(true);
        if (e != null) {
            campo.setText(e.nombre);
            campo.setSelection(campo.length());
        } else if (edtBuscar.length() > 0) {
            campo.setText(edtBuscar.getText().toString().toUpperCase(Locale.ROOT));
            campo.setSelection(campo.length());
        }
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(campo);

        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(e == null ? "Agregar" : "Modificar")
                .setView(box)
                .setPositiveButton("Guardar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        d.setOnShowListener(x -> {
            campo.requestFocus();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
                String v = campo.getText().toString().trim().replaceAll("\\s+", " ");
                if (v.isEmpty()) { campo.setError("Escriba un nombre"); return; }
                boolean ok = e == null ? repo.agregarCatalogo(tipo, v) : repo.modificarCatalogo(e.id, v);
                if (!ok) {
                    campo.setError("Ya existe en la lista");
                    return;
                }
                Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show();
                d.dismiss();
                edtBuscar.setText("");
                cargar();
            });
        });
        if (d.getWindow() != null) {
            d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
    }
}
