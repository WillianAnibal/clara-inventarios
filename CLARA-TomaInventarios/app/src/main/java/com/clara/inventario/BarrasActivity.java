package com.clara.inventario;

import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.clara.inventario.barras.BaseBarras;
import com.clara.inventario.scanner.DataWedge;
import com.clara.inventario.ui.Aviso;
import com.clara.inventario.ui.BaseActivity;
import com.clara.inventario.util.DateUtil;

import java.util.List;

/** Base de códigos de barra: actualizar desde Google Drive, cambiar enlace, cargar desde archivo y probar. */
public class BarrasActivity extends BaseActivity {

    private TextView txtEstado, txtEnlace, txtPrueba;
    private EditText edtPrueba;
    private ActivityResultLauncher<String[]> elegirArchivo;

    private final BroadcastReceiver receptor = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String d = DataWedge.datos(intent);
            if (d != null) {
                edtPrueba.setText(d.trim());
                probar();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_barras);
        setTitle("Códigos de barra");
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        txtEstado = findViewById(R.id.txtEstadoBase);
        txtEnlace = findViewById(R.id.txtEnlace);
        txtPrueba = findViewById(R.id.txtPrueba);
        edtPrueba = findViewById(R.id.edtPrueba);

        findViewById(R.id.btnActualizar).setOnClickListener(v -> actualizarDrive());
        findViewById(R.id.btnEnlace).setOnClickListener(v -> cambiarEnlace());
        findViewById(R.id.btnArchivo).setOnClickListener(v ->
                elegirArchivo.launch(new String[]{
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/octet-stream", "*/*"}));
        edtPrueba.setOnEditorActionListener((v, a, e) -> {
            if (a == EditorInfo.IME_ACTION_SEARCH || a == EditorInfo.IME_ACTION_DONE) { probar(); return true; }
            return false;
        });
        elegirArchivo = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::cargarArchivo);
        refrescar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(DataWedge.ACCION_LECTURA);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        ContextCompat.registerReceiver(this, receptor, f, ContextCompat.RECEIVER_EXPORTED);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { unregisterReceiver(receptor); } catch (Exception ignorado) { }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void refrescar() {
        int n = BaseBarras.cantidad(this);
        long f = BaseBarras.ultimaActualizacion(this);
        if (n == 0) {
            txtEstado.setText("La base está vacía.\nPresione ACTUALIZAR (con Internet) o cargue el archivo Excel.");
        } else {
            txtEstado.setText(n + " códigos de barra guardados en el teléfono"
                    + (f > 0 ? "\nÚltima actualización: " + DateUtil.fechaHora(f) : "")
                    + (BaseBarras.origen(this).isEmpty() ? "" : "\nOrigen: " + BaseBarras.origen(this)));
        }
        txtEnlace.setText(BaseBarras.enlace(this));
    }

    private interface Tarea { int ejecutar(BaseBarras.Progreso p) throws Exception; }

    @SuppressWarnings("deprecation")
    private void ejecutar(String titulo, Tarea tarea) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle(titulo);
        pd.setMessage("Iniciando…");
        pd.setCancelable(false);
        pd.show();
        new Thread(() -> {
            int n = -1;
            String error = null;
            try {
                n = tarea.ejecutar(msg -> runOnUiThread(() -> pd.setMessage(msg)));
            } catch (Throwable e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final int total = n;
            final String err = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                pd.dismiss();
                refrescar();
                if (err != null) {
                    Aviso.error(this);
                    new AlertDialog.Builder(this).setTitle("No se pudo actualizar")
                            .setMessage(err + "\n\nLa información anterior se conserva.")
                            .setPositiveButton("Aceptar", null).show();
                } else {
                    Aviso.ok(this);
                    new AlertDialog.Builder(this).setTitle("Base actualizada")
                            .setMessage("Se cargaron " + total + " códigos de barra.\nYa puede usar el modo BARRA sin Internet.")
                            .setPositiveButton("Aceptar", null).show();
                }
            });
        }).start();
    }

    private void actualizarDrive() {
        Context app = getApplicationContext();
        ejecutar("Actualizando desde Google Drive", p -> BaseBarras.actualizarDesdeDrive(app, p));
    }

    private void cargarArchivo(Uri uri) {
        if (uri == null) return;
        Context app = getApplicationContext();
        ejecutar("Cargando archivo", p -> BaseBarras.importarDesdeUri(app, uri, p));
    }

    private void cambiarEnlace() {
        EditText campo = new EditText(this);
        campo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        campo.setText(BaseBarras.enlace(this));
        campo.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(campo);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Enlace del archivo")
                .setMessage("Pegue el enlace del Excel en Google Drive. El archivo debe estar compartido como "
                        + "\"Cualquier persona con el vínculo – Lector\".")
                .setView(box)
                .setPositiveButton("Guardar", null)
                .setNeutralButton("Restablecer", null)
                .setNegativeButton("Cancelar", null)
                .create();
        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
                String e = campo.getText().toString().trim();
                if (!BaseBarras.enlaceValido(e)) {
                    campo.setError("Enlace no válido");
                    return;
                }
                BaseBarras.guardarEnlace(this, e);
                d.dismiss();
                refrescar();
            });
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(b -> campo.setText(BaseBarras.ENLACE_INICIAL));
        });
        d.show();
    }

    private void probar() {
        String c = edtPrueba.getText().toString().trim();
        if (c.isEmpty()) return;
        List<BaseBarras.Producto> r = BaseBarras.buscar(this, c);
        if (r.isEmpty()) {
            txtPrueba.setText("✗ No encontrado: " + c);
            Aviso.error(this);
        } else {
            StringBuilder sb = new StringBuilder("✔ Encontrado:\n");
            for (BaseBarras.Producto p : r) sb.append("\n").append(p.toString()).append("\n");
            txtPrueba.setText(sb.toString());
            Aviso.ok(this);
        }
    }
}
