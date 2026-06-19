package br.com.tccbruna.leitor;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {
    private static final int CAMERA_PERMISSION_REQUEST = 10;

    private EditText codeInput;
    private TextView resultText;
    private LinearLayout scannerPanel;
    private PreviewView previewView;

    private ExecutorService cameraExecutor;
    private ProcessCameraProvider cameraProvider;
    private BarcodeScanner scanner;
    private boolean reading = false;
    private int currentMode = Barcode.FORMAT_QR_CODE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraExecutor = Executors.newSingleThreadExecutor();
        setContentView(buildLayout());
    }

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(18));
        root.setBackgroundColor(Color.rgb(247, 249, 252));

        TextView title = new TextView(this);
        title.setText("Leitor de Conferencia");
        title.setTextColor(Color.rgb(21, 33, 61));
        title.setTextSize(22);
        title.setGravity(Gravity.START);
        title.setTypeface(null, 1);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Digite, leia QRCode ou leia codigo de barras.");
        subtitle.setTextColor(Color.rgb(105, 115, 140));
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(6), 0, dp(16));
        root.addView(subtitle, matchWrap());

        codeInput = new EditText(this);
        codeInput.setHint("Digite o codigo");
        codeInput.setSingleLine(true);
        codeInput.setTextSize(16);
        codeInput.setPadding(dp(12), 0, dp(12), 0);
        root.addView(codeInput, matchHeight(dp(52)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, 0);
        root.addView(actions, matchWrap());

        Button qrButton = new Button(this);
        qrButton.setText("Ler QRCode");
        qrButton.setOnClickListener(view -> startScanner(Barcode.FORMAT_QR_CODE));
        actions.addView(qrButton, weightButton());

        Button barcodeButton = new Button(this);
        barcodeButton.setText("Ler Codigo de barras");
        barcodeButton.setOnClickListener(view -> startScanner(
                Barcode.FORMAT_CODE_128
                        | Barcode.FORMAT_CODE_39
                        | Barcode.FORMAT_EAN_13
                        | Barcode.FORMAT_EAN_8
                        | Barcode.FORMAT_ITF
                        | Barcode.FORMAT_UPC_A
                        | Barcode.FORMAT_UPC_E
                        | Barcode.FORMAT_CODABAR
                        | Barcode.FORMAT_PDF417
                        | Barcode.FORMAT_DATA_MATRIX
        ));
        LinearLayout.LayoutParams barcodeParams = weightButton();
        barcodeParams.setMargins(dp(10), 0, 0, 0);
        actions.addView(barcodeButton, barcodeParams);

        resultText = new TextView(this);
        resultText.setText("Nenhum codigo lido.");
        resultText.setTextColor(Color.rgb(21, 33, 61));
        resultText.setTextSize(16);
        resultText.setPadding(dp(12), dp(16), dp(12), dp(16));
        root.addView(resultText, matchWrapWithTop(dp(14)));

        scannerPanel = new LinearLayout(this);
        scannerPanel.setOrientation(LinearLayout.VERTICAL);
        scannerPanel.setVisibility(View.GONE);
        scannerPanel.setPadding(0, dp(10), 0, 0);
        root.addView(scannerPanel, matchWrap());

        previewView = new PreviewView(this);
        scannerPanel.addView(previewView, matchHeight(dp(420)));

        Button closeButton = new Button(this);
        closeButton.setText("Fechar camera");
        closeButton.setOnClickListener(view -> stopScanner());
        scannerPanel.addView(closeButton, matchWrapWithTop(dp(10)));

        return root;
    }

    private void startScanner(int mode) {
        currentMode = mode;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
            return;
        }

        scannerPanel.setVisibility(View.VISIBLE);
        resultText.setText("Aponte a camera para o codigo.");
        reading = true;

        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                bindCamera();
            } catch (Exception exception) {
                resultText.setText("Nao foi possivel abrir a camera.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @ExperimentalGetImage
    private void bindCamera() {
        if (cameraProvider == null) return;

        cameraProvider.unbindAll();
        scanner = BarcodeScanning.getClient();

        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setTargetResolution(new Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();

        analysis.setAnalyzer(cameraExecutor, imageProxy -> analyzeImage(imageProxy));

        cameraProvider.bindToLifecycle(
                (LifecycleOwner) this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
        );
    }

    @ExperimentalGetImage
    private void analyzeImage(ImageProxy imageProxy) {
        if (!reading || imageProxy.getImage() == null) {
            imageProxy.close();
            return;
        }

        InputImage image = InputImage.fromMediaImage(imageProxy.getImage(), imageProxy.getImageInfo().getRotationDegrees());
        scanner.process(image)
                .addOnSuccessListener(barcodes -> handleBarcodes(barcodes))
                .addOnFailureListener(error -> resultText.setText("Nao foi possivel ler este quadro."))
                .addOnCompleteListener(task -> imageProxy.close());
    }

    private void handleBarcodes(List<Barcode> barcodes) {
        if (!reading) return;

        for (Barcode barcode : barcodes) {
            if ((barcode.getFormat() & currentMode) == 0) {
                continue;
            }

            String value = barcode.getRawValue();
            if (value == null || value.trim().isEmpty()) {
                continue;
            }

            reading = false;
            codeInput.setText(value.trim());
            resultText.setText("Codigo lido: " + value.trim());
            stopScanner();
            return;
        }
    }

    private void stopScanner() {
        reading = false;
        scannerPanel.setVisibility(View.GONE);
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startScanner(currentMode);
        } else {
            resultText.setText("Permissao da camera negada.");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopScanner();
        cameraExecutor.shutdown();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrapWithTop(int top) {
        LinearLayout.LayoutParams params = matchWrap();
        params.setMargins(0, top, 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams matchHeight(int height) {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height);
    }

    private LinearLayout.LayoutParams weightButton() {
        return new LinearLayout.LayoutParams(0, dp(56), 1);
    }
}
