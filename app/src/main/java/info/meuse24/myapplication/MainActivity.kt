package info.meuse24.myapplication

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import info.meuse24.myapplication.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (!isGranted) {
            // Berechtigung wurde abgelehnt - Sie können hier eine Meldung anzeigen
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Berechtigung beim Start prüfen und ggf. anfordern
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CALL_PHONE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    CallForwardingScreen(
                        modifier = Modifier.padding(innerPadding),
                        onDialCode = { code ->
                            dialCode(code)
                        }
                    )
                }
            }
        }
    }

    private fun dialCode(code: String) {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:${Uri.encode(code)}")
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            // Lautsprecher aktivieren
            val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
            audioManager.mode = AudioManager.MODE_IN_CALL
            audioManager.isSpeakerphoneOn = true

            startActivity(intent)
        }
    }
}

@Composable
fun CallForwardingScreen(
    modifier: Modifier = Modifier,
    onDialCode: (String) -> Unit
) {
    var phoneNumber by remember { mutableStateOf("004359133801510") }
    val activateCode = "*21*$phoneNumber**"
    var deactivateCode by remember { mutableStateOf("**21**") }
    var statusCode by remember { mutableStateOf("*021**") }
    var contactName by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact(),
        onResult = { contactUri ->
            contactUri?.let {
                // Zuerst die Contact ID aus der URI holen
                val projection = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME)
                val cursor = context.contentResolver.query(it, projection, null, null, null)
                cursor?.use { contactCursor ->
                    if (contactCursor.moveToFirst()) {
                        val idIndex = contactCursor.getColumnIndex(ContactsContract.Contacts._ID)
                        val nameIndex = contactCursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)

                        if (idIndex != -1) {
                            val contactId = contactCursor.getString(idIndex)

                            // Name speichern
                            if (nameIndex != -1) {
                                contactName = contactCursor.getString(nameIndex)
                            }

                            // Jetzt die Telefonnummer aus der Phone-Tabelle holen
                            val phoneProjection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            val phoneSelection = ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?"
                            val phoneSelectionArgs = arrayOf(contactId)

                            val phoneCursor = context.contentResolver.query(
                                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                phoneProjection,
                                phoneSelection,
                                phoneSelectionArgs,
                                null
                            )

                            phoneCursor?.use { phone ->
                                if (phone.moveToFirst()) {
                                    val numberIndex = phone.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                    if (numberIndex != -1) {
                                        val rawNumber = phone.getString(numberIndex)
                                        phoneNumber = rawNumber.replace(Regex("[^0-9+]"), "")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text(
            text = "A1 Anrufweiterleitung",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Section for phone number input
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Zielrufnummer",
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    modifier = Modifier.weight(1f),
                    label = { Text(contactName ?: "Rufnummer") },
                    singleLine = true
                )
                Button(onClick = { contactPickerLauncher.launch(null) }) {
                    Text("Kontakt")
                }
            }
        }

        // Aktivieren (read-only)
        CallForwardingSection(
            label = "Aktivieren",
            code = activateCode,
            onCodeChange = {},
            onDialClick = { onDialCode(activateCode) },
            readOnly = true
        )

        // Deaktivieren
        CallForwardingSection(
            label = "Deaktivieren",
            code = deactivateCode,
            onCodeChange = { deactivateCode = it },
            onDialClick = { onDialCode(deactivateCode) }
        )

        // Status
        CallForwardingSection(
            label = "Status",
            code = statusCode,
            onCodeChange = { statusCode = it },
            onDialClick = { onDialCode(statusCode) }
        )
    }
}

@Composable
fun CallForwardingSection(
    label: String,
    code: String,
    onCodeChange: (String) -> Unit,
    onDialClick: () -> Unit,
    readOnly: Boolean = false
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium
        )

        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            readOnly = readOnly
        )

        Button(
            onClick = onDialClick,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Wählen")
        }
    }
}
