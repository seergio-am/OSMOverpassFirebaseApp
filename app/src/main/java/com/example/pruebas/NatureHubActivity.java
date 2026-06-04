package com.example.pruebas;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

public class NatureHubActivity extends AppCompatActivity {

    private Button btnPlants;
    private Button btnMap;
    private Button btnLogout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_nature_hub);

        btnPlants = findViewById(R.id.btnPlants);
        btnMap = findViewById(R.id.btnMap);
        btnLogout = findViewById(R.id.btnLogout);

        btnPlants.setOnClickListener(v -> {

            Intent intent =
                    new Intent(
                            NatureHubActivity.this,
                            PlantIdentifyActivity.class
                    );

            startActivity(intent);
        });

        btnMap.setOnClickListener(v -> {

            Intent intent =
                    new Intent(
                            NatureHubActivity.this,
                            RouteActivity.class
                    );

            startActivity(intent);
        });

        btnLogout.setOnClickListener(v -> {

            FirebaseAuth.getInstance().signOut();

            finish();
        });
    }
}