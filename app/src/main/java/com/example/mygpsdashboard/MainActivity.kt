package com.example.mygpsdashboard

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration as AndroidConfig
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.*

/**
 * The main activity of the My GPS Dashboard application.
 */
class MainActivity : ComponentActivity() {

    private val locationViewModel: LocationViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val repository = LocationRepository(applicationContext)
                return LocationViewModel(repository) as T
            }
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            startLocationService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val language = prefs.getString("language", "es") ?: "es"
        applyLocale(language)

        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, androidx.preference.PreferenceManager.getDefaultSharedPreferences(this))
        Configuration.getInstance().userAgentValue = packageName

        val permissions = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startLocationService()
        } else {
            requestPermissionLauncher.launch(permissions.toTypedArray())
        }

        setContent {
            LocationScreen(locationViewModel)
        }
    }

    private fun startLocationService() {
        val serviceIntent = Intent(this, LocationService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
    }

    fun toggleTracking(isTracking: Boolean) {
        val intent = Intent(this, LocationService::class.java).apply {
            action = if (isTracking) LocationService.ACTION_STOP_TRACKING else LocationService.ACTION_START_TRACKING
        }
        startService(intent)
    }

    fun exportToCSV() {
        val history = locationViewModel.locationHistory.value
        if (history.isEmpty()) {
            Toast.makeText(this, "No hay datos para exportar", Toast.LENGTH_SHORT).show()
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "GPS_History_$timestamp.csv"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }

                val resolver = contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)

                uri?.let {
                    resolver.openOutputStream(it)?.use { outputStream ->
                        OutputStreamWriter(outputStream).use { writer ->
                            writer.write("Latitude,Longitude,Speed(m/s),Altitude(m)\n")
                            history.forEach { data ->
                                writer.write("${data.latitude},${data.longitude},${data.speed},${data.altitude}\n")
                            }
                        }
                    }
                    Toast.makeText(this, getString(R.string.export_success), Toast.LENGTH_LONG).show()
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, fileName)
                FileOutputStream(file).use { outputStream ->
                    OutputStreamWriter(outputStream).use { writer ->
                        writer.write("Latitude,Longitude,Speed(m/s),Altitude(m)\n")
                        history.forEach { data ->
                            writer.write("${data.latitude},${data.longitude},${data.speed},${data.altitude}\n")
                        }
                    }
                }
                Toast.makeText(this, getString(R.string.export_success), Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.export_error), Toast.LENGTH_LONG).show()
        }
    }

    private fun applyLocale(languageCode: String) {
        val locale = Locale(languageCode)
        Locale.setDefault(locale)
        val resources = resources
        val config = resources.configuration
        config.setLocale(locale)
        resources.updateConfiguration(config, resources.displayMetrics)
    }

    fun setLocale(languageCode: String) {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs.edit().putString("language", languageCode).apply()
        applyLocale(languageCode)
        recreate()
    }
}

@Composable
fun TelemetryCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
) {
    Card(
        modifier = modifier.padding(4.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isCustomColor = containerColor != MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (isCustomColor) Color.White else MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = value,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isCustomColor) Color.White else Color.Unspecified
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = if (isCustomColor) Color.White.copy(alpha = 0.7f) else Color.Gray
                )
            }
        }
    }
}

@Composable
fun LocationScreen(locationViewModel: LocationViewModel) {
    val latitude by locationViewModel.latitude.collectAsState()
    val longitude by locationViewModel.longitude.collectAsState()
    val speed by locationViewModel.speed.collectAsState()
    val maxSpeed by locationViewModel.maxSpeed.collectAsState()
    val avgSpeed by locationViewModel.avgSpeed.collectAsState()
    val altitude by locationViewModel.altitude.collectAsState()
    val totalDistance by locationViewModel.totalDistance.collectAsState()
    val locationHistory by locationViewModel.locationHistory.collectAsState()
    val isTracking by locationViewModel.isTracking.collectAsState()

    val context = LocalContext.current as MainActivity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == AndroidConfig.ORIENTATION_LANDSCAPE

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
        }
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    "LocationUpdate" -> {
                        val lat = intent.getDoubleExtra("lat", 0.0)
                        val lon = intent.getDoubleExtra("lon", 0.0)
                        val spd = intent.getFloatExtra("speed", 0.0f)
                        val alt = intent.getDoubleExtra("alt", 0.0)
                        val tracking = intent.getBooleanExtra("isTracking", false)
                        
                        locationViewModel.updateLiveLocation(lat, lon, spd, alt)
                        locationViewModel.setTrackingState(tracking)
                    }
                    "TrackingStateChanged" -> {
                        val state = intent.getBooleanExtra("isTracking", false)
                        locationViewModel.setTrackingState(state)
                        locationViewModel.refreshHistory()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction("LocationUpdate")
            addAction("TrackingStateChanged")
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        onDispose { context.unregisterReceiver(receiver) }
    }

    var showLanguageMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
            update = { mapView ->
                mapView.overlays.clear()
                val currentPosition = GeoPoint(latitude, longitude)
                if (latitude != 0.0 || longitude != 0.0) {
                    val marker = Marker(mapView)
                    marker.position = currentPosition
                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    mapView.overlays.add(marker)
                }
                if (locationHistory.isNotEmpty()) {
                    val polyline = Polyline()
                    polyline.setPoints(locationHistory.map { GeoPoint(it.latitude, it.longitude) })
                    mapView.overlays.add(polyline)
                }
                mapView.invalidate()
            }
        )

        if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.weight(1f))
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(300.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxWidth()) {
                            item {
                                val speedKmH = speed * 3.6f
                                val speedCardColor = when {
                                    speedKmH > 80f -> Color(0xFFD32F2F).copy(alpha = 0.9f)
                                    speedKmH > 60f -> Color(0xFFF57C00).copy(alpha = 0.9f)
                                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                }
                                TelemetryCard(icon = Icons.Default.Speed, label = stringResource(R.string.speed), value = "${"%.1f".format(speedKmH)} km/h", containerColor = speedCardColor)
                            }
                            item { TelemetryCard(icon = Icons.AutoMirrored.Filled.TrendingUp, label = stringResource(R.string.max_speed), value = "${"%.1f".format(maxSpeed * 3.6f)} km/h") }
                            item { TelemetryCard(icon = Icons.Default.Terrain, label = stringResource(R.string.altitude), value = "${"%.1f".format(altitude)} m") }
                            item { TelemetryCard(icon = Icons.Default.Route, label = stringResource(R.string.total_distance), value = "${"%.2f".format(totalDistance / 1000f)} km") }
                            item { TelemetryCard(icon = Icons.Default.LocationOn, label = stringResource(R.string.latitude), value = "%.4f".format(latitude)) }
                            item { TelemetryCard(icon = Icons.Default.LocationOn, label = stringResource(R.string.longitude), value = "%.4f".format(longitude)) }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = if (isTracking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                            onClick = { context.toggleTracking(isTracking) }
                        ) {
                            Icon(if (isTracking) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTracking) stringResource(R.string.stop) else stringResource(R.string.start))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = {
                                if (latitude != 0.0 || longitude != 0.0) {
                                    val currentPosition = GeoPoint(latitude, longitude)
                                    mapView.controller.setZoom(18.0)
                                    mapView.controller.setCenter(currentPosition)
                                }
                            }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.center), fontSize = 8.sp)
                                }
                            }
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { context.exportToCSV() }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.export_csv), fontSize = 8.sp)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { locationViewModel.clearHistory() }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.clear_history), fontSize = 8.sp)
                                }
                            }
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { showLanguageMenu = !showLanguageMenu }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.language), fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Portrait Layout
            Column(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxWidth()) {
                        item {
                            val speedKmH = speed * 3.6f
                            val speedCardColor = when {
                                speedKmH > 80f -> Color(0xFFD32F2F).copy(alpha = 0.9f)
                                speedKmH > 60f -> Color(0xFFF57C00).copy(alpha = 0.9f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            }
                            TelemetryCard(icon = Icons.Default.Speed, label = stringResource(R.string.speed), value = "${"%.1f".format(speedKmH)} km/h", containerColor = speedCardColor)
                        }
                        item { TelemetryCard(icon = Icons.AutoMirrored.Filled.TrendingUp, label = stringResource(R.string.max_speed), value = "${"%.1f".format(maxSpeed * 3.6f)} km/h") }
                        item { TelemetryCard(icon = Icons.Default.Terrain, label = stringResource(R.string.altitude), value = "${"%.1f".format(altitude)} m") }
                        item { TelemetryCard(icon = Icons.Default.Route, label = stringResource(R.string.total_distance), value = "${"%.2f".format(totalDistance / 1000f)} km") }
                        item { TelemetryCard(icon = Icons.Default.LocationOn, label = stringResource(R.string.latitude), value = "%.4f".format(latitude)) }
                        item { TelemetryCard(icon = Icons.Default.LocationOn, label = stringResource(R.string.longitude), value = "%.4f".format(longitude)) }
                        item { TelemetryCard(icon = Icons.Default.History, label = stringResource(R.string.saved_points), value = "${locationHistory.size}") }
                    }
                }
                
                Spacer(modifier = Modifier.weight(1f))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    shadowElevation = 8.dp
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = if (isTracking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                            onClick = { context.toggleTracking(isTracking) }
                        ) {
                            Icon(if (isTracking) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTracking) stringResource(R.string.stop) else stringResource(R.string.start))
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))

                        if (showLanguageMenu) {
                            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Button(onClick = { context.setLocale("en") }) { Text(stringResource(R.string.english)) }
                                Button(onClick = { context.setLocale("es") }) { Text(stringResource(R.string.spanish)) }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = {
                                if (latitude != 0.0 || longitude != 0.0) {
                                    val currentPosition = GeoPoint(latitude, longitude)
                                    mapView.controller.setZoom(18.0)
                                    mapView.controller.setCenter(currentPosition)
                                }
                            }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text(stringResource(R.string.center), fontSize = 10.sp)
                                }
                            }
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { context.exportToCSV() }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text(stringResource(R.string.export_csv), fontSize = 10.sp)
                                    }
                            }
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { locationViewModel.clearHistory() }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text(stringResource(R.string.clear_history), fontSize = 10.sp)
                                }
                            }
                            Button(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp), onClick = { showLanguageMenu = !showLanguageMenu }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text(stringResource(R.string.language), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
