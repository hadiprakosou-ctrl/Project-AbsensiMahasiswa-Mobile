@file:OptIn(ExperimentalMaterial3Api::class)

package id.ac.ubharajaya.sistemakademik

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.android.gms.location.LocationServices
import id.ac.ubharajaya.sistemakademik.ui.theme.SistemAkademikTheme
import id.ac.ubharajaya.sistemakademik.ui.theme.GreenLight
import id.ac.ubharajaya.sistemakademik.ui.theme.PrimaryGreen
import id.ac.ubharajaya.sistemakademik.ui.theme.PrimaryOrange
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread
import kotlin.math.*
import kotlin.random.Random

/* ================= ROUTES ================= */
sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Register : Screen("register")
    object Home : Screen("home")
    object Attendance : Screen("attendance")
    object Success : Screen("success")
    object HistoryLogs : Screen("history")
    object Schedule : Screen("schedule")
}

/* ================= DATA MODELS & PREFS ================= */
data class User(val npm: String, val nama: String, val password: String)
data class AttendanceLog(
    val timestamp: Long,
    val mataKuliah: String,
    val status: String,
    val fotoBase64: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distance: Double? = null
)
data class ScheduleItem(
    val kode: String,
    val course: String,
    val kelas: String,
    val sks: Int,
    val dosen: String,
    val room: String,
    val day: String,
    val timeStart: String,
    val timeEnd: String
)

// Koordinat Kampus Ubhara Jaya
const val CAMPUS_LAT = -6.2349
const val CAMPUS_LON = 107.0011

class PreferenceManager(context: Context) {
    private val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    fun saveUser(user: User) {
        prefs.edit().apply {
            putString("npm_${user.npm}", user.npm)
            putString("nama_${user.npm}", user.nama)
            putString("pass_${user.npm}", user.password)
            apply()
        }
    }

    fun getUser(npm: String): User? {
        val savedNpm = prefs.getString("npm_$npm", null) ?: return null
        val nama = prefs.getString("nama_$npm", "") ?: ""
        val pass = prefs.getString("pass_$npm", "") ?: ""
        return User(savedNpm, nama, pass)
    }

    fun setLoggedInUser(npm: String) {
        prefs.edit { putString("current_user_npm", npm) }
    }

    fun getLoggedInUser(): User? {
        val npm = prefs.getString("current_user_npm", null) ?: return null
        return getUser(npm)
    }

    fun saveAttendance(npm: String, log: AttendanceLog) {
        val logs = getAttendanceLogs(npm).toMutableList()
        logs.add(0, log)
        val jsonArray = JSONArray()
        logs.forEach {
            val obj = JSONObject().apply {
                put("timestamp", it.timestamp)
                put("mataKuliah", it.mataKuliah)
                put("status", it.status)
                put("fotoBase64", it.fotoBase64)
                put("latitude", it.latitude)
                put("longitude", it.longitude)
                put("distance", it.distance)
            }
            jsonArray.put(obj)
        }
        prefs.edit { putString("history_$npm", jsonArray.toString()) }
    }

    fun getAttendanceLogs(npm: String): List<AttendanceLog> {
        val json = prefs.getString("history_$npm", null) ?: return emptyList()
        val list = mutableListOf<AttendanceLog>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(AttendanceLog(
                obj.getLong("timestamp"),
                obj.getString("mataKuliah"),
                obj.getString("status"),
                if (obj.has("fotoBase64")) obj.getString("fotoBase64") else null,
                if (obj.has("latitude")) obj.getDouble("latitude") else null,
                if (obj.has("longitude")) obj.getDouble("longitude") else null,
                if (obj.has("distance")) obj.getDouble("distance") else null
            ))
        }
        return list
    }

    fun logout() {
        prefs.edit { remove("current_user_npm") }
    }
}

/* ================= UTIL ================= */

fun bitmapToBase64(bitmap: Bitmap): String {
    val outputStream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 40, outputStream)
    return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
}

fun base64ToBitmap(base64Str: String): Bitmap? {
    return try {
        val decodedBytes = Base64.decode(base64Str, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
    } catch (_: Exception) {
        null
    }
}

fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val R = 6371.0 // Radius bumi dalam KM
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return R * c
}

// Check if current time is within schedule (with 15 min buffer before and after)
fun isWithinSchedule(day: String, startStr: String, endStr: String): Boolean {
    val calendar = Calendar.getInstance()
    val currentDay = SimpleDateFormat("EEEE", Locale("id", "ID")).format(calendar.time)
    if (!day.equals(currentDay, ignoreCase = true)) return false

    val currentTimeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.time)
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    
    val current = sdf.parse(currentTimeStr)?.time ?: 0
    val start = sdf.parse(startStr)?.time ?: 0
    val end = sdf.parse(endStr)?.time ?: 0
    
    val buffer = 15 * 60 * 1000 // 15 minutes buffer
    return current in (start - buffer)..(end + buffer)
}

data class AttendancePayload(
    val npm: String,
    val nama: String,
    val latitude: Double,
    val longitude: Double,
    val mataKuliah: String,
    val status: String,
    val foto: Bitmap,
    val distance: Double
)

fun kirimKeN8n(
    context: Activity,
    payload: AttendancePayload,
    onSuccess: (String) -> Unit,
    onLoading: (Boolean) -> Unit
) {
    onLoading(true)
    val fotoBase64 = bitmapToBase64(payload.foto)
    thread {
        try {
            val url = URL("https://n8n.lab.ubharajaya.ac.id/webhook/23c6993d-1792-48fb-ad1c-ffc78a3e6254")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val json = JSONObject().apply {
                put("timestamp", System.currentTimeMillis())
                put("npm", payload.npm)
                put("nama", payload.nama)
                put("latitude", payload.latitude)
                put("longitude", payload.longitude)
                put("mata_kuliah", payload.mataKuliah)
                put("status", payload.status)
                put("foto_base64", fotoBase64)
                put("distance_km", payload.distance)
            }

            conn.outputStream.use { it.write(json.toString().toByteArray()) }
            val responseCode = conn.responseCode

            context.runOnUiThread {
                onLoading(false)
                if (responseCode == 200) onSuccess(fotoBase64)
                else Toast.makeText(context, "Server Error ($responseCode)", Toast.LENGTH_SHORT).show()
            }
            conn.disconnect()
        } catch (_: Exception) {
            context.runOnUiThread {
                onLoading(false)
                Toast.makeText(context, "Network Error", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/* ================= ACTIVITY ================= */

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = PreferenceManager(this)

        setContent {
            SistemAkademikTheme {
                val navController = rememberNavController()
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val startDestination = if (prefs.getLoggedInUser() != null) Screen.Home.route else Screen.Login.route
                    NavHost(
                        navController = navController, 
                        startDestination = startDestination,
                        enterTransition = { fadeIn(animationSpec = tween(300)) },
                        exitTransition = { fadeOut(animationSpec = tween(300)) }
                    ) {
                        composable(Screen.Login.route) { LoginScreen(navController, prefs) }
                        composable(Screen.Register.route) { RegisterScreen(navController, prefs) }
                        composable(Screen.Home.route) { HomeScreen(navController, prefs) }
                        composable(
                            route = Screen.Attendance.route + "?course={course}&day={day}&start={start}&end={end}",
                            arguments = listOf(
                                navArgument("course") { nullable = true; defaultValue = null },
                                navArgument("day") { nullable = true; defaultValue = null },
                                navArgument("start") { nullable = true; defaultValue = null },
                                navArgument("end") { nullable = true; defaultValue = null }
                            )
                        ) { backStackEntry ->
                            val preselectedCourse = backStackEntry.arguments?.getString("course")
                            val day = backStackEntry.arguments?.getString("day")
                            val start = backStackEntry.arguments?.getString("start")
                            val end = backStackEntry.arguments?.getString("end")
                            AttendanceScreen(navController, this@MainActivity, prefs, preselectedCourse, day, start, end)
                        }
                        composable(Screen.Success.route) { SuccessScreen(navController) }
                        composable(Screen.HistoryLogs.route) { HistoryScreen(navController, prefs) }
                        composable(Screen.Schedule.route) { ScheduleScreen(navController) }
                        composable("edit_profile") { EditProfileScreen(navController, prefs) }
                    }
                }
            }
        }
    }
}

/* ================= COMPONENTS ================= */

@Composable
fun AppBackground(content: @Composable ColumnScope.() -> Unit) {
    val gradientBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFE8F5E9),
            Color(0xFFFFF8E1),
            MaterialTheme.colorScheme.background
        )
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gradientBrush)
            .statusBarsPadding()
            .navigationBarsPadding(),
        content = content
    )
}

@Composable
fun LogoHeader() {
    Image(
        painter = painterResource(id = R.drawable.logo_ubhara),
        contentDescription = "Logo Ubhara",
        modifier = Modifier.size(120.dp).padding(bottom = 16.dp)
    )
}

/* ================= SCREENS ================= */

@Composable
fun RegisterScreen(navController: NavHostController, prefs: PreferenceManager) {
    var npm by remember { mutableStateOf("") }
    var nama by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LogoHeader()
            Text(
                "Daftar Akun", 
                style = MaterialTheme.typography.headlineMedium, 
                fontWeight = FontWeight.Bold, 
                color = PrimaryGreen
            )
            Text(
                "Silakan isi data untuk bergabung", 
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 32.dp)
            )
            
            OutlinedTextField(
                npm, { npm = it }, 
                label = { Text("NPM") }, 
                leadingIcon = { Icon(Icons.Outlined.Badge, null, tint = PrimaryGreen) }, 
                modifier = Modifier.fillMaxWidth(), 
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                nama, { nama = it }, 
                label = { Text("Nama Lengkap") }, 
                leadingIcon = { Icon(Icons.Outlined.Person, null, tint = PrimaryGreen) }, 
                modifier = Modifier.fillMaxWidth(), 
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                password, { password = it }, 
                label = { Text("Password") }, 
                leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = PrimaryGreen) }, 
                visualTransformation = PasswordVisualTransformation(), 
                modifier = Modifier.fillMaxWidth(), 
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                {
                    if (npm.isNotEmpty() && nama.isNotEmpty() && password.isNotEmpty()) {
                        prefs.saveUser(User(npm, nama, password))
                        Toast.makeText(context, "Registrasi Berhasil!", Toast.LENGTH_SHORT).show()
                        navController.navigate(Screen.Login.route)
                    } else Toast.makeText(context, "Harap isi semua field", Toast.LENGTH_SHORT).show()
                }, 
                Modifier.fillMaxWidth().height(56.dp), 
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
            ) { Text("DAFTAR", fontWeight = FontWeight.Bold) }
            
            TextButton({ navController.popBackStack() }) { 
                Text("Sudah punya akun? Login di sini", color = PrimaryGreen) 
            }
            Spacer(modifier = Modifier.height(48.dp))
        }
    }
}

@Composable
fun LoginScreen(navController: NavHostController, prefs: PreferenceManager) {
    var npm by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current

    AppBackground {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp), 
            horizontalAlignment = Alignment.CenterHorizontally, 
            verticalArrangement = Arrangement.Center
        ) {
            LogoHeader()
            Text(
                "Sistem Akademik", 
                style = MaterialTheme.typography.headlineMedium, 
                fontWeight = FontWeight.ExtraBold, 
                color = PrimaryGreen
            )
            Text(
                "Aplikasi Absensi Mahasiswa", 
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 48.dp)
            )
            
            OutlinedTextField(
                npm, { npm = it }, 
                label = { Text("NPM") }, 
                leadingIcon = { Icon(Icons.Outlined.Badge, null, tint = PrimaryGreen) }, 
                modifier = Modifier.fillMaxWidth(), 
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                password, { password = it }, 
                label = { Text("Password") }, 
                leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = PrimaryGreen) }, 
                visualTransformation = PasswordVisualTransformation(), 
                modifier = Modifier.fillMaxWidth(), 
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                {
                    val user = prefs.getUser(npm)
                    if (user != null && user.password == password) {
                        prefs.setLoggedInUser(npm)
                        navController.navigate(Screen.Home.route) { popUpTo(Screen.Login.route) { inclusive = true } }
                    } else Toast.makeText(context, "NPM atau Password salah", Toast.LENGTH_SHORT).show()
                }, 
                Modifier.fillMaxWidth().height(56.dp), 
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
            ) { Text("MASUK", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            
            TextButton({ navController.navigate(Screen.Register.route) }) { 
                Text("Belum punya akun? Daftar Sekarang", color = PrimaryOrange) 
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavHostController, prefs: PreferenceManager) {
    val user = prefs.getLoggedInUser() ?: User("", "Guest", "")
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_ubhara),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Akademik", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Ubhara Jaya", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                },
                actions = { 
                    IconButton({ navController.navigate("edit_profile") }) {
                        Icon(Icons.Default.Edit, null, tint = Color.White)
                    }
                    IconButton({ 
                        prefs.logout()
                        navController.navigate(Screen.Login.route) { popUpTo(Screen.Home.route) { inclusive = true } }
                    }) { 
                        Icon(Icons.AutoMirrored.Filled.Logout, null, tint = Color.White) 
                    } 
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryGreen)
            )
        }
    ) { p ->
        AppBackground {
            Column(
                Modifier.padding(p).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), 
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp).shadow(8.dp, RoundedCornerShape(28.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PrimaryGreen.copy(alpha = 0.08f),
                                        PrimaryOrange.copy(alpha = 0.04f)
                                    )
                                )
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(72.dp),
                                shape = CircleShape,
                                color = PrimaryGreen.copy(alpha = 0.15f)
                            ) {
                                Icon(Icons.Default.Person, null, Modifier.padding(20.dp), PrimaryGreen)
                            }
                            Spacer(Modifier.width(18.dp))
                            Column {
                                Text("Selamat Datang,", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                                Text(user.nama, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B5E20))
                                Text("NPM: ${user.npm}", style = MaterialTheme.typography.bodySmall, color = PrimaryGreen)
                            }
                        }
                    }
                }

                Text(
                    "Layanan Mahasiswa", 
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp, start = 4.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1B5E20)
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DashboardButton(
                        "Jadwal", 
                        Icons.Default.CalendarMonth, 
                        Modifier.weight(1f),
                        PrimaryGreen
                    ) { navController.navigate(Screen.Schedule.route) }
                    DashboardButton(
                        "Riwayat", 
                        Icons.Default.History, 
                        Modifier.weight(1f),
                        PrimaryOrange
                    ) { navController.navigate(Screen.HistoryLogs.route) }
                }
                
                Spacer(Modifier.height(24.dp))
                
                Button(
                    { navController.navigate(Screen.Attendance.route) }, 
                    Modifier.fillMaxWidth().height(76.dp), 
                    shape = RoundedCornerShape(28.dp), 
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryOrange),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 10.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, null, Modifier.size(28.dp), tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Text("MULAI ABSENSI", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
                }
                
                Spacer(Modifier.height(32.dp))
                
                ElevatedCard(
                    Modifier.fillMaxWidth().height(160.dp), 
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Image(
                            imageVector = Icons.Default.Map, 
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().alpha(0.1f),
                            contentScale = ContentScale.Crop
                        )
                        Column(
                            Modifier.fillMaxSize().padding(20.dp), 
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.LocationOn, null, tint = Color.Red, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Kampus Bhayangkara", fontWeight = FontWeight.Bold)
                            Text("Bekasi, Jawa Barat", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, color: Color, onClick: () -> Unit) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.height(120.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 6.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.08f), Color.Transparent)
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    color = color.copy(alpha = 0.15f)
                ) {
                    Icon(icon, null, tint = color, modifier = Modifier.padding(12.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    navController: NavHostController, 
    activity: Activity, 
    prefs: PreferenceManager, 
    preselectedCourse: String? = null,
    schedDay: String? = null,
    schedStart: String? = null,
    schedEnd: String? = null
) {
    val context = LocalContext.current
    val user = prefs.getLoggedInUser() ?: User("0", "Guest", "")

    var foto by remember { mutableStateOf<Bitmap?>(null) }
    var userLoc by remember { mutableStateOf<Location?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var privacyMode by remember { mutableStateOf(false) }
    var distanceToCampus by remember { mutableStateOf<Double?>(null) }

    val courseList = listOf("Pembelajaran Mesin", "Interaksi Manusia dan Komputer", "Pemrograman Perangkat Bergerak", "Kecerdasan Buatan", "Keamanan Siber")
    var expandedCourse by remember { mutableStateOf(false) }
    var selectedCourse by remember { mutableStateOf(preselectedCourse ?: courseList[0]) }

    val statusList = listOf("Hadir", "Izin", "Sakit")
    var expandedStatus by remember { mutableStateOf(false) }
    var selectedStatus by remember { mutableStateOf("Hadir") }

    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            foto = res.data?.extras?.getParcelable("data")
        }
    }
    val cameraPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) cameraLauncher.launch(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    userLoc = loc
                    distanceToCampus = calculateDistance(loc.latitude, loc.longitude, CAMPUS_LAT, CAMPUS_LON)
                }
            }
        }
    }

    LaunchedEffect(Unit) { locPerm.launch(Manifest.permission.ACCESS_FINE_LOCATION) }

    Scaffold(
        topBar = { 
            TopAppBar(
                title = { Text("Presensi Kehadiran", color = Color.White, fontWeight = FontWeight.Bold) }, 
                navigationIcon = { IconButton({ navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } }, 
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryGreen)
            ) 
        }
    ) { p ->
        AppBackground {
            Column(modifier = Modifier.padding(p).fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                
                Card(
                    Modifier.fillMaxWidth(), 
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = if (userLoc != null) Color(0xFFE8F5E9) else Color(0xFFFFF3E0))
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(52.dp),
                                shape = CircleShape,
                                color = if (userLoc != null) PrimaryGreen.copy(alpha = 0.2f) else PrimaryOrange.copy(alpha = 0.2f)
                            ) {
                                Icon(
                                    if (userLoc != null) Icons.Default.GpsFixed else Icons.Default.LocationSearching, 
                                    null, 
                                    Modifier.padding(14.dp),
                                    tint = if (userLoc != null) PrimaryGreen else PrimaryOrange
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Status Lokasi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    if (userLoc == null) "Mendapatkan koordinat..." else "Lokasi Berhasil Terdeteksi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (userLoc != null) PrimaryGreen else PrimaryOrange
                                )
                            }
                        }

                        if (userLoc != null && distanceToCampus != null) {
                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(color = Color.Gray.copy(alpha = 0.2f))
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Lokasi Anda", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                                    Text(
                                        String.format("%.5f, %.5f", userLoc!!.latitude, userLoc!!.longitude),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        distanceToCampus!! < 0.5 -> Color(0xFF4CAF50)
                                        distanceToCampus!! < 2.0 -> Color(0xFFFF9800)
                                        else -> Color(0xFFF44336)
                                    }.copy(alpha = 0.15f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            String.format("%.2f KM", distanceToCampus),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 18.sp,
                                            color = when {
                                                distanceToCampus!! < 0.5 -> Color(0xFF4CAF50)
                                                distanceToCampus!! < 2.0 -> Color(0xFFFF9800)
                                                else -> Color(0xFFF44336)
                                            }
                                        )
                                        Text("ke kampus", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                    }
                                }
                            }
                        }
                    }
                }
                
                Spacer(Modifier.height(20.dp))

                ExposedDropdownMenuBox(
                    expanded = expandedCourse,
                    onExpandedChange = { expandedCourse = !expandedCourse },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedCourse,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Mata Kuliah") },
                        leadingIcon = { Icon(Icons.Default.Book, null, tint = PrimaryGreen) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCourse) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedCourse,
                        onDismissRequest = { expandedCourse = false }
                    ) {
                        courseList.forEach { course ->
                            DropdownMenuItem(
                                text = { Text(course) },
                                onClick = { selectedCourse = course; expandedCourse = false }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                ExposedDropdownMenuBox(
                    expanded = expandedStatus,
                    onExpandedChange = { expandedStatus = !expandedStatus },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedStatus,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Status Kehadiran") },
                        leadingIcon = {
                            Icon(
                                when(selectedStatus) {
                                    "Hadir" -> Icons.Default.CheckCircle
                                    "Izin" -> Icons.Default.EventBusy
                                    else -> Icons.Default.LocalHospital
                                },
                                null,
                                tint = when(selectedStatus) {
                                    "Hadir" -> Color(0xFF4CAF50)
                                    "Izin" -> Color(0xFFFF9800)
                                    else -> Color(0xFFF44336)
                                }
                            )
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStatus) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expandedStatus,
                        onDismissRequest = { expandedStatus = false }
                    ) {
                        statusList.forEach { status ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            when(status) {
                                                "Hadir" -> Icons.Default.CheckCircle
                                                "Izin" -> Icons.Default.EventBusy
                                                else -> Icons.Default.LocalHospital
                                            },
                                            null,
                                            tint = when(status) {
                                                "Hadir" -> Color(0xFF4CAF50)
                                                "Izin" -> Color(0xFFFF9800)
                                                else -> Color(0xFFF44336)
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(status)
                                    }
                                },
                                onClick = { selectedStatus = status; expandedStatus = false }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(32.dp))
                
                Box(
                    Modifier
                        .size(240.dp)
                        .shadow(16.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(6.dp, PrimaryGreen.copy(alpha = 0.3f), CircleShape), 
                    Alignment.Center
                ) {
                    if (foto != null) {
                        Image(foto!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Face, null, Modifier.size(80.dp), tint = Color.LightGray)
                            Text("Foto Selfie", style = MaterialTheme.typography.labelMedium, color = Color.LightGray)
                        }
                    }
                }
                
                Spacer(Modifier.height(32.dp))
                
                OutlinedButton(
                    { cameraPerm.launch(Manifest.permission.CAMERA) }, 
                    Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, PrimaryGreen)
                ) { 
                    Icon(Icons.Default.CameraAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text("AMBIL FOTO ULANG", fontWeight = FontWeight.Bold) 
                }
                
                Spacer(Modifier.height(16.dp))
                
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = PrimaryGreen, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Samarkan Lokasi (Privasi)", Modifier.weight(1f), fontSize = 14.sp)
                    Switch(checked = privacyMode, onCheckedChange = { privacyMode = it })
                }

                Spacer(Modifier.height(32.dp))

                Button(
                    {
                        if (foto != null && userLoc != null) {
                            // Check schedule if coming from schedule screen
                            if (schedDay != null && schedStart != null && schedEnd != null && selectedStatus == "Hadir") {
                                if (!isWithinSchedule(schedDay, schedStart, schedEnd)) {
                                    Toast.makeText(context, "Absensi ditolak: Diluar waktu mata kuliah!", Toast.LENGTH_LONG).show()
                                    return@Button
                                }
                            }

                            var finalLat = userLoc!!.latitude
                            var finalLon = userLoc!!.longitude
                            var finalDistance = distanceToCampus ?: 0.0
                            if (privacyMode) {
                                finalLat += (Random.nextDouble() - 0.5) * 0.001
                                finalLon += (Random.nextDouble() - 0.5) * 0.001
                                finalDistance = calculateDistance(finalLat, finalLon, CAMPUS_LAT, CAMPUS_LON)
                            }

                            val payload = AttendancePayload(
                                npm = user.npm,
                                nama = user.nama,
                                latitude = finalLat,
                                longitude = finalLon,
                                mataKuliah = selectedCourse,
                                status = selectedStatus,
                                foto = foto!!,
                                distance = finalDistance
                            )

                            kirimKeN8n(activity, payload, { base64 ->
                                prefs.saveAttendance(user.npm, AttendanceLog(System.currentTimeMillis(), selectedCourse, selectedStatus, base64, finalLat, finalLon, finalDistance))
                                activity.runOnUiThread { navController.navigate(Screen.Success.route) }
                            }, { isLoading = it })
                        } else Toast.makeText(context, "Harap ambil foto & aktifkan GPS", Toast.LENGTH_SHORT).show()
                    }, 
                    Modifier.fillMaxWidth().height(64.dp), 
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when(selectedStatus) {
                            "Hadir" -> Color(0xFF4CAF50)
                            "Izin" -> Color(0xFFFF9800)
                            else -> Color(0xFFF44336)
                        }
                    ),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 3.dp)
                    } else {
                        Icon(Icons.Default.Send, null, tint = Color.White)
                        Spacer(Modifier.width(12.dp))
                        Text("KIRIM PRESENSI - $selectedStatus", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
fun SuccessScreen(navController: NavHostController) {
    AppBackground {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp), 
            horizontalAlignment = Alignment.CenterHorizontally, 
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(160.dp),
                shape = CircleShape,
                color = PrimaryGreen.copy(alpha = 0.12f)
            ) {
                Icon(Icons.Default.CheckCircle, null, Modifier.padding(32.dp), PrimaryGreen)
            }
            Spacer(Modifier.height(32.dp))
            Text("Absensi Berhasil!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = PrimaryGreen)
            Text("Data Anda telah tercatat di sistem.", style = MaterialTheme.typography.bodyMedium, color = Color.Gray, textAlign = TextAlign.Center)
            Spacer(Modifier.height(64.dp))
            Button(
                { navController.navigate(Screen.Home.route) { popUpTo(Screen.Home.route) { inclusive = true } } }, 
                Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) { Text("KEMBALI KE BERANDA", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(navController: NavHostController, prefs: PreferenceManager) {
    val user = prefs.getLoggedInUser() ?: User("", "", "")
    val logs = remember { prefs.getAttendanceLogs(user.npm) }
    Scaffold(
        topBar = { 
            TopAppBar(
                title = { Text("Riwayat Absensi", color = Color.White, fontWeight = FontWeight.Bold) }, 
                navigationIcon = { IconButton({ navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } }, 
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryGreen)
            ) 
        }
    ) { p ->
        AppBackground {
            if (logs.isEmpty()) {
                Box(modifier = Modifier.padding(p).fillMaxSize(), contentAlignment = Alignment.Center) { 
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.History, null, Modifier.size(64.dp), Color.LightGray)
                        Spacer(Modifier.height(16.dp))
                        Text("Belum ada riwayat", color = Color.Gray) 
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.padding(p).fillMaxSize().padding(16.dp)) {
                    items(logs) { log ->
                        ElevatedCard(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
                        ) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                val bitmap = log.fotoBase64?.let { base64ToBitmap(it) }
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = null,
                                        modifier = Modifier.size(80.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Color.LightGray, RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Surface(Modifier.size(80.dp), shape = RoundedCornerShape(12.dp), color = Color.LightGray.copy(alpha = 0.2f)) {
                                        Icon(Icons.Default.Person, null, Modifier.padding(20.dp), tint = Color.LightGray)
                                    }
                                }
                                
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(log.mataKuliah, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        SimpleDateFormat("EEEE, dd MMM yyyy", Locale("id", "ID")).format(Date(log.timestamp)), 
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(log.timestamp)) + " WIB", 
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimaryGreen
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = when(log.status) {
                                                "Hadir" -> Color(0xFF4CAF50)
                                                "Izin" -> Color(0xFFFF9800)
                                                else -> Color(0xFFF44336)
                                            }.copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                log.status,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = when(log.status) {
                                                    "Hadir" -> Color(0xFF4CAF50)
                                                    "Izin" -> Color(0xFFFF9800)
                                                    else -> Color(0xFFF44336)
                                                }
                                            )
                                        }
                                    }
                                    
                                    if (log.latitude != null && log.longitude != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.background(PrimaryGreen.copy(alpha = 0.05f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Default.LocationOn, null, tint = PrimaryGreen, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = String.format("%.5f, %.5f", log.latitude, log.longitude),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimaryGreen,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(navController: NavHostController) {
    val schedules = listOf(
        ScheduleItem("INFO-3527", "Pembelajaran Mesin", "F5A1", 3, "Wowon Priatna, S.T., M.Ti", "UBJ-BKS || R. Said Soekanto || SS-411", "Selasa", "08:00", "10:30"),
        ScheduleItem("INFO-3528", "Interaksi Manusia dan Komputer", "F5A5", 3, "Hendarman Lubis, S.Kom., M.Kom.", "UBJ-BKS || R. Said Soekanto || SS-405", "Rabu", "16:15", "18:45"),
        ScheduleItem("INFO-3529", "Pemrograman Perangkat Bergerak", "F5A5", 3, "Arif Rifai Dwiyanto, ST., MTI", "UBJ-BKS || Grha Tanoto || W-104", "Kamis", "13:30", "16:00"),
        ScheduleItem("INFO-3530", "Kecerdasan Buatan", "F5A8", 3, "Kusdarnowo Hantoro, S.Kom, M.Kom.", "UBJ-BKS || R. Said Soekanto || SS-426", "Senin", "10:45", "13:15"),
        ScheduleItem("INFO-3531", "Keamanan Siber", "F5A6", 3, "Arif Rifai Dwiyanto, ST., MTI", "UBJ-BKS || R. Said Soekanto || SS-405", "Kamis", "16:15", "18:45"),
        ScheduleItem("INFO-3532", "Manajemen Proyek Perangkat Lunak", "F5A2", 3, "R Wisnu Prio Pamungkas", "UBJ-BKS || DR. H. M. Yasin || MY-104", "Rabu", "13:30", "16:00"),
        ScheduleItem("INFO-4746", "Etika Profesi", "F7A3", 2, "Dr. Dra. Tyastuti Sri Lestari, M.M.", "UBJ-BKS || R. Said Soekanto || SS-206", "Selasa", "13:30", "15:10"),
        ScheduleItem("MKDU-2007", "Manajemen Sekuriti", "F5A7", 2, "Ratna Salkiawati, S.T., M.Kom", "UBJ-BKS || Grha Tanoto || W-105", "Kamis", "08:00", "09:40")
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jadwal Perkuliahan", color = Color.White, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton({ navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryGreen)
            )
        }
    ) { p ->
        AppBackground {
            Column(modifier = Modifier.padding(p).fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    color = PrimaryOrange.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, tint = PrimaryOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih mata kuliah untuk melakukan absensi.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    items(schedules) { item ->
                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .clickable {
                                    navController.navigate(Screen.Attendance.route + "?course=${item.course}&day=${item.day}&start=${item.timeStart}&end=${item.timeEnd}")
                                },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SuggestionChip(
                                        onClick = {},
                                        label = { Text(item.day) },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = PrimaryGreen.copy(alpha = 0.1f))
                                    )
                                    Text("${item.timeStart} - ${item.timeEnd}", fontWeight = FontWeight.Bold, color = PrimaryGreen, style = MaterialTheme.typography.bodyMedium)
                                }
                                
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(item.course, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B5E20))
                                Text("Kode: ${item.kode} • Kelas: ${item.kelas} (${item.sks} SKS)", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, null, tint = PrimaryOrange, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(item.dosen, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                                
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.MeetingRoom, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(item.room, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(32.dp)) }
                }
            }
        }
    }
}

@Composable
fun EditProfileScreen(navController: NavHostController, prefs: PreferenceManager) {
    val user = prefs.getLoggedInUser() ?: User("", "Guest", "")
    var name by remember { mutableStateOf(user.nama) }
    var password by remember { mutableStateOf(user.password) }
    val context = LocalContext.current

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.Person, null, Modifier.size(80.dp).padding(bottom = 16.dp), PrimaryGreen)
            Text("Edit Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = PrimaryGreen)
            Text("Update your account details", style = MaterialTheme.typography.bodyMedium, color = Color.Gray, modifier = Modifier.padding(bottom = 32.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                leadingIcon = { Icon(Icons.Outlined.Person, null, tint = PrimaryGreen) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = PrimaryGreen) },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done)
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = {
                    if (name.isNotEmpty() && password.isNotEmpty()) {
                        prefs.saveUser(user.copy(nama = name, password = password))
                        Toast.makeText(context, "Profile updated successfully!", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    } else {
                        Toast.makeText(context, "Please fill all fields", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text("SAVE", fontWeight = FontWeight.Bold)
            }
        }
    }
}
