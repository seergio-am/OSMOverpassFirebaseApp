package com.example.pruebas;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.Log; // Añadido para poder usar el Logcat
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private boolean choose = false;

    private EditText emailEt;
    private EditText passwordEt;
    private EditText userEt;
    private Button loginBtn;
    private Button signUpBtn;

    private void saveEmail(String key, String value) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        sharedPreferences.edit().putString(key, value).apply();
    }

    private void saveUserName(String userName) {
        SharedPreferences sharedPreferences =
                PreferenceManager.getDefaultSharedPreferences(getApplicationContext());

        sharedPreferences.edit()
                .putString("usuario", userName)
                .apply();
    }

    private void checkUserName(final String nom, final String email, final String password) {
        if (TextUtils.isEmpty(nom)) {
            Toast.makeText(this, "Escribe un nombre de usuario", Toast.LENGTH_LONG).show();
            return;
        }

        DocumentReference docRef = db.collection("Usuarios").document(nom);
        docRef.get().addOnCompleteListener(new OnCompleteListener<DocumentSnapshot>() {
            @Override
            public void onComplete(@NonNull Task<DocumentSnapshot> task) {
                if (task.isSuccessful()) {
                    DocumentSnapshot document = task.getResult();
                    if (document != null && document.exists()) {
                        Toast.makeText(MainActivity.this, "Ya existe un usuario con ese nombre", Toast.LENGTH_LONG).show();
                    } else {
                        newUser(email, nom, password);
                    }
                } else {
                    // CAMBIO: Captura el error específico de la consulta en Firestore
                    String firestoreError = "Fallo desconocido";
                    if (task.getException() != null) {
                        firestoreError = task.getException().getMessage();
                        // Imprime el error detallado en la consola de Android Studio
                        Log.e("FIRESTORE_ERROR", "Error al consultar la base de datos: ", task.getException());
                    }
                    Toast.makeText(MainActivity.this, "Error Firestore: " + firestoreError, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void addDataToFirestore(String user, String email) {
        Map<String, Object> userMap = new HashMap<>();
        userMap.put("Nombre", user);
        userMap.put("Email", email);

        CollectionReference usuarios = db.collection("Usuarios");
        usuarios.document(user).set(userMap);
    }

    private void newUser(final String email, final String user, String password) {
        saveEmail("email", email);
        saveUserName(user);

        mAuth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(this, new OnCompleteListener<AuthResult>() {
            @Override
            public void onComplete(@NonNull Task<AuthResult> task) {
                if (task.isSuccessful()) {
                    addDataToFirestore(user, email);
                    FirebaseUser firebaseUser = mAuth.getCurrentUser();
                    if (firebaseUser != null) {
                        Toast.makeText(MainActivity.this, "Usuario creado con éxito", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(MainActivity.this, NatureHubActivity.class));
                        finish();
                    }
                } else {
                    // CAMBIO: Captura el error específico del registro de Autenticación
                    String authError = "No se pudo crear el usuario";
                    if (task.getException() != null) {
                        authError = task.getException().getMessage();
                        // Imprime el error detallado en la consola de Android Studio
                        Log.e("AUTH_ERROR", "Error al registrar en Authentication: ", task.getException());
                    }
                    Toast.makeText(MainActivity.this, "Error Auth: " + authError, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void logUser(final String email, String password) {

        saveEmail("email", email);

        if (TextUtils.isEmpty(email) || TextUtils.isEmpty(password)) {
            Toast.makeText(this,
                    "Por favor, rellena todos los campos",
                    Toast.LENGTH_LONG).show();
            return;
        }

        mAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, new OnCompleteListener<AuthResult>() {

                    @Override
                    public void onComplete(@NonNull Task<AuthResult> task) {

                        if (task.isSuccessful()) {

                            db.collection("Usuarios")
                                    .whereEqualTo("Email", email)
                                    .get()
                                    .addOnSuccessListener(queryDocumentSnapshots -> {

                                        if (!queryDocumentSnapshots.isEmpty()) {

                                            DocumentSnapshot document =
                                                    queryDocumentSnapshots
                                                            .getDocuments()
                                                            .get(0);

                                            String nombreUsuario =
                                                    document.getString("Nombre");

                                            if (nombreUsuario != null) {
                                                saveUserName(nombreUsuario);
                                            }
                                        }

                                        Toast.makeText(
                                                MainActivity.this,
                                                "Éxito al autenticar",
                                                Toast.LENGTH_LONG
                                        ).show();

                                        FirebaseUser user =
                                                mAuth.getCurrentUser();

                                        if (user != null) {

                                            startActivity(
                                                    new Intent(
                                                            MainActivity.this,
                                                            NatureHubActivity.class
                                                    )
                                            );

                                            finish();
                                        }
                                    })
                                    .addOnFailureListener(e -> {

                                        Log.e(
                                                "FIRESTORE",
                                                "Error obteniendo nombre de usuario",
                                                e
                                        );

                                        Toast.makeText(
                                                MainActivity.this,
                                                "Sesión iniciada pero no se pudo cargar el nombre",
                                                Toast.LENGTH_LONG
                                        ).show();

                                        FirebaseUser user =
                                                mAuth.getCurrentUser();

                                        if (user != null) {

                                            startActivity(
                                                    new Intent(
                                                            MainActivity.this,
                                                            NatureHubActivity.class
                                                    )
                                            );

                                            finish();
                                        }
                                    });

                        } else {

                            String errorMessage =
                                    "Fallo al autenticar";

                            if (task.getException() != null) {
                                errorMessage =
                                        task.getException().getMessage();
                            }

                            Toast.makeText(
                                    MainActivity.this,
                                    "Error: " + errorMessage,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    }
                });
    }

    @Override
    public void onBackPressed() {
        finish();
        startActivity(getIntent());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        if (mAuth.getCurrentUser() != null) {
            startActivity(new Intent(MainActivity.this, NatureHubActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_login);

        loginBtn = findViewById(R.id.login);
        signUpBtn = findViewById(R.id.signin);
        emailEt = findViewById(R.id.email);
        passwordEt = findViewById(R.id.password);
        userEt = findViewById(R.id.usuario);

        emailEt.setVisibility(View.GONE);
        passwordEt.setVisibility(View.GONE);
        userEt.setVisibility(View.GONE);

        loginBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (choose) {
                    String email = emailEt.getText().toString().trim();
                    String password = passwordEt.getText().toString();
                    logUser(email, password);
                } else {
                    emailEt.setVisibility(View.VISIBLE);
                    passwordEt.setVisibility(View.VISIBLE);
                    signUpBtn.setVisibility(View.GONE);
                    choose = true;
                }
            }
        });

        signUpBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (choose) {
                    String email = emailEt.getText().toString().trim();
                    String password = passwordEt.getText().toString();
                    String username = userEt.getText().toString().trim();

                    if (TextUtils.isEmpty(email) || TextUtils.isEmpty(password) || TextUtils.isEmpty(username)) {
                        Toast.makeText(MainActivity.this, "Uno de los campos está vacío", Toast.LENGTH_LONG).show();
                        return;
                    }

                    if (password.length() <= 6) {
                        Toast.makeText(MainActivity.this, "La contraseña debe tener 7 caracteres o más", Toast.LENGTH_LONG).show();
                        return;
                    }

                    checkUserName(username, email, password);
                } else {
                    emailEt.setVisibility(View.VISIBLE);
                    passwordEt.setVisibility(View.VISIBLE);
                    userEt.setVisibility(View.VISIBLE);
                    loginBtn.setVisibility(View.GONE);
                    choose = true;
                }
            }
        });
    }
}