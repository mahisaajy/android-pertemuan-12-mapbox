package com.ma.androidpertemuan12

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.RenderedQueryGeometry
import com.mapbox.maps.RenderedQueryOptions
import com.mapbox.maps.Style
import com.mapbox.maps.extension.style.layers.addLayer
import com.mapbox.maps.extension.style.layers.generated.circleLayer
import com.mapbox.maps.extension.style.layers.generated.symbolLayer
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar

class MainActivity : ComponentActivity() {
    private lateinit var mapView: MapView
    private var mapStyle: Style? = null

    private var lastUserLat: Double? = null
    private var lastUserLng: Double? = null

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        when {
            permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false) ||
            permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false) -> {
                fetchUserLocation()
            }
            else -> {
                Toast.makeText(this, "Izin lokasi ditolak", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadGeoJsonFromAsset(fileName: String): String? {
        return try {
            assets.open(fileName).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize MapView programmatically
        mapView = MapView(this, MapInitOptions(
            this,
            cameraOptions = CameraOptions.Builder()
                .center(Point.fromLngLat(118.0, -2.5))
                .pitch(0.0)
                .zoom(5.0)
                .bearing(0.0)
                .build(),
        ))

        mapView.scalebar.marginTop = 200f
        mapView.logo.marginBottom = 140f
        mapView.attribution.marginBottom = 140f

        // Add MapView to container in activity_main.xml
        val mapContainer = findViewById<FrameLayout>(R.id.mapContainer)
        mapContainer.addView(mapView)

        // Setup Floating Action Button for "Go to my location"
        val fabLocation = findViewById<FloatingActionButton>(R.id.fabLocation)
        fabLocation.setOnClickListener {
            if (lastUserLat != null && lastUserLng != null) {
                updateMapWithUserLocation(lastUserLat!!, lastUserLng!!)
                Toast.makeText(this, "Menuju lokasi Anda", Toast.LENGTH_SHORT).show()
            } else {
                checkAndRequestLocationPermission()
                Toast.makeText(this, "Mencari lokasi...", Toast.LENGTH_SHORT).show()
            }
        }

        // Setup click listener on map to detect marker clicks and show Toast
        mapView.gestures.addOnMapClickListener { point ->
            val screenCoordinate = mapView.mapboxMap.pixelForCoordinate(point)
            mapView.mapboxMap.queryRenderedFeatures(
                RenderedQueryGeometry(screenCoordinate),
                RenderedQueryOptions(listOf("circle-layer", "user-circle"), null)
            ) { expected ->
                val featureList = expected.value
                if (!featureList.isNullOrEmpty()) {
                    val feature = featureList[0].queriedFeature.feature
                    val title = feature.getStringProperty("title") ?: "Lokasi"
                    Toast.makeText(this, title, Toast.LENGTH_SHORT).show()
                }
            }
            true
        }

        mapView.mapboxMap.loadStyle("mapbox://styles/mapbox/standard") { style ->
            mapStyle = style
            style.setStyleImportConfigProperty("basemap", "lightPreset", com.mapbox.bindgen.Value("light"))

            try {
                val geoJsonString = loadGeoJsonFromAsset("sample.geojson")
                if (geoJsonString != null) {
                    style.addSource(
                        geoJsonSource("geojson-source") {
                            featureCollection(FeatureCollection.fromJson(geoJsonString))
                        }
                    )
                    style.addLayer(
                        circleLayer("circle-layer", "geojson-source") {
                            circleRadius(10.0)
                            circleColor("#3b82f6")
                            circleStrokeWidth(2.0)
                            circleStrokeColor("#ffffff")
                        }
                    )
                    style.addLayer(
                        symbolLayer("symbol-layer", "geojson-source") {
                            textField("{title}")
                            textSize(12.0)
                            textOffset(listOf(0.0, 1.5))
                            textColor("#1f2937")
                        }
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        checkAndRequestLocationPermission()
    }

    private fun checkAndRequestLocationPermission() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            fetchUserLocation()
        } else {
            locationPermissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun fetchUserLocation() {
        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        val hasFine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) return

        try {
            val location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

            if (location != null) {
                lastUserLat = location.latitude
                lastUserLng = location.longitude
                updateMapWithUserLocation(location.latitude, location.longitude)
            } else {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    1f,
                    object : LocationListener {
                        override fun onLocationChanged(loc: Location) {
                            lastUserLat = loc.latitude
                            lastUserLng = loc.longitude
                            updateMapWithUserLocation(loc.latitude, loc.longitude)
                            locationManager.removeUpdates(this)
                        }
                    }
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateMapWithUserLocation(lat: Double, lng: Double) {
        lastUserLat = lat
        lastUserLng = lng

        // Memindahkan kamera ke lokasi GPS pengguna secara instan dan responsif
        mapView.mapboxMap.setCamera(
            CameraOptions.Builder()
                .center(Point.fromLngLat(lng, lat))
                .zoom(14.0)
                .build()
        )

        mapStyle?.let { style ->
            val userGeoJson = """
                {
                  "type": "FeatureCollection",
                  "features": [
                    {
                      "type": "Feature",
                      "geometry": {
                        "type": "Point",
                        "coordinates": [$lng, $lat]
                      },
                      "properties": {
                        "title": "Lokasi Saya (GPS)"
                      }
                    }
                  ]
                }
            """.trimIndent()

            if (!style.styleSourceExists("user-source")) {
                style.addSource(
                    geoJsonSource("user-source") {
                        featureCollection(FeatureCollection.fromJson(userGeoJson))
                    }
                )
                style.addLayer(
                    circleLayer("user-circle", "user-source") {
                        circleRadius(12.0)
                        circleColor("#10b981")
                        circleStrokeWidth(3.0)
                        circleStrokeColor("#ffffff")
                    }
                )
                style.addLayer(
                    symbolLayer("user-symbol", "user-source") {
                        textField("{title}")
                        textSize(13.0)
                        textOffset(listOf(0.0, 1.8))
                        textColor("#047857")
                    }
                )
            }
        }
    }
}
