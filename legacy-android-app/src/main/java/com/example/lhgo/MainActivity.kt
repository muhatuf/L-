package com.example.lhgo // Keep your package name

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar // Keep this import for Toolbar
import com.google.android.material.bottomnavigation.BottomNavigationView // Keep this import

import androidx.navigation.fragment.NavHostFragment // NEW IMPORT
import androidx.navigation.ui.setupWithNavController // NEW IMPORT

// Remove these imports if they exist and are not used by other code:
// import androidx.activity.enableEdgeToEdge
// import androidx.core.view.ViewCompat
// import androidx.core.view.WindowInsetsCompat


class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Remove enableEdgeToEdge() if it's there
        setContentView(R.layout.activity_main)

        // Remove the ViewCompat.setOnApplyWindowInsetsListener block if it's there


        // Set up the toolbar
        val toolbar: Toolbar = findViewById(R.id.toolbar) // Ensure this is androidx.appcompat.widget.Toolbar
        setSupportActionBar(toolbar)
        supportActionBar?.title = "Le Havre App" // Set a default title

        // Get the NavController from the NavHostFragment
        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        // Set up BottomNavigationView with NavController
        val bottomNavigationView: BottomNavigationView = findViewById(R.id.bottom_navigation)
        bottomNavigationView.setupWithNavController(navController)


    }
}