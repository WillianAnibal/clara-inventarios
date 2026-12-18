package com.clara.inventario;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.clara.inventario.ui.FilaAdapter;
import com.clara.inventario.util.DateUtil;
import com.clara.inventario.util.Respaldo;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.Arrays;
import java.util.Locale;

/** Respaldos locales de toda la información (sin Internet). */
public class RespaldosActivity extends AppCompatActivity {

    private FilaAdapter<File> adapter;
    private TextView txtResumen, txtVacio;
    private ActivityResultLauncher<String[]> elegirArchivo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista);
        setTitle("Respaldos");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        findViewById(R.id.tilBuscar).setVisibility(View.GONE);
        txtResumen = findViewById(R.id.txtResumen);
        txtVacio = findViewById(R.id.txtVacio);
        RecyclerView lista = findViewById(R.id.lista);
        lista.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FilaAdapter<>(new FilaAdapter.Presentador<File>() {
            public String titulo(File f) { return DateUtil.fechaHora(f.lastModified()); }
            public String detalle(File f) {
                return f.getName() + " · " + String.format(Locale.US, "%.1f KB", f.length() / 1024.0);
            }
            public String valor(File f) { return ""; }
        }, this::opciones);
        lista.setAdapter(adapter);

        MaterialButton btn = findViewById(R.id.btnAccion);
        btn.setVisibility(View.VISIBLE);
        btn.setText("Crear respaldo ahora");
        btn.setOnClickListener(v -> crear());

        elegirArchivo = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::restaurarUri);
        cargar();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Restaurar desde archivo…");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) {
            elegirArchivo.launch(new String[]{"*/*"});
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void cargar() {
        File[] f = Respaldo.listar(this);
        adapter.poner(Arrays.asList(f));
        txtResumen.setText("Se crea un respaldo automático al día y al finalizar cada toma.\n"
                + "Copias visibles en: Descargas/" + Respaldo.SUBCARPETA
                + "\nMenú ⋮ → Restaurar desde archivo, para recuperar un respaldo copiado de otro equipo.");
        txtVacio.setVisibility(f.length == 0 ? View.VISIBLE : View.GONE);
        txtVacio.setText("Aún no hay respaldos.");
    }

    private void crear() {
        try {
            Respaldo.crear(this, "manual");
            Toast.makeText(this, "Respaldo creado", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo crear: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        cargar();
    }

    private void opciones(File f) {
        new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setItems(new String[]{"Enviar / compartir respaldo", "Restaurar este respaldo"}, (d, w) -> {
                    if (w == 0) compartir(f);
                    else confirmarRestaurar(() -> {
                        try {
                            Respaldo.restaurarDesdeArchivo(this, f);
                            exito();
                        } catch (Exception e) {
                            error(e);
                        }
                    });
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private void compartir(File f) {
        try {
            Uri u = FileProvider.getUriForFile(this, getPackageName() + ".archivos", f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.putExtra(Intent.EXTRA_SUBJECT, "Respaldo CLARA " + f.getName());
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Enviar respaldo con…"));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo compartir: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void restaurarUri(Uri uri) {
        if (uri == null) return;
        confirmarRestaurar(() -> {
            try {
                Respaldo.restaurarDesdeUri(this, uri);
                exito();
            } catch (Exception e) {
                error(e);
            }
        });
    }

    private void confirmarRestaurar(Runnable r) {
        new AlertDialog.Builder(this)
                .setTitle("¿Restaurar respaldo?")
                .setMessage("La información actual se reemplazará por la del respaldo.\n\n"
                        + "Antes de restaurar se guardará automáticamente un respaldo de los datos actuales.")
                .setPositiveButton("Restaurar", (d, w) -> r.run())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void exito() {
        cargar();
        new AlertDialog.Builder(this).setTitle("Respaldo restaurado")
                .setMessage("La información se restauró correctamente.")
                .setPositiveButton("Aceptar", null).show();
    }

    private void error(Exception e) {
        new AlertDialog.Builder(this).setTitle("No se pudo restaurar")
                .setMessage(String.valueOf(e.getMessage()))
                .setPositiveButton("Aceptar", null).show();
    }
}
