package com.structurecreator.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile

// ---------------------------------------------------------------------------
// Palette (mirrors the dark theme + accent colors from the original app)
// ---------------------------------------------------------------------------
private val BgColor = Color(0xFF0D0D0D)
private val SurfaceColor = Color(0xFF121212)
private val FieldColor = Color(0xFF171717)
private val TextSecondary = Color(0xFF8C8C99)
private val AccentBlue = Color(0xFF0E2E8C)
private val AccentGreen = Color(0xFF158033)
private val AccentPurple = Color(0xFF732E8C)
private val AccentTeal = Color(0xFF0D7A80)
private val AccentOrange = Color(0xFF8C4A0D)

enum class Screen { HOME, STRUCTURE, WRITER }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = BgColor, surface = SurfaceColor)) {
                Surface(color = BgColor, modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openFolder(context: Context, uri: Uri): DocumentFile? {
    context.contentResolver.takePersistableUriPermission(
        uri,
        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    )
    return DocumentFile.fromTreeUri(context, uri)
}

private fun shortLabel(doc: DocumentFile?): String {
    if (doc == null) return "No folder selected — press Set Folder"
    val name = doc.name ?: doc.uri.lastPathSegment ?: "folder"
    return "Folder → $name"
}

// ---------------------------------------------------------------------------
// Root navigation
// ---------------------------------------------------------------------------
@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    val context = LocalContextHolder()

    var dialog by remember { mutableStateOf<Pair<String, String>?>(null) } // title, message
    var dialogIsError by remember { mutableStateOf(false) }

    fun showMessage(title: String, message: String, isError: Boolean = false) {
        dialog = title to message
        dialogIsError = isError
    }

    val copyPickerLauncher = rememberFolderPicker(context) { doc ->
        try {
            val tree = folderToTree(doc)
            copyToClipboard(context, "structure", tree)
            showMessage("✅ Copied", "Folder structure copied to clipboard:\n\n${preview(tree)}")
        } catch (e: Exception) {
            showMessage("⚠ Error", "Could not read folder:\n${e.message}", isError = true)
        }
    }

    val copyFullPickerLauncher = rememberFolderPicker(context) { doc ->
        try {
            val full = folderToFullText(doc, context.contentResolver)
            copyToClipboard(context, "structure+text", full)
            showMessage("✅ Copied", "Structure + file contents copied to clipboard:\n\n${preview(full)}")
        } catch (e: Exception) {
            showMessage("⚠ Error", "Could not read folder:\n${e.message}", isError = true)
        }
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            onCreateStructures = { screen = Screen.STRUCTURE },
            onWriteFiles = { screen = Screen.WRITER },
            onCopyStructure = { copyPickerLauncher() },
            onCopyStructureText = { copyFullPickerLauncher() }
        )
        Screen.STRUCTURE -> StructureScreen(
            onBack = { screen = Screen.HOME },
            onResult = { title, msg, err -> showMessage(title, msg, err) }
        )
        Screen.WRITER -> WriterScreen(
            onBack = { screen = Screen.HOME },
            onResult = { title, msg, err -> showMessage(title, msg, err) }
        )
    }

    dialog?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("OK") }
            },
            title = {
                Text(
                    title,
                    color = if (dialogIsError) Color(0xFFCC4444) else Color(0xFF33B36B)
                )
            },
            text = { Text(message, fontSize = 13.sp) },
            containerColor = SurfaceColor,
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
}

private fun preview(text: String, maxLines: Int = 16): String {
    val lines = text.lines()
    val head = lines.take(maxLines).joinToString("\n")
    return if (lines.size > maxLines) "$head\n… (${lines.size - maxLines} more lines)" else head
}

/** Small helper so Composables below can grab a plain Context without importing LocalContext everywhere. */
@Composable
private fun LocalContextHolder(): Context = androidx.compose.ui.platform.LocalContext.current

@Composable
private fun rememberFolderPicker(context: Context, onPicked: (DocumentFile) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val doc = openFolder(context, uri)
            if (doc != null) onPicked(doc)
        }
    }
    return { launcher.launch(null) }
}

// ---------------------------------------------------------------------------
// Home screen
// ---------------------------------------------------------------------------
@Composable
fun HomeScreen(
    onCreateStructures: () -> Unit,
    onWriteFiles: () -> Unit,
    onCopyStructure: () -> Unit,
    onCopyStructureText: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            "Structure\nCreator",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Generate folders & files from any pasted tree structure.",
            color = TextSecondary,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))

        HomeButton("Create Structures", AccentBlue, onCreateStructures)
        Spacer(Modifier.height(14.dp))
        HomeButton("Write Files", AccentGreen, onWriteFiles)
        Spacer(Modifier.height(14.dp))
        HomeButton("Copy Structure", AccentPurple, onCopyStructure)
        Spacer(Modifier.height(14.dp))
        HomeButton("Copy Structure + Text", AccentTeal, onCopyStructureText)

        Spacer(Modifier.height(28.dp))
        HintLine("Create Structures", "paste a tree, generate all folders & files")
        HintLine("Write Files", "paste code blocks, write them into existing files")
        HintLine("Copy Structure", "pick any folder, copy its tree to clipboard")
        HintLine("Copy Structure + Text", "copy the tree AND every file's full content")
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun HomeButton(text: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth().height(56.dp)
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HintLine(bold: String, rest: String) {
    Text(
        buildAnnotatedTextHint(bold, rest),
        color = TextSecondary,
        fontSize = 11.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

private fun buildAnnotatedTextHint(bold: String, rest: String) = "$bold — $rest"

// ---------------------------------------------------------------------------
// Shared editor toolbar
// ---------------------------------------------------------------------------
@Composable
private fun EditorToolbar(
    title: String,
    subtitle: String,
    actionLabel: String,
    actionColor: Color,
    onBack: () -> Unit,
    onSetFolder: () -> Unit,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Text("←", color = Color.White, fontSize = 20.sp)
        }
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 10.sp)
        }
        Button(
            onClick = onSetFolder,
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) { Text("Set Folder", fontSize = 12.sp) }
        Spacer(Modifier.width(6.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = actionColor, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) { Text(actionLabel, fontSize = 12.sp) }
    }
}

// ---------------------------------------------------------------------------
// Screen: Create Structures
// ---------------------------------------------------------------------------
private const val STRUCTURE_SAMPLE = """MyProject/
├── main.py
├── assets/
│   └── images/
└── src/
    ├── utils.py
    └── screens/
        └── home_screen.py
"""

@Composable
fun StructureScreen(onBack: () -> Unit, onResult: (String, String, Boolean) -> Unit) {
    val context = LocalContextHolder()
    var text by remember { mutableStateOf(STRUCTURE_SAMPLE) }
    var folder by remember { mutableStateOf<DocumentFile?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) folder = openFolder(context, uri)
    }

    Column(modifier = Modifier.fillMaxSize().background(BgColor)) {
        EditorToolbar(
            title = "Create Structures",
            subtitle = shortLabel(folder),
            actionLabel = "Create",
            actionColor = AccentGreen,
            onBack = onBack,
            onSetFolder = { picker.launch(null) },
            onAction = {
                val body = text.trim()
                val baseDoc = folder
                if (body.isEmpty()) {
                    onResult("No Structure", "Paste a tree in the editor first.", true)
                } else if (baseDoc == null) {
                    onResult("No Save Path", "Press Set Folder to choose a folder first.", true)
                } else {
                    val structure = parseStructure(body)
                    if (structure.isEmpty()) {
                        onResult(
                            "Parse Error",
                            "Could not read the structure.\nUse indentation or tree chars (├ └ │).",
                            true
                        )
                    } else {
                        val (count, err) = createPaths(baseDoc, structure)
                        if (err != null) {
                            onResult("⚠ Error", "Created $count item(s) then hit an error:\n\n$err", true)
                        } else {
                            onResult("✅ Success", "$count item(s) created in:\n\n${baseDoc.name}", false)
                        }
                    }
                }
            }
        )
        CodeEditor(text = text, onValueChange = { text = it })
    }
}

// ---------------------------------------------------------------------------
// Screen: Write Files
// ---------------------------------------------------------------------------
private const val WRITER_SAMPLE = """main.py
print("Hello, world!")

utils.py
def greet(name):
    return f"Hello, {name}!"
"""

@Composable
fun WriterScreen(onBack: () -> Unit, onResult: (String, String, Boolean) -> Unit) {
    val context = LocalContextHolder()
    var text by remember { mutableStateOf(WRITER_SAMPLE) }
    var folder by remember { mutableStateOf<DocumentFile?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) folder = openFolder(context, uri)
    }

    Column(modifier = Modifier.fillMaxSize().background(BgColor)) {
        EditorToolbar(
            title = "Write Files",
            subtitle = shortLabel(folder),
            actionLabel = "Write",
            actionColor = AccentOrange,
            onBack = onBack,
            onSetFolder = { picker.launch(null) },
            onAction = {
                val body = text.trim()
                val baseDoc = folder
                if (body.isEmpty()) {
                    onResult("Nothing to Write", "Paste file blocks in the editor first.", true)
                } else if (baseDoc == null) {
                    onResult("No Folder", "Press Set Folder to choose the target folder first.", true)
                } else {
                    val blocks = parseWriteBlocks(body)
                    if (blocks.isEmpty()) {
                        onResult(
                            "Parse Error",
                            "No filenames found.\n\nEach file block must start with a filename at column 0 (e.g. main.py)",
                            true
                        )
                    } else {
                        val (count, err) = writeFiles(baseDoc, blocks, context.contentResolver)
                        if (err != null) {
                            onResult("⚠ Error", "Wrote $count file(s) then hit an error:\n\n$err", true)
                        } else {
                            onResult("✅ Done", "$count file(s) written to:\n\n${baseDoc.name}", false)
                        }
                    }
                }
            }
        )
        CodeEditor(text = text, onValueChange = { text = it })
    }
}

// ---------------------------------------------------------------------------
// Shared monospace multi-line editor
// ---------------------------------------------------------------------------
@Composable
private fun CodeEditor(text: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxSize()
            .background(FieldColor),
        textStyle = androidx.compose.ui.text.TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = Color.White
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FieldColor,
            unfocusedContainerColor = FieldColor,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Color(0xFF4DBFFF),
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        placeholder = { Text("Paste content here…", color = TextSecondary) }
    )
}
