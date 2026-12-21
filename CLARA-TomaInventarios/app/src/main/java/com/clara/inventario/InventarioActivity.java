package com.clara.inventario;

import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.clara.inventario.db.DbHelper;
import com.clara.inventario.db.Item;
import com.clara.inventario.db.Repo;
import com.clara.inventario.db.Sesion;
import com.clara.inventario.export.Compartir;
import com.clara.inventario.export.Exportador;
import com.clara.inventario.export.Reporte;
import com.clara.inventario.scanner.DataWedge;
import com.clara.inventario.barras.BaseBarras;
import com.clara.inventario.ui.Aviso;
import com.clara.inventario.ui.BaseActivity;
import com.clara.inventario.ui.SelectorFecha;
import com.clara.inventario.ui.Listas;
import com.clara.inventario.util.DateUtil;
import com.clara.inventario.util.QrData;
import com.clara.inventario.util.QrParser;
import com.clara.inventario.util.Respaldo;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pantalla principal de la toma: escanear → presentación → cantidad → guardar → siguiente. */
public class InventarioActivity extends BaseActivity {

    public static final String EXTRA_SESION = "sesion_id";
    private static final String K_QR = "qr_actual";

    private Repo repo;
    private long sesionId;
    private Sesion sesion;

    private TextView txtEncabezado, txtEstado, txtUltimo;
    private EditText edtCodigo, edtDescripcion, edtLote, edtVencimiento, edtCantidad, edtLabItem;
    private MaterialAutoCompleteTextView edtPresentacion;
    private TextInputLayout tilCodigo, tilVencimiento, tilPresentacion, tilCantidad;
    private MaterialButton btnRegistros;
    private View barraInferior;

    /** Datos adicionales del QR leído (orden de compra, sede, etc.). */
    private QrData actual;
    private AlertDialog dialogo;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable estadoNormal = () -> estado(null, 0);

    private ActivityResultLauncher<Intent> lanzarOcrLote, lanzarOcrVence;
    /** Código de barras con el que se cargó el producto en pantalla (modo BARRA). */
    private String barraActual = null;

    private final BroadcastReceiver receptor = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String datos = DataWedge.datos(intent);
            if (datos != null) procesarLectura(datos);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_inventario);
        repo = new Repo(this);
        sesionId = getIntent().getLongExtra(EXTRA_SESION, -1);
        sesion = repo.sesion(sesionId);
        if (sesion == null || !sesion.abierta()) {
            Toast.makeText(this, "La toma no está disponible.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        setTitle("Toma de inventario");

        txtEncabezado = findViewById(R.id.txtEncabezado);
        txtEstado = findViewById(R.id.txtEstado);
        txtUltimo = findViewById(R.id.txtUltimo);
        edtCodigo = findViewById(R.id.edtCodigo);
        edtDescripcion = findViewById(R.id.edtDescripcion);
        edtLote = findViewById(R.id.edtLote);
        edtVencimiento = findViewById(R.id.edtVencimiento);
        edtCantidad = findViewById(R.id.edtCantidad);
        edtLabItem = findViewById(R.id.edtLabItem);
        edtPresentacion = findViewById(R.id.edtPresentacion);
        tilCodigo = findViewById(R.id.tilCodigo);
        tilVencimiento = findViewById(R.id.tilVencimiento);
        tilPresentacion = findViewById(R.id.tilPresentacion);
        tilCantidad = findViewById(R.id.tilCantidad);
        btnRegistros = findViewById(R.id.btnRegistros);
        barraInferior = findViewById(R.id.barraInferior);
        TextInputLayout tilLote = findViewById(R.id.tilLote);

        Listas.configurar(edtPresentacion, repo.nombres(DbHelper.CAT_PRESENTACION));
        edtPresentacion.setOnItemClickListener((p, v, pos, id) -> {
            tilPresentacion.setError(null);
            edtCantidad.requestFocus();
            teclado(edtCantidad, true);
        });

        // Laboratorio de la línea = primeros 3 caracteres del código
        edtCodigo.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                edtLabItem.setText(QrData.laboratorioDe(s.toString()));
                tilCodigo.setError(null);
            }
        });
        // Después del lote ("Siguiente" en el teclado) se abre el selector de fecha
        edtLote.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_DONE) {
                teclado(edtLote, false);
                edtVencimiento.performClick();
                return true;
            }
            return false;
        });
        edtCantidad.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) { guardar(); return true; }
            return false;
        });

        findViewById(R.id.btnGuardar).setOnClickListener(v -> guardar());
        findViewById(R.id.btnLimpiar).setOnClickListener(v -> {
            limpiar();
            estado(null, 0);
        });
        findViewById(R.id.btnEscanear).setOnClickListener(v -> {
            estado("Escanee el código QR de la etiqueta", 0);
            DataWedge.gatilloSuave(this);
        });
        findViewById(R.id.btnBarra).setOnClickListener(v -> {
            if (BaseBarras.cantidad(this) == 0) {
                avisoBaseVacia();
                return;
            }
            estado("Escanee el CÓDIGO DE BARRAS del producto", 0);
            DataWedge.gatilloSuave(this);
        });
        // Vencimiento: al tocar el campo se abre el selector de fecha (rodillos)
        edtVencimiento.setOnClickListener(v -> SelectorFecha.mostrar(this, edtVencimiento.getText().toString(), f -> {
            edtVencimiento.setText(f);
            tilVencimiento.setError(null);
            if (edtPresentacion.getText().toString().trim().isEmpty()) {
                edtPresentacion.requestFocus();
            } else {
                edtCantidad.requestFocus();
                teclado(edtCantidad, true);
            }
        }));
        findViewById(R.id.btnManual).setOnClickListener(v -> ingresoManual());
        btnRegistros.setOnClickListener(v -> {
            Intent i = new Intent(this, RegistrosActivity.class);
            i.putExtra(RegistrosActivity.EXTRA_SESION, sesionId);
            startActivity(i);
        });
        findViewById(R.id.btnFinalizar).setOnClickListener(v -> finalizar());

        tilLote.setEndIconOnClickListener(v -> abrirOcr(lanzarOcrLote));
        tilVencimiento.setEndIconOnClickListener(v -> abrirOcr(lanzarOcrVence));

        lanzarOcrLote = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == RESULT_OK && r.getData() != null) {
                elegirLote(r.getData().getStringExtra(CamaraActivity.EXTRA_TEXTO));
            }
        });
        lanzarOcrVence = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == RESULT_OK && r.getData() != null) {
                elegirVencimiento(r.getData().getStringExtra(CamaraActivity.EXTRA_TEXTO));
            }
        });

        // Ocultar la barra inferior mientras el teclado está abierto (más espacio para el formulario)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.raiz), (v, insets) -> {
            boolean tecladoVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            barraInferior.setVisibility(tecladoVisible ? View.GONE : View.VISIBLE);
            return insets;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!edtCodigo.getText().toString().trim().isEmpty() && !edtCantidad.getText().toString().trim().isEmpty()) {
                    new AlertDialog.Builder(InventarioActivity.this)
                            .setTitle("Producto sin guardar")
                            .setMessage("Hay un producto en pantalla que no se ha guardado. ¿Desea salir? La toma queda abierta y puede continuarla después.")
                            .setPositiveButton("Salir", (d, w) -> finish())
                            .setNegativeButton("Quedarme", null)
                            .show();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState != null) {
            String raw = savedInstanceState.getString(K_QR);
            if (raw != null) {
                try { actual = QrParser.parse(raw); } catch (QrParser.QrException ignorado) { actual = null; }
            }
        }
        DataWedge.configurar(this);
        refrescarEncabezado();
        estado(null, 0);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (actual != null) out.putString(K_QR, actual.raw);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(DataWedge.ACCION_LECTURA);
        // Con la categoría DEFAULT se reciben los intents de DataWedge vengan o no con categoría
        f.addCategory(Intent.CATEGORY_DEFAULT);
        ContextCompat.registerReceiver(this, receptor, f, ContextCompat.RECEIVER_EXPORTED);
        sesion = repo.sesion(sesionId);
        if (sesion == null || !sesion.abierta()) { finish(); return; }
        // La lista de presentaciones pudo cambiar en otra pantalla
        Listas.configurar(edtPresentacion, repo.nombres(DbHelper.CAT_PRESENTACION));
        refrescarEncabezado();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { unregisterReceiver(receptor); } catch (Exception ignorado) { }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "Editar encabezado");
        menu.add(0, 2, 1, "Configurar escáner");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) {
            Intent i = new Intent(this, EncabezadoActivity.class);
            i.putExtra(EncabezadoActivity.EXTRA_SESION, sesionId);
            startActivity(i);
            return true;
        } else if (item.getItemId() == 2) {
            DataWedge.configurar(this);
            Toast.makeText(this, "Perfil del escáner configurado", Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ Encabezado / estado

    private void refrescarEncabezado() {
        sesion = repo.sesion(sesionId);
        if (sesion == null) return;
        txtEncabezado.setText(sesion.bodega + "  ·  " + sesion.usuario + "  ·  Lab. " + sesion.laboratorio
                + "\nInicio: " + DateUtil.fechaCorta(sesion.inicio) + "   ·   " + sesion.lineas + " líneas   ·   "
                + Item.formatoCantidad(sesion.unidades) + " unidades");
        btnRegistros.setText("Registros (" + sesion.lineas + ")");
    }

    /** tipo: 0 normal, 1 éxito, 2 error, 3 alerta. */
    private void estado(String texto, int tipo) {
        handler.removeCallbacks(estadoNormal);
        int color;
        switch (tipo) {
            case 1: color = R.color.exito; break;
            case 2: color = R.color.error; break;
            case 3: color = R.color.alerta; break;
            default: color = R.color.verde;
        }
        txtEstado.setBackgroundColor(ContextCompat.getColor(this, color));
        if (texto == null) {
            texto = actual == null && edtCodigo.getText().toString().trim().isEmpty()
                    ? "Escanee el código QR del producto"
                    : "Ingrese presentación y cantidad, luego GUARDAR";
        }
        txtEstado.setText(texto);
        if (tipo == 1) handler.postDelayed(estadoNormal, 2500);
    }

    // ------------------------------------------------------------------ Lectura de QR

    private void procesarLectura(String datos) {
        if (dialogo != null && dialogo.isShowing()) {
            Aviso.alerta(this);
            Toast.makeText(this, "Primero responda la pregunta en pantalla", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!QrParser.pareceQr(datos)) {
            procesarBarra(datos.trim());
            return;
        }
        final QrData d;
        try {
            d = QrParser.parse(datos);
        } catch (QrParser.QrException e) {
            Aviso.error(this);
            estado("Código no válido", 2);
            dialogo = new AlertDialog.Builder(this)
                    .setTitle("No se pudo leer el código")
                    .setMessage(e.getMessage())
                    .setPositiveButton("Aceptar", null)
                    .show();
            return;
        }

        siNoHayPendiente(() -> cargar(d));
    }

    /** Si hay un producto con cantidad sin guardar, pregunta antes de reemplazarlo. */
    private void siNoHayPendiente(Runnable continuar) {
        boolean hayPendiente = (!edtCodigo.getText().toString().trim().isEmpty()
                || !edtDescripcion.getText().toString().trim().isEmpty())
                && !edtCantidad.getText().toString().trim().isEmpty();
        if (!hayPendiente) {
            continuar.run();
            return;
        }
        Aviso.alerta(this);
        dialogo = new AlertDialog.Builder(this)
                .setTitle("Producto sin guardar")
                .setMessage("El producto " + edtCodigo.getText() + " aún no se ha guardado.\n\n¿Descartarlo y cargar el nuevo código leído?")
                .setPositiveButton("Sí, cargar el nuevo", (x, w) -> continuar.run())
                .setNegativeButton("No", null)
                .show();
    }

    // ------------------------------------------------------------------ Modo BARRA

    private void avisoBaseVacia() {
        Aviso.error(this);
        dialogo = new AlertDialog.Builder(this)
                .setTitle("Base de códigos de barra vacía")
                .setMessage("Aún no se ha cargado la base de códigos de barra.\n\nEn la pantalla de inicio entre a "
                        + "CÓDIGOS DE BARRA y presione ACTUALIZAR (necesita Internet sólo esa vez).")
                .setPositiveButton("Aceptar", null)
                .show();
    }

    /** Lectura de un código de barras: busca el producto en la base guardada en el teléfono. */
    private void procesarBarra(String barra) {
        if (barra.isEmpty()) return;
        if (BaseBarras.cantidad(this) == 0) {
            avisoBaseVacia();
            return;
        }
        List<BaseBarras.Producto> encontrados = BaseBarras.buscar(this, barra);
        if (encontrados.isEmpty()) {
            Aviso.error(this);
            estado("Código de barras no encontrado", 2);
            dialogo = new AlertDialog.Builder(this)
                    .setTitle("Código no encontrado")
                    .setMessage("El código de barras " + barra + " no está en la base.\n\nPuede llenar todos los datos a mano.")
                    .setPositiveButton("Llenar a mano", (x, w) -> siNoHayPendiente(() -> {
                        limpiar();
                        barraActual = barra;
                        edtCodigo.requestFocus();
                        teclado(edtCodigo, true);
                        estado("Ingrese los datos del producto a mano", 0);
                    }))
                    .setNegativeButton("Cancelar", null)
                    .show();
            return;
        }
        if (encontrados.size() == 1) {
            siNoHayPendiente(() -> cargarProducto(encontrados.get(0), barra));
            return;
        }
        String[] opciones = new String[encontrados.size()];
        for (int i = 0; i < opciones.length; i++) opciones[i] = encontrados.get(i).toString();
        Aviso.alerta(this);
        dialogo = new AlertDialog.Builder(this)
                .setTitle("Elija el producto / presentación")
                .setItems(opciones, (x, w) -> siNoHayPendiente(() -> cargarProducto(encontrados.get(w), barra)))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void cargarProducto(BaseBarras.Producto p, String barra) {
        limpiar();
        barraActual = barra;
        edtCodigo.setText(p.artCodigo);
        edtDescripcion.setText(p.artDescripcion);
        if (p.preDescripcion != null && !p.preDescripcion.isEmpty()) {
            edtPresentacion.setText(p.preDescripcion.trim().toUpperCase(Locale.ROOT), false);
            edtPresentacion.dismissDropDown();
        }
        Aviso.ok(this);
        estado("Encontrado: " + p.artCodigo + " · Ingrese lote, vencimiento y cantidad", 0);
        edtLote.requestFocus();
        teclado(edtLote, true);
    }

    private void cargar(QrData d) {
        String venc = d.vencimiento;
        Item dup = d.vencimientoValido ? repo.duplicado(sesionId, d.codigo, d.descripcion, d.lote, venc, -1) : null;
        if (dup != null) {
            limpiar();
            manejarDuplicado(dup, null);
            return;
        }
        limpiar();
        actual = d;
        edtCodigo.setText(d.codigo);
        edtDescripcion.setText(d.descripcion);
        edtLote.setText(d.lote);
        edtVencimiento.setText(d.vencimiento);
        if (!d.vencimientoValido) {
            tilVencimiento.setError("Fecha no válida, corrija (dd/mm/aaaa)");
        }
        String pres = d.codigo.isEmpty() ? null : repo.ultimaPresentacion(d.codigo);
        if (pres != null) edtPresentacion.setText(pres, false);

        Aviso.ok(this);
        estado("Leído: " + (d.codigo.isEmpty() ? "QR sin código" : d.codigo) + " · Ingrese "
                + (pres == null ? "presentación y " : "") + "cantidad", d.codigo.isEmpty() ? 3 : 0);
        if (pres == null) {
            edtPresentacion.requestFocus();
            Listas.mostrar(edtPresentacion);
        } else {
            edtCantidad.requestFocus();
            teclado(edtCantidad, true);
        }
    }

    // ------------------------------------------------------------------ Duplicados

    /**
     * El producto (código + lote + vencimiento) ya fue ingresado en esta toma.
     * 1) ¿Necesita agregarlo? NO → se descarta el registro nuevo.
     * 2) SÍ → ¿Desea modificar la cantidad antes ingresada? Se ingresa la cantidad y se SUMA a la anterior.
     */
    private void manejarDuplicado(Item dup, Double cantidadNueva) {
        Aviso.alerta(this);
        estado("Producto ya ingresado", 3);
        dialogo = new AlertDialog.Builder(this)
                .setTitle("Producto ya ingresado")
                .setMessage("Este producto ya se ingresó en esta toma:\n\n"
                        + dup.codigo + " · " + dup.descripcion
                        + "\nLote: " + dup.lote + "   Vence: " + dup.vencimiento
                        + "\nPresentación: " + dup.presentacion
                        + "\nCantidad registrada: " + Item.formatoCantidad(dup.cantidad)
                        + "\n\n¿Necesita agregarlo?")
                .setCancelable(false)
                .setPositiveButton("Sí", (x, w) -> pedirCantidadASumar(dup, cantidadNueva))
                .setNegativeButton("No", (x, w) -> {
                    limpiar();
                    estado("Registro descartado (ya estaba ingresado)", 3);
                })
                .show();
    }

    private void pedirCantidadASumar(Item dup, Double sugerida) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        TextView info = new TextView(this);
        info.setTextSize(16);
        info.setText("Cantidad antes ingresada: " + Item.formatoCantidad(dup.cantidad)
                + "\n\nIngrese la cantidad a SUMAR:");
        EditText cant = new EditText(this);
        cant.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        cant.setTextSize(26);
        if (sugerida != null) cant.setText(Item.formatoCantidad(sugerida));
        box.addView(info);
        box.addView(cant);

        dialogo = new AlertDialog.Builder(this)
                .setTitle("¿Desea modificar la cantidad antes ingresada?")
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Sumar", null)
                .setNegativeButton("Cancelar", (x, w) -> {
                    limpiar();
                    estado("No se modificó la cantidad", 3);
                })
                .create();
        dialogo.setOnShowListener(di -> {
            cant.requestFocus();
            cant.selectAll();
            teclado(cant, true);
            dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
                Double c = numero(cant.getText().toString());
                if (c == null || c <= 0) {
                    cant.setError("Ingrese una cantidad mayor que cero");
                    Aviso.error(this);
                    return;
                }
                repo.sumarCantidad(dup.id, c);
                double total = dup.cantidad + c;
                dialogo.dismiss();
                limpiar();
                refrescarEncabezado();
                Aviso.ok(this);
                estado("✔ CANTIDAD SUMADA: " + Item.formatoCantidad(dup.cantidad) + " + "
                        + Item.formatoCantidad(c) + " = " + Item.formatoCantidad(total), 1);
                mostrarUltimo(dup.codigo, dup.descripcion, dup.lote, dup.vencimiento, dup.presentacion, total);
            });
        });
        dialogo.show();
    }

    // ------------------------------------------------------------------ Guardar

    private void guardar() {
        guardar(false);
    }

    private void guardar(boolean sinCodigoConfirmado) {
        tilCodigo.setError(null);
        tilVencimiento.setError(null);
        tilPresentacion.setError(null);
        tilCantidad.setError(null);

        String codigo = edtCodigo.getText().toString().trim().toUpperCase(Locale.ROOT);
        String lote = edtLote.getText().toString().trim().toUpperCase(Locale.ROOT);
        String vencTxt = edtVencimiento.getText().toString().trim();
        String presTxt = edtPresentacion.getText().toString().trim();
        Double cantidad = numero(edtCantidad.getText().toString());

        if (codigo.isEmpty() && edtDescripcion.getText().toString().trim().isEmpty()) {
            tilCodigo.setError("Escanee el QR / barra o ingrese el código");
            Aviso.error(this);
            estado("Falta el código del producto", 2);
            return;
        }
        String venc = DateUtil.normalizar(vencTxt);
        if (venc == null) {
            tilVencimiento.setError("Elija la fecha de vencimiento");
            edtVencimiento.performClick();
            Aviso.error(this);
            estado("Revise la fecha de vencimiento", 2);
            return;
        }
        if (presTxt.isEmpty()) {
            tilPresentacion.setError("Elija la presentación");
            edtPresentacion.requestFocus();
            Listas.mostrar(edtPresentacion);
            Aviso.error(this);
            estado("Falta la presentación", 2);
            return;
        }
        if (cantidad == null || cantidad <= 0) {
            tilCantidad.setError("Ingrese una cantidad mayor que cero");
            edtCantidad.requestFocus();
            teclado(edtCantidad, true);
            Aviso.error(this);
            estado("Falta la cantidad física", 2);
            return;
        }

        if (codigo.isEmpty() && !sinCodigoConfirmado) {
            Aviso.alerta(this);
            new AlertDialog.Builder(this)
                    .setTitle("Producto sin código")
                    .setMessage("La etiqueta no trae código de artículo.\n\n¿Guardar sin código? (también puede escribirlo en el campo Código)")
                    .setPositiveButton("Guardar sin código", (x, w) -> guardar(true))
                    .setNegativeButton("Escribir código", (x, w) -> {
                        edtCodigo.requestFocus();
                        teclado(edtCodigo, true);
                    })
                    .show();
            return;
        }

        Listas.validar(this, repo, DbHelper.CAT_PRESENTACION, presTxt, pres -> {
            Item dup = repo.duplicado(sesionId, codigo, edtDescripcion.getText().toString().trim(), lote, venc, -1);
            if (dup != null) {
                manejarDuplicado(dup, cantidad);
                return;
            }
            Item it = new Item();
            it.sesionId = sesionId;
            it.codigo = codigo;
            it.descripcion = edtDescripcion.getText().toString().trim();
            it.presentacion = pres;
            it.lote = lote;
            it.vencimiento = venc;
            it.cantidad = cantidad;
            it.laboratorio = QrData.laboratorioDe(codigo);
            if (actual != null && actual.codigo.equalsIgnoreCase(codigo)) {
                it.ordenCompra = actual.ordenCompra;
                it.devolucion = actual.devolucion;
                it.sede = actual.sede;
                it.inicial = actual.inicial;
                it.bodegaQr = actual.bodega;
                it.qrRaw = actual.raw;
            } else if (barraActual != null) {
                it.qrRaw = barraActual;
            }
            try {
                repo.insertar(it);
            } catch (Exception e) {
                Aviso.error(this);
                estado("ERROR AL GUARDAR", 2);
                new AlertDialog.Builder(this).setTitle("Error al guardar").setMessage(String.valueOf(e.getMessage()))
                        .setPositiveButton("Aceptar", null).show();
                return;
            }
            Aviso.ok(this);
            limpiar();
            refrescarEncabezado();
            estado("✔ REGISTRADO: " + it.codigo + " · " + Item.formatoCantidad(it.cantidad) + " " + it.presentacion, 1);
            mostrarUltimo(it.codigo, it.descripcion, it.lote, it.vencimiento, it.presentacion, it.cantidad);
        }, () -> {
            tilPresentacion.setError("Elija una presentación de la lista");
            edtPresentacion.requestFocus();
            Listas.mostrar(edtPresentacion);
        });
    }

    private void mostrarUltimo(String codigo, String desc, String lote, String venc, String pres, double cant) {
        txtUltimo.setVisibility(View.VISIBLE);
        txtUltimo.setText("Último registrado:\n" + codigo + " · " + desc + "\nLote " + lote + " · Vence " + venc
                + "\n" + Item.formatoCantidad(cant) + " " + pres);
    }

    private void limpiar() {
        actual = null;
        barraActual = null;
        edtCodigo.setText("");
        edtDescripcion.setText("");
        edtLote.setText("");
        edtVencimiento.setText("");
        edtPresentacion.setText("", false);
        edtCantidad.setText("");
        tilCodigo.setError(null);
        tilVencimiento.setError(null);
        tilPresentacion.setError(null);
        tilCantidad.setError(null);
        edtPresentacion.dismissDropDown();
        View f = getCurrentFocus();
        if (f != null) {
            teclado(f, false);
            f.clearFocus();
        }
    }

    static Double numero(String s) {
        if (s == null) return null;
        String t = s.trim().replace(',', '.');
        if (t.isEmpty()) return null;
        try {
            double v = Double.parseDouble(t);
            if (Double.isNaN(v) || Double.isInfinite(v)) return null;
            return v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void teclado(View v, boolean mostrar) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) return;
        if (mostrar) v.postDelayed(() -> imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT), 120);
        else imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    // ------------------------------------------------------------------ Ingreso manual / OCR

    /** Ingreso manual: directo a llenar el formulario a mano. */
    private void ingresoManual() {
        siNoHayPendiente(() -> {
            limpiar();
            edtCodigo.requestFocus();
            teclado(edtCodigo, true);
            estado("Ingrese los datos del producto a mano", 0);
        });
    }

    private void abrirOcr(ActivityResultLauncher<Intent> l) {
        Intent i = new Intent(this, CamaraActivity.class);
        i.putExtra(CamaraActivity.EXTRA_MODO, CamaraActivity.MODO_OCR);
        l.launch(i);
    }

    private static List<String> lineas(String texto) {
        List<String> out = new ArrayList<>();
        if (texto == null) return out;
        for (String l : texto.split("\\r?\\n")) {
            String t = l.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    private static final Pattern P_LOTE = Pattern.compile("(?:LOTE|LOT|L\\.)\\s*(?:NO\\.?|N[°º]|#|:)?\\s*[:.]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,20})");

    private void elegirLote(String texto) {
        List<String> opciones = new ArrayList<>();
        if (texto != null) {
            Matcher m = P_LOTE.matcher(texto.toUpperCase(Locale.ROOT));
            while (m.find()) if (!opciones.contains(m.group(1))) opciones.add(m.group(1));
        }
        for (String l : lineas(texto)) if (!opciones.contains(l.toUpperCase(Locale.ROOT))) opciones.add(l.toUpperCase(Locale.ROOT));
        if (opciones.isEmpty()) {
            Toast.makeText(this, "No se reconoció texto. Intente de nuevo con más luz.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] arr = opciones.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Elija el lote leído")
                .setItems(arr, (d, w) -> edtLote.setText(arr[w]))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void elegirVencimiento(String texto) {
        List<String> fechas = DateUtil.buscarFechas(texto);
        if (fechas.isEmpty()) {
            Toast.makeText(this, "No se encontró una fecha en el texto leído. Escríbala a mano.", Toast.LENGTH_LONG).show();
            return;
        }
        if (fechas.size() == 1) {
            edtVencimiento.setText(fechas.get(0));
            tilVencimiento.setError(null);
            return;
        }
        String[] arr = fechas.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Elija la fecha de vencimiento")
                .setItems(arr, (d, w) -> { edtVencimiento.setText(arr[w]); tilVencimiento.setError(null); })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------ Finalizar

    private void finalizar() {
        sesion = repo.sesion(sesionId);
        if (sesion == null) return;
        String msg = "Líneas registradas: " + sesion.lineas + "\nTotal de unidades: " + Item.formatoCantidad(sesion.unidades)
                + "\n\nSe registrará la fecha y hora de cierre y se generarán los archivos Excel y CSV.";
        if (sesion.lineas == 0) msg = "No hay productos registrados en esta toma.\n\n" + msg;
        if (!edtCodigo.getText().toString().trim().isEmpty()) {
            msg = "ATENCIÓN: el producto en pantalla (" + edtCodigo.getText() + ") NO se ha guardado.\n\n" + msg;
        }
        new AlertDialog.Builder(this)
                .setTitle("¿Finalizar la toma de inventario?")
                .setMessage(msg)
                .setPositiveButton("Finalizar", (d, w) -> cerrarToma())
                .setNegativeButton("Seguir tomando", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void cerrarToma() {
        long fin = System.currentTimeMillis();
        Sesion s = repo.sesion(sesionId);
        s.fin = fin;
        String base = Reporte.nombreArchivo(s);
        // Evitar que dos tomas cierren con el mismo nombre de archivo
        String nombre = base;
        int n = 2;
        while (nombreUsado(nombre)) nombre = base + "_" + (n++);
        repo.cerrarSesion(sesionId, fin, nombre);

        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Generando archivos Excel y CSV…");
        pd.setCancelable(false);
        pd.show();
        Context app = getApplicationContext();
        new Thread(() -> {
            Exportador.Resultado r = null;
            String error = null;
            try {
                r = Exportador.exportar(app, sesionId);
            } catch (Exception e) {
                error = e.getMessage();
            }
            try { Respaldo.crear(app, "cierre"); } catch (Exception ignorado) { }
            final Exportador.Resultado res = r;
            final String err = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                pd.dismiss();
                despuesDeCerrar(res, err);
            });
        }).start();
    }

    private boolean nombreUsado(String nombre) {
        for (Sesion s : repo.sesiones()) {
            if (s.id != sesionId && nombre.equalsIgnoreCase(s.archivo)) return true;
        }
        return false;
    }

    private void despuesDeCerrar(Exportador.Resultado r, String error) {
        if (r == null) {
            new AlertDialog.Builder(this)
                    .setTitle("Toma finalizada")
                    .setMessage("La toma quedó guardada, pero no se pudo generar el archivo: " + error
                            + "\n\nPuede generarlo de nuevo desde INVENTARIOS GRABADOS.")
                    .setPositiveButton("Aceptar", (d, w) -> finish())
                    .setCancelable(false)
                    .show();
            return;
        }
        Aviso.ok(this);
        new AlertDialog.Builder(this)
                .setTitle("Toma finalizada")
                .setMessage("Archivo guardado en el teléfono:\n" + r.rutaVisible + "\n(también en .csv)\n\n"
                        + "¿Desea enviar el archivo de Excel?")
                .setCancelable(false)
                .setPositiveButton("Sí, enviar", (d, w) -> Compartir.elegirYEnviar(this, r, this::finish))
                .setNegativeButton("No", (d, w) -> finish())
                .show();
    }
}
