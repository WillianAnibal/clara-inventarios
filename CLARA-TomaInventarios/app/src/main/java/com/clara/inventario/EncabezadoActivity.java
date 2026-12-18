package com.clara.inventario;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.Spanned;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.ui.Listas;
import com.clara.inventario.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Locale;

/** Encabezado de la toma: bodega, usuario responsable, laboratorio, fecha/hora. */
public class EncabezadoActivity extends AppCompatActivity {

    public static final String EXTRA_SESION = "sesion_id"; // si viene, se edita el encabezado

    private Repo repo;
    private AutoCompleteTextView edtBodega, edtUsuario;
    private EditText edtLaboratorio;
    private TextInputLayout tilBodega, tilUsuario, tilLaboratorio;
    private long sesionId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_encabezado);
        repo = new Repo(this);
        sesionId = getIntent().getLongExtra(EXTRA_SESION, -1);
        setTitle(sesionId > 0 ? "Editar encabezado" : "Nueva toma de inventario");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        edtBodega = findViewById(R.id.edtBodega);
        edtUsuario = findViewById(R.id.edtUsuario);
        edtLaboratorio = findViewById(R.id.edtLaboratorio);
        tilBodega = findViewById(R.id.tilBodega);
        tilUsuario = findViewById(R.id.tilUsuario);
        tilLaboratorio = findViewById(R.id.tilLaboratorio);
        TextView txtFechas = findViewById(R.id.txtFechas);
        MaterialButton btn = findViewById(R.id.btnIniciar);

        Listas.configurar(edtBodega, repo.nombres(DbHelper.CAT_BODEGA));
        Listas.configurar(edtUsuario, repo.nombres(DbHelper.CAT_USUARIO));
        // Laboratorio: sólo alfanumérico (letras, números, espacio y guion), en mayúsculas
        edtLaboratorio.setFilters(new InputFilter[]{new InputFilter.AllCaps(), new InputFilter.LengthFilter(40),
                (CharSequence src, int start, int end, Spanned dest, int dstart, int dend) -> {
                    StringBuilder sb = new StringBuilder();
                    for (int i = start; i < end; i++) {
                        char c = src.charAt(i);
                        if (Character.isLetterOrDigit(c) || c == ' ' || c == '-') sb.append(c);
                    }
                    return sb.length() == end - start ? null : sb.toString();
                }});

        if (sesionId > 0) {
            Sesion s = repo.sesion(sesionId);
            if (s == null) { finish(); return; }
            if (savedInstanceState == null) {
                edtBodega.setText(s.bodega, false);
                edtUsuario.setText(s.usuario, false);
                edtLaboratorio.setText(s.laboratorio);
            }
            txtFechas.setText("Inicio: " + DateUtil.fechaHora(s.inicio) + "\nFin: se registra al finalizar la toma");
            btn.setText("Guardar cambios");
        } else {
            txtFechas.setText("Inicio: " + DateUtil.fechaHora(System.currentTimeMillis())
                    + " (se registra al iniciar)\nFin: se registra al finalizar la toma");
        }

        btn.setOnClickListener(v -> guardar());
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void guardar() {
        tilBodega.setError(null);
        tilUsuario.setError(null);
        tilLaboratorio.setError(null);
        String lab = edtLaboratorio.getText().toString().trim().toUpperCase(Locale.ROOT);
        if (edtBodega.getText().toString().trim().isEmpty()) {
            tilBodega.setError("Elija la bodega");
            edtBodega.requestFocus();
            return;
        }
        if (edtUsuario.getText().toString().trim().isEmpty()) {
            tilUsuario.setError("Elija el usuario responsable");
            edtUsuario.requestFocus();
            return;
        }
        if (lab.isEmpty()) {
            tilLaboratorio.setError("Ingrese el laboratorio");
            edtLaboratorio.requestFocus();
            return;
        }
        Listas.validar(this, repo, DbHelper.CAT_BODEGA, edtBodega.getText().toString(), bodega ->
                Listas.validar(this, repo, DbHelper.CAT_USUARIO, edtUsuario.getText().toString(), usuario -> {
                    if (sesionId > 0) {
                        repo.actualizarEncabezado(sesionId, bodega, usuario, lab);
                        finish();
                    } else {
                        Sesion abierta = repo.sesionAbierta();
                        long id = abierta != null ? abierta.id : repo.crearSesion(bodega, usuario, lab);
                        Intent i = new Intent(this, InventarioActivity.class);
                        i.putExtra(InventarioActivity.EXTRA_SESION, id);
                        startActivity(i);
                        finish();
                    }
                }, () -> { tilUsuario.setError("Elija un usuario de la lista"); edtUsuario.requestFocus(); }),
                () -> { tilBodega.setError("Elija una bodega de la lista"); edtBodega.requestFocus(); });
    }
}
