package com.example.sensorscope

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager

    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private var gyroscope: Sensor? = null

    // Raw readings
    private val accelReading = FloatArray(3)
    private val magnetReading = FloatArray(3)

    private var hasAccel = false
    private var hasMag = false

    // UI state
    private var headingDegrees by mutableStateOf(0f)
    private var rollDegrees by mutableStateOf(0f)
    private var pitchDegrees by mutableStateOf(0f)

    private var missingCompassSensors by mutableStateOf(false)
    private var missingGyro by mutableStateOf(false)

    private var lastGyroTimestamp = 0L
    private var rollRad = 0f
    private var pitchRad = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        if (accelerometer == null || magnetometer == null) {
            missingCompassSensors = true
        }
        if (gyroscope == null) {
            missingGyro = true
        }

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CompassLevelScreen(
                        heading = headingDegrees,
                        roll = rollDegrees,
                        pitch = pitchDegrees,
                        missingCompass = missingCompassSensors,
                        missingGyro = missingGyro
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        magnetometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroscope?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return

        when (event.sensor.type) {

            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelReading, 0, accelReading.size)
                hasAccel = true
                updateHeadingIfPossible()
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magnetReading, 0, magnetReading.size)
                hasMag = true
                updateHeadingIfPossible()
            }

            Sensor.TYPE_GYROSCOPE -> {
                if (!missingGyro) updateLevelFromGyro(event)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun updateHeadingIfPossible() {
        if (!hasAccel || !hasMag || missingCompassSensors) return

        if (accelReading.all { it == 0f }) return
        if (magnetReading.all { it == 0f }) return

        val R = FloatArray(9)
        val I = FloatArray(9)

        val success = SensorManager.getRotationMatrix(R, I, accelReading, magnetReading)
        if (!success) return

        val orientation = FloatArray(3)
        SensorManager.getOrientation(R, orientation)

        var az = Math.toDegrees(orientation[0].toDouble()).toFloat()
        if (az.isNaN()) return
        if (az < 0f) az += 360f

        headingDegrees = az
    }

    private fun updateLevelFromGyro(event: SensorEvent) {
        val t = event.timestamp

        if (lastGyroTimestamp != 0L) {
            val dt = (t - lastGyroTimestamp) / 1_000_000_000f
            if (dt > 0f) {
                val wx = event.values[0]
                val wy = event.values[1]

                pitchRad += wx * dt
                rollRad += wy * dt

                pitchDegrees = (pitchRad * 180f / Math.PI.toFloat()).coerceIn(-90f, 90f)
                rollDegrees = (rollRad * 180f / Math.PI.toFloat()).coerceIn(-90f, 90f)
            }
        }

        lastGyroTimestamp = t
    }
}

@Composable
fun CompassLevelScreen(
    heading: Float,
    roll: Float,
    pitch: Float,
    missingCompass: Boolean,
    missingGyro: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D47A1))
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (missingCompass) {
            MissingSensorCard("Compass sensors missing")
        } else {
            CompassCard(heading)
        }

        if (missingGyro) {
            MissingSensorCard("Gyroscope missing")
        } else {
            LevelCard(roll = roll, pitch = pitch)
        }
    }
}

@Composable
fun MissingSensorCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(Color(0xFF311B92)),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Text(
            modifier = Modifier.padding(20.dp),
            text = text,
            color = Color.Yellow,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun CompassCard(heading: Float) {
    val direction = headingToDirection(heading)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(Color(0xFF102027)),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "MAGIC COMPASS",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFC107),
                letterSpacing = 2.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(rotationZ = -heading)
                ) {
                    val radius = size.minDimension / 2f * 0.8f

                    drawCircle(
                        color = Color(0xFF263238),
                        radius = size.minDimension / 2f,
                        style = Stroke(width = 6f)
                    )

                    for (i in 0 until 360 step 15) {
                        val radians = Math.toRadians(i.toDouble()).toFloat()
                        val start = Offset(
                            x = center.x + radius * 0.9f * kotlin.math.sin(radians),
                            y = center.y - radius * 0.9f * kotlin.math.cos(radians)
                        )
                        val end = Offset(
                            x = center.x + radius * kotlin.math.sin(radians),
                            y = center.y - radius * kotlin.math.cos(radians)
                        )
                        drawLine(
                            color = if (i % 90 == 0) Color(0xFFFFC107) else Color(0xFFB0BEC5),
                            start = start,
                            end = end,
                            strokeWidth = if (i % 90 == 0) 6f else 3f,
                            cap = StrokeCap.Round
                        )
                    }

                    drawLine(
                        color = Color(0xFFD50000),
                        start = center,
                        end = Offset(center.x, center.y - radius),
                        strokeWidth = 14f,
                        cap = StrokeCap.Round
                    )

                    drawLine(
                        color = Color.White,
                        start = center,
                        end = Offset(center.x, center.y + radius * 0.5f),
                        strokeWidth = 8f,
                        cap = StrokeCap.Round
                    )
                }

                Text(
                    text = "N",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = String.format("Heading: %03.0f° (%s)", heading, direction),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LevelCard(roll: Float, pitch: Float) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(Color(0xFF1B2225)),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DIGITAL LEVEL",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF64FFDA),
                letterSpacing = 2.sp
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "Roll: ${String.format("%5.1f°", roll)}",
                color = levelColor(roll, pitch),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Pitch: ${String.format("%5.1f°", pitch)}",
                color = levelColor(roll, pitch),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text("Roll bubble", color = Color(0xFFB0BEC5), fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            BubbleBarHorizontal(roll)

            Spacer(modifier = Modifier.height(16.dp))

            Text("Pitch bubble", color = Color(0xFFB0BEC5), fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            BubbleBarVertical(pitch)

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Try to keep both near 0° for a perfectly level stance.",
                color = Color(0xFF90A4AE),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun BubbleBarHorizontal(roll: Float) {
    val normalized = (roll / 45f).coerceIn(-1f, 1f)
    val maxOffset = 80.dp

    Box(
        modifier = Modifier.height(28.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF263238))
    ) {
        Box(
            modifier = Modifier.height(2.dp).fillMaxWidth()
                .align(Alignment.Center)
                .background(Color(0xFF455A64))
        )

        Box(
            modifier = Modifier.size(24.dp)
                .offset(x = maxOffset * normalized)
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(Color(0xFFFFC107))
        )
    }
}

@Composable
fun BubbleBarVertical(pitch: Float) {
    val normalized = (pitch / 45f).coerceIn(-1f, 1f)
    val maxOffset = 60.dp

    Box(
        modifier = Modifier.height(120.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF263238))
    ) {
        Box(
            modifier = Modifier.fillMaxHeight().align(Alignment.Center)
                .background(Color(0xFF455A64))
        )

        Box(
            modifier = Modifier.size(24.dp)
                .offset(y = maxOffset * normalized * -1f)
                .align(Alignment.Center)
                .clip(CircleShape)
                .background(Color(0xFFFFC107))
        )
    }
}

fun headingToDirection(heading: Float): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = ((heading + 22.5f) / 45f).toInt() % 8
    return dirs[index]
}

fun levelColor(roll: Float, pitch: Float): Color {
    val error = maxOf(abs(roll), abs(pitch))
    return when {
        error < 3f -> Color(0xFF00E676)
        error < 10f -> Color(0xFFFFC400)
        else -> Color(0xFFFF5252)
    }
}
