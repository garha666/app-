package com.example.conexionbt25

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.example.conexionbt25.ui.theme.ConexionBT25Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ConexionBT25Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    BluetoothApp()
                }
            }
        }
    }
}

@Composable
fun BluetoothApp() {
    val context = LocalContext.current
    var receivedValue by remember { mutableStateOf("Esperando datos...") }
    var connectionStatus by remember { mutableStateOf("Desconectado") }
    val coroutineScope = rememberCoroutineScope()
    
    // UUID estándar para SPP (Serial Port Profile) del HC-05
    val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    var bluetoothSocket: BluetoothSocket? by remember { mutableStateOf(null) }

    // Launcher para solicitar permisos en tiempo de ejecución (Android 12+)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val canConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions[Manifest.permission.BLUETOOTH_CONNECT] == true
        } else {
            true
        }
        
        if (canConnect) {
             Toast.makeText(context, "Permisos concedidos. Intenta conectar.", Toast.LENGTH_SHORT).show()
        } else {
             Toast.makeText(context, "Se requieren permisos de Bluetooth.", Toast.LENGTH_SHORT).show()
        }
    }

    fun connectToHC05() {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter

        if (bluetoothAdapter == null) {
            connectionStatus = "Bluetooth no soportado"
            return
        }

        if (!bluetoothAdapter.isEnabled) {
            connectionStatus = "Bluetooth apagado"
            return
        }

        // Verificación de permisos
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                return
            }
        } else {
            // En versiones inferiores a Android 12, los permisos se declaran en el Manifest
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
                // Esto es raro en runtime para permisos normales pre-Android 12, pero LOCATION puede ser necesario para scan
                // Para conectar a un dispositivo ya emparejado, BLUETOOTH es suficiente y es normal permission.
            }
        }

        // Buscar dispositivo HC-05 en los dispositivos vinculados
        val pairedDevices = bluetoothAdapter.bondedDevices
        val hc05Device = pairedDevices?.find { it.name == "HC-05" }

        if (hc05Device != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    withContext(Dispatchers.Main) { connectionStatus = "Conectando a ${hc05Device.name}..." }
                    
                    // Cancelar descubrimiento por si acaso, aunque no estamos escaneando
                    bluetoothAdapter.cancelDiscovery()

                    val socket = hc05Device.createRfcommSocketToServiceRecord(uuid)
                    socket.connect()
                    bluetoothSocket = socket
                    
                    withContext(Dispatchers.Main) { connectionStatus = "Conectado" }

                    // Loop de lectura
                    val inputStream = socket.inputStream
                    val buffer = ByteArray(1024)
                    var bytes: Int

                    while (socket.isConnected) {
                        try {
                            bytes = inputStream.read(buffer)
                            if (bytes != -1) {
                                val message = String(buffer, 0, bytes)
                                withContext(Dispatchers.Main) {
                                    receivedValue = message
                                }
                            } else {
                                break
                            }
                        } catch (e: IOException) {
                            break
                        }
                    }
                } catch (e: IOException) {
                    withContext(Dispatchers.Main) { connectionStatus = "Error: ${e.message}" }
                    try { bluetoothSocket?.close() } catch (e2: Exception) {}
                }
            }
        } else {
            connectionStatus = "Dispositivo HC-05 no encontrado en vinculados"
        }
    }

    fun sendData(data: String) {
        if (bluetoothSocket != null && bluetoothSocket!!.isConnected) {
            try {
                bluetoothSocket!!.outputStream.write(data.toByteArray())
            } catch (e: IOException) {
                Toast.makeText(context, "Error enviando datos", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "No conectado", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = "Control Bluetooth HC-05", style = MaterialTheme.typography.headlineSmall)
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(text = "Estado: $connectionStatus")
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Button(onClick = { connectToHC05() }) {
            Text("Conectar a HC-05")
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = { sendData("1") }) {
                Text("Encender LED")
            }
            Button(onClick = { sendData("0") }) {
                Text("Apagar LED")
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
        
        Text(text = "Dato recibido:")
        OutlinedTextField(
            value = receivedValue,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            singleLine = false
        )
    }
}
