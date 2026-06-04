package com.example.pruebas;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import androidx.core.content.res.ResourcesCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class RouteActivity extends AppCompatActivity {

    private static final int LOCATION_REQUEST = 1001;

    private static final String OVERPASS_URL = "https://overpass.kumi.systems/api/interpreter";

    private MapView mapView;

    private SeekBar seekRadius;
    private TextView tvRadius;

    private Button btnRefresh;
    private ImageButton btnLogout;

    private double currentLat = 40.4168; // Predeterminado: Madrid
    private double currentLon = -3.7038;

    private int radiusKm = 1;

    private FusedLocationProviderClient fusedLocationClient;

    private FirebaseFirestore db;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private final OkHttpClient client =
            new OkHttpClient.Builder()
                    .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .build();

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        Configuration.getInstance()
                .setUserAgentValue(getPackageName());

        setContentView(R.layout.activity_route);

        mapView = findViewById(R.id.mapView);

        seekRadius = findViewById(R.id.seekRadius);

        tvRadius = findViewById(R.id.tvRadius);

        btnRefresh = findViewById(R.id.btnRefresh);

        btnLogout = findViewById(R.id.logout);

        mapView.setTileSource(TileSourceFactory.MAPNIK);

        mapView.setMultiTouchControls(true);

        mapView.getController().setZoom(13.0);

        db = FirebaseFirestore.getInstance();

        fusedLocationClient =
                LocationServices.getFusedLocationProviderClient(this);

        btnLogout.setOnClickListener(v -> {

            Intent intent =
                    new Intent(
                            RouteActivity.this,
                            NatureHubActivity.class
                    );

            startActivity(intent);

            finish();
        });

        seekRadius.setProgress(0);

        seekRadius.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {

                    @Override
                    public void onProgressChanged(
                            SeekBar seekBar,
                            int progress,
                            boolean fromUser
                    ) {

                        radiusKm = 1 + progress;

                        tvRadius.setText(
                                "Radio: " + radiusKm + " km"
                        );
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar seekBar
                    ) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar seekBar
                    ) {
                    }
                });

        btnRefresh.setOnClickListener(v -> {

            loadMapData();
        });

        requestLocation();
    }

    private void requestLocation() {

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
        ) != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION
                    },
                    LOCATION_REQUEST
            );

            return;
        }

        fusedLocationClient
                .getLastLocation()
                .addOnSuccessListener(location -> {

                    if (location == null) {
                        // Si no hay ubicación, informamos pero usamos la predeterminada
                        Toast.makeText(
                                this,
                                "Usando ubicación predeterminada (Madrid)",
                                Toast.LENGTH_SHORT
                        ).show();
                    } else {
                        currentLat = location.getLatitude();
                        currentLon = location.getLongitude();
                    }

                    GeoPoint userPoint = new GeoPoint(currentLat, currentLon);
                    mapView.getController().setCenter(userPoint);
                    loadMapData();
                });
    }

    private void loadMapData() {

        mapView.getOverlays().clear();

        drawUserLocation();

        loadFirebaseSightings();

        try {
            loadNaturePlaces();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void drawUserLocation() {
        Marker marker = new Marker(mapView);
        marker.setPosition(new GeoPoint(currentLat, currentLon));
        marker.setTitle("Mi ubicación");

                            // Color AZUL para el usuario
                            Drawable icon = ResourcesCompat.getDrawable(getResources(), org.osmdroid.library.R.drawable.marker_default, null);
                            if (icon != null) {
                                icon = icon.mutate(); // Mutar para que el cambio de color sea único
                                icon.setColorFilter(Color.BLUE, PorterDuff.Mode.SRC_IN);
                                marker.setIcon(icon);
                            }

        mapView.getOverlays().add(marker);
        mapView.invalidate();
    }

    private void loadFirebaseSightings() {

        db.collection("Avistamientos")
                .get()
                .addOnSuccessListener(snapshot -> {

                    for (DocumentSnapshot doc : snapshot.getDocuments()) {

                        Double lat = doc.getDouble("latitud");
                        Double lon = doc.getDouble("longitud");

                        if (lat == null || lon == null)
                            continue;

                        String nombreComun = doc.getString("nombreComun");
                        String nombreCientifico = doc.getString("nombreCientifico");
                        String fecha = doc.getString("fecha");

                        // NUEVO CAMPO
                        String usuario = doc.getString("usuario");

                        Marker marker = new Marker(mapView);

                        marker.setPosition(new GeoPoint(lat, lon));

                        marker.setAnchor(
                                Marker.ANCHOR_CENTER,
                                Marker.ANCHOR_BOTTOM
                        );

                        marker.setTitle(
                                (nombreComun != null
                                        ? nombreComun
                                        : "Avistamiento")
                                        + " - "
                                        + (usuario != null
                                        ? usuario
                                        : "Desconocido")
                        );

                        Drawable icon = ResourcesCompat.getDrawable(
                                getResources(),
                                org.osmdroid.library.R.drawable.marker_default,
                                null
                        );

                        if (icon != null) {
                            icon = icon.mutate();
                            icon.setColorFilter(
                                    Color.parseColor("#D32F2F"),
                                    PorterDuff.Mode.SRC_IN
                            );
                            marker.setIcon(icon);
                        }

                        final String info =
                                "Nombre común: "
                                        + (nombreComun != null
                                        ? nombreComun
                                        : "No disponible")

                                        + "\n\nNombre científico: "
                                        + (nombreCientifico != null
                                        ? nombreCientifico
                                        : "No disponible")

                                        + "\n\nUsuario: "
                                        + (usuario != null
                                        ? usuario
                                        : "Desconocido")

                                        + "\n\nFecha: "
                                        + (fecha != null
                                        ? fecha
                                        : "No disponible")

                                        + "\n\nLatitud: "
                                        + lat

                                        + "\nLongitud: "
                                        + lon;

                        marker.setOnMarkerClickListener((m, mapView) -> {

                            new androidx.appcompat.app.AlertDialog.Builder(RouteActivity.this)
                                    .setTitle(
                                            nombreComun != null
                                                    ? nombreComun
                                                    : "Avistamiento"
                                    )
                                    .setMessage(info)
                                    .setPositiveButton("Cerrar", null)
                                    .show();

                            return true;
                        });

                        mapView.getOverlays().add(marker);
                    }

                    mapView.invalidate();
                })
                .addOnFailureListener(e -> {

                    Toast.makeText(
                            RouteActivity.this,
                            "Error al cargar avistamientos",
                            Toast.LENGTH_SHORT
                    ).show();

                    e.printStackTrace();
                });
    }

    private void loadNaturePlaces() {
        executor.execute(() -> {
            try {
                double lat = currentLat;
                double lon = currentLon;

                if (lat == 0 && lon == 0) {
                    lat = 40.4168;
                    lon = -3.7038;
                }

                int radiusMeters = radiusKm * 1000;

                String query = "[out:json][timeout:25];"
                        + "("
                        + "node[\"tourism\"=\"viewpoint\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + "node[\"natural\"=\"peak\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + "node[\"natural\"=\"water\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + "node[\"waterway\"=\"waterfall\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + "way[\"leisure\"=\"park\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + "way[\"landuse\"=\"forest\"](around:" + radiusMeters + "," + lat + "," + lon + ");"
                        + ");"
                        + "out skel center tags;";

                RequestBody body = RequestBody.create(
                        query,
                        MediaType.parse("application/x-www-form-urlencoded")
                );

                Request request = new Request.Builder()
                        .url("https://overpass-api.de/api/interpreter")
                        .post(body)
                        .header("User-Agent", "RouteActivity/1.0 (Android)")
                        .build();

                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful()) {
                        showToastOnUI("Error del servidor Overpass: " + response.code());
                        return;
                    }

                    if (response.body() == null) return;

                    String responseData = response.body().string();
                    JSONObject jsonObject = new JSONObject(responseData);
                    JSONArray elements = jsonObject.getJSONArray("elements");

                    runOnUiThread(() -> {
                        try {
                            for (int i = 0; i < elements.length(); i++) {
                                JSONObject element = elements.getJSONObject(i);

                                JSONObject tags = element.optJSONObject("tags");
                                if (tags == null || !tags.has("name")) {
                                    continue;
                                }

                                String name = tags.getString("name");

                                double elementLat;
                                double elementLon;
                                if (element.has("center")) {
                                    JSONObject center = element.getJSONObject("center");
                                    elementLat = center.getDouble("lat");
                                    elementLon = center.getDouble("lon");
                                } else {
                                    elementLat = element.getDouble("lat");
                                    elementLon = element.getDouble("lon");
                                }

                                String tipoLugar = "Interés Natural";
                                String colorHex = "#FF9800";

                                if (tags.has("natural")) {
                                    String naturalType = tags.getString("natural");
                                    tipoLugar = "Natural (" + naturalType + ")";
                                    if (naturalType.equalsIgnoreCase("peak")) {
                                        colorHex = "#795548";
                                    } else if (naturalType.equalsIgnoreCase("water")) {
                                        colorHex = "#00BCD4";
                                    }
                                } else if (tags.has("waterway")) {
                                    tipoLugar = "Cascada / Curso de agua (" + tags.getString("waterway") + ")";
                                    colorHex = "#2196F3";
                                } else if (tags.has("leisure")) {
                                    tipoLugar = "Parque / Ocio (" + tags.getString("leisure") + ")";
                                    colorHex = "#4CAF50";
                                } else if (tags.has("landuse")) {
                                    tipoLugar = "Bosque / Suelo (" + tags.getString("landuse") + ")";
                                    colorHex = "#2E7D32";
                                } else if (tags.has("tourism")) {
                                    tipoLugar = "Mirador (" + tags.getString("tourism") + ")";
                                    colorHex = "#FF9800";
                                }

                                String elevacion = tags.has("ele") ? tags.getString("ele") + " m" : "No disponible";

                                // --- PROCESADO DEL ENLACE DE WIKIPEDIA ---
                                String wikipediaHtml = "No disponible";
                                if (tags.has("wikipedia")) {
                                    String wikiTag = tags.getString("wikipedia"); // Ej: "es:Parque del Retiro"
                                    String lang = "es";
                                    String article = wikiTag;

                                    if (wikiTag.contains(":")) {
                                        String[] parts = wikiTag.split(":", 2);
                                        lang = parts[0];
                                        article = parts[1];
                                    }

                                    // Cambiar espacios por guiones bajos para que la URL de Wikipedia sea válida
                                    String webUrl = "https://" + lang + ".wikipedia.org/wiki/" + article.replace(" ", "_");
                                    wikipediaHtml = "<a href=\"" + webUrl + "\">Ver artículo en Wikipedia</a>";
                                }

                                Marker marker = new Marker(mapView);
                                marker.setPosition(new GeoPoint(elementLat, elementLon));
                                marker.setTitle(name);
                                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

                                Drawable icon = ResourcesCompat.getDrawable(getResources(), org.osmdroid.library.R.drawable.marker_default, null);
                                if (icon != null) {
                                    icon = icon.mutate();
                                    icon.setColorFilter(Color.parseColor(colorHex), PorterDuff.Mode.SRC_IN);
                                    marker.setIcon(icon);
                                }

                                // Construcción del mensaje usando etiquetas HTML básicas (<br> en lugar de \n)
                                String htmlMessage = "<b>Nombre:</b> " + name
                                        + "<br><br><b>Categoría:</b> " + tipoLugar
                                        + "<br><br><b>Elevación:</b> " + elevacion
                                        + "<br><br><b>Wikipedia:</b> " + wikipediaHtml
                                        + "<br><br><b>Latitud:</b> " + elementLat
                                        + "<br><b>Longitud:</b> " + elementLon;

                                final double destLat = elementLat;
                                final double destLon = elementLon;

                                marker.setOnMarkerClickListener((m, mv) -> {
                                    // Crear el AlertDialog
                                    androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog.Builder(RouteActivity.this)
                                            .setTitle(name)
                                            // Convertir el String HTML a un CharSequence procesable por Android
                                            .setMessage(androidx.core.text.HtmlCompat.fromHtml(htmlMessage, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY))
                                            .setPositiveButton("Cerrar", null)
                                            .setNeutralButton("Cómo llegar", (d, which) -> {
                                                String uri = "google.navigation:q=" + destLat + "," + destLon + "&mode=d";
                                                Intent mapIntent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri));
                                                mapIntent.setPackage("com.google.android.apps.maps");

                                                if (mapIntent.resolveActivity(getPackageManager()) != null) {
                                                    startActivity(mapIntent);
                                                } else {
                                                    String genericUri = "geo:" + destLat + "," + destLon + "?q=" + destLat + "," + destLon + "(" + name + ")";
                                                    Intent genericMapIntent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(genericUri));
                                                    startActivity(genericMapIntent);
                                                }
                                            })
                                            .create(); // Cambiado a .create() para poder interactuar con su vista interna antes de mostrarlo

                                    dialog.show();

                                    // IMPORTANTE: Encontrar el TextView del mensaje dentro del diálogo para activar el hipervínculo
                                    TextView messageTextView = dialog.findViewById(android.R.id.message);
                                    if (messageTextView != null) {
                                        messageTextView.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
                                    }
                                    return true;
                                });

                                mapView.getOverlays().add(marker);
                            }
                            mapView.invalidate();
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    });
                }

            } catch (IOException e) {
                e.printStackTrace();
                showToastOnUI("Error de red o cifrado SSL. Reintente por favor.");
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }
    // Helper method to push UI messages from the background thread safely
    private void showToastOnUI(final String message) {
        runOnUiThread(() -> Toast.makeText(RouteActivity.this, message, Toast.LENGTH_LONG).show());
    }

    @Override
    protected void onResume() {

        super.onResume();

        mapView.onResume();
    }

    @Override
    protected void onPause() {

        super.onPause();

        mapView.onPause();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults
    ) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == LOCATION_REQUEST) {

            if (grantResults.length > 0
                    && grantResults[0]
                    == PackageManager.PERMISSION_GRANTED) {

                requestLocation();
            }
        }
    }
}