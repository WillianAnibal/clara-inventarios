package com.clara.inventario;

import com.clara.inventario.ui.BaseActivity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Item;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.scanner.DataWedge;
import com.clara.inventario.util.DateUtil;
import com.clara.inventario.util.Respaldo;

/** Pantalla de inicio. */
public class MainActivity extends BaseActivity {

    private Repo repo;
    private Button btnContinuar;
    private TextView txtEnCurso;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        repo = new Repo(this);

        btnContinuar = findViewById(R.id.btnContinuar);
        txtEnCurso = findViewById(R.id.txtEnCurso);
        ((TextView) findViewById(R.id.txtVersion)).setText("Versión " + BuildConfigInfo.version(this)
                + " · Funciona sin Internet");

        btnContinuar.setOnClickListener(v -> {
            Sesion s = repo.sesionAbierta();
            if (s != null) abrirInventario(s.id);
        });
        findViewById(R.id.btnNueva).setOnClickListener(v -> nueva());
        findViewById(R.id.btnHistorial).setOnClickListener(v ->
                startActivity(new Intent(this, HistorialActivity.class)));
        findViewById(R.id.btnPresentaciones).setOnClickListener(v -> catalogo(DbHelper.CAT_PRESENTACION));
        findViewById(R.id.btnBodegas).setOnClickListener(v -> catalogo(DbHelper.CAT_BODEGA));
        findViewById(R.id.btnUsuarios).setOnClickListener(v -> catalogo(DbHelper.CAT_USUARIO));
        findViewById(R.id.btnBarras).setOnClickListener(v ->
                startActivity(new Intent(this, BarrasActivity.class)));
        findViewById(R.id.btnRespaldos).setOnClickListener(v ->
                startActivity(new Intent(this, RespaldosActivity.class)));
        findViewById(R.id.btnEscaner).setOnClickListener(v -> {
            DataWedge.configurar(this);
            new AlertDialog.Builder(this)
                    .setTitle("Escáner Zebra")
                    .setMessage("Se configuró el perfil \"" + DataWedge.PERFIL + "\" en DataWedge.\n\n"
                            + "Use el gatillo amarillo de la TC22 para leer los códigos QR dentro de la toma de inventario.\n\n"
                            + "Si su equipo no es Zebra, use el botón CÁMARA dentro de la toma.")
                    .setPositiveButton("Entendido", null)
                    .show();
        });

        // Configurar el escáner y hacer respaldo automático diario (en segundo plano)
        DataWedge.configurar(this);
        new Thread(() -> Respaldo.automatico(getApplicationContext())).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sesion s = repo.sesionAbierta();
        if (s != null) {
            btnContinuar.setVisibility(View.VISIBLE);
            txtEnCurso.setVisibility(View.VISIBLE);
            txtEnCurso.setText("Toma en curso: " + s.bodega + " · " + s.usuario + " · Lab. " + s.laboratorio
                    + "\nIniciada: " + DateUtil.fechaCorta(s.inicio) + " · " + s.lineas + " líneas · "
                    + Item.formatoCantidad(s.unidades) + " unidades");
        } else {
            btnContinuar.setVisibility(View.GONE);
            txtEnCurso.setVisibility(View.GONE);
        }
    }

    private void nueva() {
        Sesion s = repo.sesionAbierta();
        if (s != null) {
            new AlertDialog.Builder(this)
                    .setTitle("Hay una toma en curso")
                    .setMessage("Ya existe una toma abierta (" + s.bodega + " · " + s.usuario + ", "
                            + s.lineas + " líneas).\n\nPara iniciar una nueva, primero finalice la toma en curso.")
                    .setPositiveButton("Continuar la toma", (d, w) -> abrirInventario(s.id))
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        startActivity(new Intent(this, EncabezadoActivity.class));
    }

    private void abrirInventario(long id) {
        Intent i = new Intent(this, InventarioActivity.class);
        i.putExtra(InventarioActivity.EXTRA_SESION, id);
        startActivity(i);
    }

    private void catalogo(String tipo) {
        Intent i = new Intent(this, CatalogoActivity.class);
        i.putExtra(CatalogoActivity.EXTRA_TIPO, tipo);
        startActivity(i);
    }

    /** Lee la versión desde el PackageManager (evita depender de BuildConfig). */
    static final class BuildConfigInfo {
        static String version(AppCompatActivity a) {
            try {
                return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            } catch (Exception e) {
                Toast.makeText(a, e.getMessage(), Toast.LENGTH_SHORT).show();
                return "";
            }
        }
    }
}
