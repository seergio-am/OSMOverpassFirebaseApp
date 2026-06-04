package com.example.pruebas;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Retrofit;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;


public class PlantIdentifyActivity extends AppCompatActivity {

    // ── PlantNet API ──────────────────────────────────────────────────────────
    private static final String PROJECT      = "all";          // weurope | all
    private static final String API_KEY      = "";  //poner la API_KEY de la memoria
    private static final String API_BASE     = "https://my-api.plantnet.org/";
    private static final String API_URL      = "/v2/identify/" + PROJECT + "?api-key=" + API_KEY + "&lang=es";

    // ── Permisos ──────────────────────────────────────────────────────────────
    private static final int PERM_REQUEST_CODE = 200;

    // ── Vistas ────────────────────────────────────────────────────────────────
    private ImageView  ivVisor;
    private TextView   tvResultado;
    private Button     btnFlor, btnHoja, btnFruto, btnCorteza, btnGuardar, btnNueva;
    private LinearLayout layoutOrganos, layoutResultado;
    private ProgressBar  progressBar;

    // ── Estado ────────────────────────────────────────────────────────────────
    private Uri    imageUri;           // uri de la imagen seleccionada
    private File   photoFile;          // fichero temporal para cámara
    private String nombreUsuario;
    private String nombreCientifico = "";
    private String nombreComun      = "";
    private double latitud  = 0;
    private double longitud = 0;

    // ── Firebase + Location ──────────────────────────────────────────────────
    private FirebaseFirestore         db;
    private FusedLocationProviderClient fusedLocationClient;

    // ── Launchers ────────────────────────────────────────────────────────────
    private ActivityResultLauncher<Intent> cameraLauncher;
    private ActivityResultLauncher<Intent> galleryLauncher;

    // ── Retrofit API interface ────────────────────────────────────────────────
    public interface PlantNetApi {
        @Multipart
        @POST(API_URL)
        Call<ResponseBody> identify(
                @Part MultipartBody.Part image,
                @Part("organs") RequestBody organs
        );
    }

    // ══════════════════════════════════════════════════════════════════════════
    // onCreate
    // ══════════════════════════════════════════════════════════════════════════
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_plant_identify);

        // Vistas
        ivVisor        = findViewById(R.id.iv_visor);
        tvResultado    = findViewById(R.id.tv_resultado);
        btnFlor        = findViewById(R.id.btn_flor);
        btnHoja        = findViewById(R.id.btn_hoja);
        btnFruto       = findViewById(R.id.btn_fruto);
        btnCorteza     = findViewById(R.id.btn_corteza);
        btnGuardar     = findViewById(R.id.btn_guardar);
        btnNueva       = findViewById(R.id.btn_nueva);
        layoutOrganos  = findViewById(R.id.layout_organos);
        layoutResultado= findViewById(R.id.layout_resultado);
        progressBar    = findViewById(R.id.progress_bar);

        // Estado inicial: todo oculto
        layoutOrganos.setVisibility(View.GONE);
        layoutResultado.setVisibility(View.GONE);
        progressBar.setVisibility(View.GONE);

        // Firebase + Location
        db = FirebaseFirestore.getInstance();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Email del usuario (guardado en SharedPreferences con clave "email")
        nombreUsuario = loadPref("usuario");

        // Registrar launchers ANTES de mostrar el diálogo
        registerCameraLauncher();
        registerGalleryLauncher();

        // Pedir permisos o mostrar diálogo directamente
        if (allPermissionsGranted()) {
            showSourceDialog();
        } else {
            requestAllPermissions();
        }

        // Botones de órgano
        btnFlor.setOnClickListener(v    -> callPlantNetApi("flower"));
        btnHoja.setOnClickListener(v    -> callPlantNetApi("leaf"));
        btnFruto.setOnClickListener(v   -> callPlantNetApi("fruit"));
        btnCorteza.setOnClickListener(v -> callPlantNetApi("bark"));

        // Guardar avistamiento en Firebase
        btnGuardar.setOnClickListener(v -> guardarAvistamiento());

        // Nueva foto
        btnNueva.setOnClickListener(v -> resetUI());
        ImageButton btnBack =
                findViewById(R.id.btn_back);

        btnBack.setOnClickListener(v -> {

            Intent intent =
                    new Intent(
                            PlantIdentifyActivity.this,
                            NatureHubActivity.class
                    );

            startActivity(intent);

            finish();
        });
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Registro de launchers
    // ══════════════════════════════════════════════════════════════════════════
    private void registerCameraLauncher() {
        cameraLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        // imageUri ya apunta al fichero creado por createImageFile()
                        ivVisor.setImageURI(imageUri);
                        mostrarOrganos();
                    } else {
                        // Si el usuario sale de la cámara sin hacer la foto, volvemos a mostrar el diálogo
                        Toast.makeText(this, "Cámara cancelada", Toast.LENGTH_SHORT).show();
                        showSourceDialog();
                    }
                });
    }

    private void registerGalleryLauncher() {
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        imageUri = result.getData().getData();
                        ivVisor.setImageURI(imageUri);
                        mostrarOrganos();
                    } else {
                        // Si el usuario sale de la galería sin elegir, volvemos a mostrar el diálogo
                        Toast.makeText(this, "Selección cancelada", Toast.LENGTH_SHORT).show();
                        showSourceDialog();
                    }
                });
    }


    private void showSourceDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Identificar planta")
                .setMessage("Elige cómo obtener la imagen:")
                // Permitimos que el usuario pueda cancelar pulsando fuera o con el botón nativo "Atrás"
                .setCancelable(true)
                .setPositiveButton("📷  Cámara", (d, w) -> abrirCamara())
                .setNegativeButton("🖼  Galería", (d, w) -> abrirGaleria())
                // Añadimos el botón neutral para regresar explícitamente a la actividad anterior
                .setNeutralButton("⬅️  Volver", (d, w) -> {
                    Intent intent = new Intent(this, NatureHubActivity.class);
                    // Evitamos acumular actividades en la pila regresando limpiamente
                    intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(intent);
                    finish();
                })
                .show();
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Cámara
    // ══════════════════════════════════════════════════════════════════════════
    private void abrirCamara() {
        try {
            photoFile = createImageFile();
            Uri uri = FileProvider.getUriForFile(this,
                    getPackageName() + ".provider", photoFile);
            imageUri = uri;
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            cameraLauncher.launch(intent);
        } catch (IOException e) {
            Log.e("Camara", "Error creando fichero", e);
            Toast.makeText(this, "Error al abrir la cámara", Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() throws IOException {
        String ts   = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String name = "PLANT_" + ts;
        File dir    = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        return File.createTempFile(name, ".jpg", dir);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Galería
    // ══════════════════════════════════════════════════════════════════════════
    private void abrirGaleria() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        galleryLauncher.launch(intent);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // PlantNet API
    // ══════════════════════════════════════════════════════════════════════════
    private void callPlantNetApi(String organ) {
        if (imageUri == null) {
            Toast.makeText(this, "No hay imagen seleccionada", Toast.LENGTH_SHORT).show();
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        layoutOrganos.setVisibility(View.GONE);

        // Determinar el fichero a enviar
        File file = null;
        if (photoFile != null && photoFile.exists()) {
            // Si venimos de la cámara, el fichero ya está en photoFile
            file = photoFile;
        } else {
            // Si venimos de la galería, intentamos obtener el path real
            String filePath = getRealPath(imageUri);
            if (filePath != null && !filePath.equals("Not found")) {
                file = new File(filePath);
            }
        }

        if (file == null || !file.exists()) {
            progressBar.setVisibility(View.GONE);
            Toast.makeText(this, "No se puede leer la imagen", Toast.LENGTH_SHORT).show();
            layoutOrganos.setVisibility(View.VISIBLE);
            return;
        }

        RequestBody requestFile = RequestBody.create(
                MediaType.parse("image/jpeg"), file);
        MultipartBody.Part body = MultipartBody.Part.createFormData(
                "images", file.getName(), requestFile);
        RequestBody organBody = RequestBody.create(
                MediaType.parse("multipart/form-data"), organ);

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(API_BASE)
                .build();

        PlantNetApi service = retrofit.create(PlantNetApi.class);
        Call<ResponseBody> call = service.identify(body, organBody);

        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call,
                                   retrofit2.Response<ResponseBody> response) {
                progressBar.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        String raw = response.body().string();
                        Log.d("PlantNet", "Respuesta: " + raw);
                        JSONObject json = new JSONObject(raw);

                        // La API de PlantNet devuelve 'bestMatch' a veces como nulo si no hay resultados claros
                        nombreCientifico = json.optString("bestMatch", "Desconocido");

                        JSONArray results = json.optJSONArray("results");
                        if (results != null && results.length() > 0) {
                            JSONObject species = results.getJSONObject(0).optJSONObject("species");
                            if (species != null) {
                                JSONArray commonNames = species.optJSONArray("commonNames");
                                if (commonNames != null && commonNames.length() > 0) {
                                    nombreComun = commonNames.getString(0);
                                } else {
                                    nombreComun = "Sin nombre común";
                                }
                            }
                        } else {
                            nombreComun = "No se encontraron coincidencias";
                        }

                        mostrarResultado();
                        obtenerUbicacion();

                    } catch (IOException | JSONException e) {
                        Log.e("PlantNet", "Parse error", e);
                        Toast.makeText(PlantIdentifyActivity.this,
                                "Error al procesar la respuesta", Toast.LENGTH_SHORT).show();
                        layoutOrganos.setVisibility(View.VISIBLE);
                    }
                } else {
                    try {
                        String err = response.errorBody() != null
                                ? response.errorBody().string() : "Error desconocido";
                        Log.e("PlantNet", "Error: " + err);
                        Toast.makeText(PlantIdentifyActivity.this,
                                "Error API: " + response.code(), Toast.LENGTH_LONG).show();
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                    layoutOrganos.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                layoutOrganos.setVisibility(View.VISIBLE);
                Log.e("PlantNet", "Failure", t);
                Toast.makeText(PlantIdentifyActivity.this,
                        "Sin conexión: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Ubicación GPS
    // ══════════════════════════════════════════════════════════════════════════
    private void obtenerUbicacion() {
        if (ActivityCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this,
                    "Sin permiso de ubicación — la coordenada se guardará como 0,0",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        fusedLocationClient.getLastLocation()
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        latitud  = location.getLatitude();
                        longitud = location.getLongitude();
                        tvResultado.setText(tvResultado.getText()
                                + "\n📍 Lat: " + latitud + "  Lon: " + longitud);
                    } else {
                        Toast.makeText(this,
                                "No se obtuvo ubicación (GPS apagado o sin fix reciente)",
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Guardar en Firestore
    // ══════════════════════════════════════════════════════════════════════════
    private void guardarAvistamiento() {

        if (nombreCientifico.isEmpty()) {
            Toast.makeText(this,
                    "Primero identifica la planta",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String fecha = new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                Locale.getDefault()
        ).format(new Date());

        Map<String, Object> avistamiento = new HashMap<>();

        avistamiento.put("usuario", nombreUsuario);
        avistamiento.put("nombreCientifico", nombreCientifico);
        avistamiento.put("nombreComun", nombreComun);
        avistamiento.put("latitud", latitud);
        avistamiento.put("longitud", longitud);
        avistamiento.put("fecha", fecha);

        db.collection("Avistamientos")
                .add(avistamiento)
                .addOnSuccessListener(documentReference -> {

                    Toast.makeText(
                            PlantIdentifyActivity.this,
                            "✅ Avistamiento guardado",
                            Toast.LENGTH_LONG
                    ).show();

                    btnGuardar.setEnabled(false);
                    btnGuardar.setText("✅ Guardado");
                })
                .addOnFailureListener(e -> {

                    Log.e("Firestore",
                            "Error guardando",
                            e);

                    Toast.makeText(
                            PlantIdentifyActivity.this,
                            "Error al guardar: "
                                    + e.getMessage(),
                            Toast.LENGTH_LONG
                    ).show();
                });
    }

    // ══════════════════════════════════════════════════════════════════════════
    // UI helpers
    // ══════════════════════════════════════════════════════════════════════════
    private void mostrarOrganos() {
        ivVisor.setVisibility(View.VISIBLE);
        layoutOrganos.setVisibility(View.VISIBLE);
        layoutResultado.setVisibility(View.GONE);
    }

    private void mostrarResultado() {
        layoutOrganos.setVisibility(View.GONE);
        layoutResultado.setVisibility(View.VISIBLE);
        ivVisor.setVisibility(View.VISIBLE);
        ivVisor.setImageURI(imageUri);

        String texto = "🌿 Nombre científico: " + nombreCientifico
                + "\n🏷  Nombre común: " + nombreComun;
        tvResultado.setText(texto);

        btnGuardar.setEnabled(true);
        btnGuardar.setText("💾 Guardar avistamiento");
    }

    private void resetUI() {
        imageUri         = null;
        photoFile        = null;
        nombreCientifico = "";
        nombreComun      = "";
        latitud          = 0;
        longitud         = 0;
        ivVisor.setImageDrawable(null);
        ivVisor.setVisibility(View.GONE);
        layoutOrganos.setVisibility(View.GONE);
        layoutResultado.setVisibility(View.GONE);
        showSourceDialog();
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Permisos
    // ══════════════════════════════════════════════════════════════════════════
    private boolean allPermissionsGranted() {
        boolean cam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
        boolean loc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean read;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return cam && loc && read;
    }

    private void requestAllPermissions() {
        String[] perms;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.READ_MEDIA_IMAGES
            };
        } else {
            perms = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            };
        }
        ActivityCompat.requestPermissions(this, perms, PERM_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERM_REQUEST_CODE) {
            boolean allGranted = true;
            for (int r : grantResults) {
                if (r != PackageManager.PERMISSION_GRANTED) { allGranted = false; break; }
            }
            if (allGranted) {
                Toast.makeText(this, "Permisos concedidos", Toast.LENGTH_SHORT).show();
                showSourceDialog();
            } else {
                Toast.makeText(this,
                        "Se necesitan los permisos para continuar", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Utilidades
    // ══════════════════════════════════════════════════════════════════════════
    /** Obtiene la ruta real del sistema de ficheros a partir de un content:// URI. */
    public String getRealPath(Uri uri) {
        String result = null;
        String[] proj = {MediaStore.Images.Media.DATA};
        Cursor cursor = getContentResolver().query(uri, proj, null, null, null);
        if (cursor != null) {
            if (cursor.moveToFirst()) {
                int col = cursor.getColumnIndexOrThrow(proj[0]);
                result  = cursor.getString(col);
            }
            cursor.close();
        }
        return result != null ? result : "Not found";
    }

    private String loadPref(String key) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        return sp.getString(key, "");
    }
}
