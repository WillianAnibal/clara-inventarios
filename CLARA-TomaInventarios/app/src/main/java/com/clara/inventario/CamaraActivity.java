package com.clara.inventario;

import com.clara.inventario.ui.BaseActivity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.media.Image;
import android.os.Bundle;
import android.util.Size;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.clara.inventario.ui.Aviso;
import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lector con la cámara del equipo, 100% sin Internet (modelos de ML Kit incluidos en el APK).
 *  - Modo QR: respaldo del escáner físico.
 *  - Modo OCR: lee el texto impreso de la etiqueta (lote / vencimiento).
 */
public class CamaraActivity extends BaseActivity {

    public static final String EXTRA_MODO = "modo";
    public static final String EXTRA_TEXTO = "texto";
    public static final String MODO_QR = "QR";
    public static final String MODO_OCR = "OCR";

    private PreviewView vista;
    private TextView txtLeido;
    private String modo;
    private Camera camara;
    private boolean luz = false;
    private ExecutorService hilo;
    private BarcodeScanner lectorQr;
    private TextRecognizer lectorTexto;
    private final AtomicBoolean terminado = new AtomicBoolean(false);
    private volatile String ultimoTexto = "";
    /** Posición del recuadro verde y tamaño de la vista previa (para leer sólo lo que está dentro). */
    private volatile Rect rectMarco = null;
    private volatile int vistaAncho = 0, vistaAlto = 0;

    private final ActivityResultLauncher<String> permiso =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
                if (ok) iniciarCamara();
                else {
                    Toast.makeText(this, "Se necesita permiso de cámara", Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camara);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        modo = getIntent().getStringExtra(EXTRA_MODO);
        if (modo == null) modo = MODO_QR;

        vista = findViewById(R.id.vista);
        txtLeido = findViewById(R.id.txtLeido);
        TextView instr = findViewById(R.id.txtInstruccion);
        MaterialButton btnCapturar = findViewById(R.id.btnCapturar);
        View marco = findViewById(R.id.marco);

        if (MODO_OCR.equals(modo)) {
            instr.setText("Coloque SÓLO el lote o la fecha dentro del recuadro verde y presione CAPTURAR");
            btnCapturar.setVisibility(View.VISIBLE);
            txtLeido.setVisibility(View.VISIBLE);
            marco.getLayoutParams().height = (int) (160 * getResources().getDisplayMetrics().density);
            marco.getLayoutParams().width = (int) (300 * getResources().getDisplayMetrics().density);
            marco.requestLayout();
            lectorTexto = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        } else {
            instr.setText("Coloque el código QR dentro del recuadro");
            lectorQr = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_DATA_MATRIX)
                    .build());
        }

        marco.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            rectMarco = new Rect(l, t, r, b);
            vistaAncho = vista.getWidth();
            vistaAlto = vista.getHeight();
        });

        btnCapturar.setOnClickListener(v -> {
            String t = ultimoTexto;
            if (t == null || t.trim().isEmpty()) {
                Toast.makeText(this, "Aún no se reconoce texto. Acérquese o use la luz.", Toast.LENGTH_SHORT).show();
                return;
            }
            devolver(t);
        });
        findViewById(R.id.btnCancelar).setOnClickListener(v -> finish());
        findViewById(R.id.btnLuz).setOnClickListener(v -> {
            if (camara != null && camara.getCameraInfo().hasFlashUnit()) {
                luz = !luz;
                camara.getCameraControl().enableTorch(luz);
            } else {
                Toast.makeText(this, "Este equipo no tiene luz en la cámara", Toast.LENGTH_SHORT).show();
            }
        });

        hilo = Executors.newSingleThreadExecutor();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            iniciarCamara();
        } else {
            permiso.launch(Manifest.permission.CAMERA);
        }
    }

    private void iniciarCamara() {
        ListenableFuture<ProcessCameraProvider> futuro = ProcessCameraProvider.getInstance(this);
        futuro.addListener(() -> {
            try {
                ProcessCameraProvider proveedor = futuro.get();
                // Misma proporción (16:9) en la vista previa y en el análisis para que el
                // recuadro verde coincida con la zona que se lee
                ResolutionSelector selector = new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(new Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build();
                Preview preview = new Preview.Builder().setResolutionSelector(selector).build();
                preview.setSurfaceProvider(vista.getSurfaceProvider());
                ImageAnalysis analisis = new ImageAnalysis.Builder()
                        .setResolutionSelector(selector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analisis.setAnalyzer(hilo, this::analizar);
                proveedor.unbindAll();
                camara = proveedor.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analisis);
            } catch (Exception e) {
                Toast.makeText(this, "No se pudo abrir la cámara: " + e.getMessage(), Toast.LENGTH_LONG).show();
                finish();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analizar(ImageProxy proxy) {
        Image img = proxy.getImage();
        if (img == null || terminado.get()) {
            proxy.close();
            return;
        }
        int rot = proxy.getImageInfo().getRotationDegrees();
        InputImage entrada = InputImage.fromMediaImage(img, rot);
        final int imgAncho = (rot == 90 || rot == 270) ? proxy.getHeight() : proxy.getWidth();
        final int imgAlto = (rot == 90 || rot == 270) ? proxy.getWidth() : proxy.getHeight();
        if (lectorQr != null) {
            lectorQr.process(entrada)
                    .addOnSuccessListener(lista -> {
                        for (Barcode b : lista) {
                            String v = b.getRawValue();
                            if (v != null && !v.isEmpty()) {
                                devolver(v);
                                break;
                            }
                        }
                    })
                    .addOnCompleteListener(t -> proxy.close());
        } else if (lectorTexto != null) {
            lectorTexto.process(entrada)
                    .addOnSuccessListener((Text texto) -> {
                        ultimoTexto = textoDentroDelMarco(texto, imgAncho, imgAlto);
                        txtLeido.setText(ultimoTexto.isEmpty() ? "…" : ultimoTexto);
                    })
                    .addOnCompleteListener(t -> proxy.close());
        } else {
            proxy.close();
        }
    }

    /**
     * Devuelve sólo las líneas de texto cuyo centro queda dentro del recuadro verde.
     * La vista previa usa "llenar y centrar", por eso se calcula la escala y el desplazamiento.
     */
    private String textoDentroDelMarco(Text texto, int imgAncho, int imgAlto) {
        Rect m = rectMarco;
        int vw = vistaAncho, vh = vistaAlto;
        if (m == null || vw == 0 || vh == 0 || imgAncho == 0 || imgAlto == 0) return texto.getText();
        float escala = Math.max((float) vw / imgAncho, (float) vh / imgAlto);
        float dx = (vw - imgAncho * escala) / 2f;
        float dy = (vh - imgAlto * escala) / 2f;
        StringBuilder sb = new StringBuilder();
        for (Text.TextBlock bloque : texto.getTextBlocks()) {
            for (Text.Line linea : bloque.getLines()) {
                Rect r = linea.getBoundingBox();
                if (r == null) continue;
                float cx = r.exactCenterX() * escala + dx;
                float cy = r.exactCenterY() * escala + dy;
                if (m.contains((int) cx, (int) cy)) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(linea.getText());
                }
            }
        }
        return sb.toString();
    }

    private void devolver(String texto) {
        if (!terminado.compareAndSet(false, true)) return;
        Aviso.ok(this);
        Intent r = new Intent();
        r.putExtra(EXTRA_TEXTO, texto);
        setResult(RESULT_OK, r);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (hilo != null) hilo.shutdown();
        if (lectorQr != null) lectorQr.close();
        if (lectorTexto != null) lectorTexto.close();
    }
}
