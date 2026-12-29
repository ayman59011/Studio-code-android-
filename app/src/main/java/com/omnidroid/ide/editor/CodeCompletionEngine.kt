package com.omnidroid.ide.editor

import com.omnidroid.ide.model.Language

enum class CompletionItemKind(val label: String, val badge: String) {
    KEYWORD("keyword", "kw"),
    CLASS("class", "cls"),
    FUNCTION("function", "fn"),
    VARIABLE("variable", "var"),
    PROPERTY("property", "prp"),
    SNIPPET("snippet", "snp"),
    RESOURCE("resource", "res")
}

data class CodeCompletionItem(
    val label: String,
    val insertText: String,
    val detail: String,
    val kind: CompletionItemKind,
    val documentation: String = ""
)

object CodeCompletionEngine {

    // Hoisted Regex constants (avoid recompiling on every keystroke)
    private val IDENT_PREFIX_REGEX = Regex("[A-Za-z0-9_]+$")
    private val XML_PREFIX_REGEX = Regex("""(?:<[A-Za-z0-9_.:-]*|@[A-Za-z0-9_+/.-]*|[A-Za-z0-9_]+:[A-Za-z0-9_.-]*|[A-Za-z0-9_.:-]+)$""")
    private val RUST_PREFIX_REGEX = Regex("""(?:#\[[A-Za-z0-9_]*|[A-Za-z0-9_]+(?:::[A-Za-z0-9_]*)?|!)$""")
    private val SNIPPET_PLACEHOLDER_REGEX = Regex("""\$\d+""")

    // Document symbol regexes
    private val KT_VAL_REGEX = Regex("""(?:val|var)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val KT_FUN_REGEX = Regex("""fun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
    private val KT_CLASS_REGEX = Regex("""(?:class|interface|object|enum\s+class|sealed\s+class|data\s+class)\s+([A-Za-z_][A-Za-z0-9_]*)""")

    private val JAVA_METHOD_REGEX = Regex("""(?:public|private|protected|static|final|void|int|String|boolean|double|float|long)\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
    private val JAVA_VAR_REGEX = Regex("""(?:int|String|boolean|float|double|long|List|Map|Set|[A-Z][A-Za-z0-9_]*)\s+([A-Za-z_][A-Za-z0-9_]*)\s*=""")
    private val JAVA_CLASS_REGEX = Regex("""(?:class|interface|enum)\s+([A-Za-z_][A-Za-z0-9_]*)""")

    private val DART_CLASS_REGEX = Regex("""(?:abstract\s+)?(?:class|enum|mixin|extension)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val DART_VAR_REGEX = Regex("""(?:final|const|var|late(?:\s+final)?)\s+(?:[A-Za-z0-9_<>?]+\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*[=;]""")
    private val DART_FN_REGEX = Regex("""(?:void|Future<[^>]*>|Widget|String|int|double|bool|dynamic|List<[^>]*>|Map<[^>]*>)\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")

    private val RUST_LET_REGEX = Regex("""let\s+(?:mut\s+)?([A-Za-z_][A-Za-z0-9_]*)""")
    private val RUST_FN_REGEX = Regex("""(?:pub(?:\s*\([^)]+\))?\s+)?(?:async\s+)?(?:unsafe\s+)?fn\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?:<[^>]*>)?\s*\(([^)]*)\)""")
    private val RUST_TYPE_REGEX = Regex("""(?:pub(?:\s*\([^)]+\))?\s+)?(?:struct|enum|trait|mod|type)\s+([A-Za-z_][A-Za-z0-9_]*)""")

    private val XML_ID_REGEX = Regex("android:id=\"@\\+id/([A-Za-z0-9_]+)\"")
    private val XML_STRING_REGEX = Regex("<string\\s+name=\"([A-Za-z0-9_]+)\"")
    private val XML_COLOR_REGEX = Regex("<color\\s+name=\"([A-Za-z0-9_]+)\"")

    private val JAVA_CONTROL_KEYWORDS = setOf("if", "for", "while", "switch", "catch", "new", "return")

    // Kotlin & Jetpack Compose builtins
    private val KOTLIN_BUILTINS = listOf(
        CodeCompletionItem("fun", "fun $1($2) {\n    $3\n}", "Kotlin function declaration", CompletionItemKind.KEYWORD),
        CodeCompletionItem("val", "val $1 = $2", "Immutable property/variable", CompletionItemKind.KEYWORD),
        CodeCompletionItem("var", "var $1 = $2", "Mutable property/variable", CompletionItemKind.KEYWORD),
        CodeCompletionItem("class", "class $1 {\n    $2\n}", "Kotlin class declaration", CompletionItemKind.KEYWORD),
        CodeCompletionItem("data class", "data class $1($2)", "Kotlin data class", CompletionItemKind.SNIPPET),
        CodeCompletionItem("sealed class", "sealed class $1 {\n    $2\n}", "Kotlin sealed class hierarchy", CompletionItemKind.SNIPPET),
        CodeCompletionItem("object", "object $1 {\n    $2\n}", "Singleton object declaration", CompletionItemKind.KEYWORD),
        CodeCompletionItem("interface", "interface $1 {\n    $2\n}", "Kotlin interface", CompletionItemKind.KEYWORD),
        CodeCompletionItem("override fun", "override fun $1($2) {\n    super.$1($2)\n}", "Override superclass method", CompletionItemKind.SNIPPET),
        CodeCompletionItem("suspend fun", "suspend fun $1($2) {\n    $3\n}", "Suspending coroutine function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("when", "when ($1) {\n    $2 -> {\n        $3\n    }\n    else -> {}\n}", "Kotlin when expression", CompletionItemKind.SNIPPET),
        CodeCompletionItem("if / else", "if ($1) {\n    $2\n} else {\n    $3\n}", "Conditional block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("for loop", "for ($1 in $2) {\n    $3\n}", "For-in loop", CompletionItemKind.SNIPPET),
        CodeCompletionItem("try / catch", "try {\n    $1\n} catch (e: Exception) {\n    $2\n}", "Exception handling block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("@Composable fun", "@Composable\nfun $1($2) {\n    $3\n}", "Jetpack Compose function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("println(message)", "println($1)", "Unit - Print line to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("print(message)", "print($1)", "Unit - Print to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("remember { mutableStateOf() }", "remember { mutableStateOf($1) }", "Compose State holder", CompletionItemKind.SNIPPET),
        CodeCompletionItem("remember { mutableIntStateOf() }", "remember { mutableIntStateOf($1) }", "Compose Int State holder", CompletionItemKind.SNIPPET),
        CodeCompletionItem("rememberCoroutineScope()", "rememberCoroutineScope()", "CoroutineScope for Compose", CompletionItemKind.FUNCTION),
        CodeCompletionItem("derivedStateOf { }", "remember { derivedStateOf { $1 } }", "Derived Compose state", CompletionItemKind.SNIPPET),
        CodeCompletionItem("LaunchedEffect(key) { }", "LaunchedEffect($1) {\n    $2\n}", "Compose Coroutine side-effect", CompletionItemKind.SNIPPET),
        CodeCompletionItem("DisposableEffect(key) { }", "DisposableEffect($1) {\n    $2\n    onDispose { }\n}", "Compose cleanup effect", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Scaffold { }", "Scaffold(\n    topBar = { TopAppBar(title = { Text(\"$1\") }) }\n) { padding ->\n    $2\n}", "M3 Scaffold layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Column(modifier = ...) { }", "Column(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Column Layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Row(modifier = ...) { }", "Row(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Row Layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Box(modifier = ...) { }", "Box(modifier = Modifier.fillMaxSize()) {\n    $1\n}", "M3 Box Layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Card { }", "Card(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Card container", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Surface { }", "Surface(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Surface container", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Spacer(height)", "Spacer(modifier = Modifier.height($1.dp))", "Vertical spacing", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Text(text = ...)", "Text(text = \"$1\")", "M3 Text Composable", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Button(onClick = { }) { }", "Button(onClick = { $1 }) {\n    Text(\"$2\")\n}", "M3 Button Composable", CompletionItemKind.SNIPPET),
        CodeCompletionItem("IconButton(onClick = { }) { }", "IconButton(onClick = { $1 }) {\n    Icon($2, contentDescription = null)\n}", "M3 IconButton Composable", CompletionItemKind.SNIPPET),
        CodeCompletionItem("OutlinedTextField(value, onValueChange)", "OutlinedTextField(value = $1, onValueChange = { $2 })", "M3 Text Field", CompletionItemKind.SNIPPET),
        CodeCompletionItem("LazyColumn { }", "LazyColumn(modifier = Modifier.fillMaxSize()) {\n    items($1) { item ->\n        $2\n    }\n}", "M3 Lazy Column List", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Modifier.fillMaxWidth()", "Modifier.fillMaxWidth()", "Modifier extension", CompletionItemKind.PROPERTY),
        CodeCompletionItem("Modifier.fillMaxSize()", "Modifier.fillMaxSize()", "Modifier extension", CompletionItemKind.PROPERTY),
        CodeCompletionItem("Modifier.padding(dp)", "Modifier.padding($1.dp)", "Modifier extension", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Modifier.clickable { }", "Modifier.clickable { $1 }", "Modifier click handler", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.d(tag, msg)", "Log.d(\"$1\", \"$2\")", "Android Logger (Debug)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.e(tag, msg)", "Log.e(\"$1\", \"$2\")", "Android Logger (Error)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.i(tag, msg)", "Log.i(\"$1\", \"$2\")", "Android Logger (Info)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Toast.makeText(context, text, len).show()", "Toast.makeText(context, \"$1\", Toast.LENGTH_SHORT).show()", "Display Android Toast", CompletionItemKind.SNIPPET),
        CodeCompletionItem("coroutineScope.launch { }", "coroutineScope.launch {\n    $1\n}", "Launch coroutine block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("withContext(Dispatchers.IO) { }", "withContext(Dispatchers.IO) {\n    $1\n}", "Switch to IO Dispatcher", CompletionItemKind.SNIPPET),
        CodeCompletionItem("viewModelScope.launch { }", "viewModelScope.launch {\n    $1\n}", "Launch ViewModel Coroutine", CompletionItemKind.SNIPPET),
        CodeCompletionItem("MutableStateFlow(initial)", "MutableStateFlow($1)", "StateFlow holder", CompletionItemKind.CLASS),
        CodeCompletionItem("collectAsState()", "collectAsState()", "Compose StateFlow collector", CompletionItemKind.FUNCTION),
        CodeCompletionItem("onCreate(savedInstanceState)", "override fun onCreate(savedInstanceState: Bundle?) {\n    super.onCreate(savedInstanceState)\n    $1\n}", "Activity onCreate lifecycle", CompletionItemKind.SNIPPET),
        CodeCompletionItem("findViewById<T>(R.id.x)", "findViewById<$1>(R.id.$2)", "Android View lookup", CompletionItemKind.FUNCTION),
        CodeCompletionItem("MaterialTheme.colorScheme", "MaterialTheme.colorScheme.$1", "M3 color scheme", CompletionItemKind.PROPERTY)
    )

    // Java & Android SDK builtins
    private val JAVA_BUILTINS = listOf(
        CodeCompletionItem("public", "public ", "Access modifier", CompletionItemKind.KEYWORD),
        CodeCompletionItem("private", "private ", "Access modifier", CompletionItemKind.KEYWORD),
        CodeCompletionItem("protected", "protected ", "Access modifier", CompletionItemKind.KEYWORD),
        CodeCompletionItem("static", "static ", "Static modifier", CompletionItemKind.KEYWORD),
        CodeCompletionItem("final", "final ", "Final modifier", CompletionItemKind.KEYWORD),
        CodeCompletionItem("class", "public class $1 {\n    $2\n}", "Java class declaration", CompletionItemKind.KEYWORD),
        CodeCompletionItem("interface", "public interface $1 {\n    $2\n}", "Java interface declaration", CompletionItemKind.KEYWORD),
        CodeCompletionItem("@Override", "@Override\npublic $1 $2($3) {\n    $4\n}", "Override annotation + method", CompletionItemKind.SNIPPET),
        CodeCompletionItem("if / else", "if ($1) {\n    $2\n} else {\n    $3\n}", "Conditional block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("for (int i = 0; ...)", "for (int i = 0; i < $1; i++) {\n    $2\n}", "Indexed for loop", CompletionItemKind.SNIPPET),
        CodeCompletionItem("try / catch", "try {\n    $1\n} catch (Exception e) {\n    e.printStackTrace();\n}", "Exception handling", CompletionItemKind.SNIPPET),
        CodeCompletionItem("System.out.println()", "System.out.println($1);", "void - Standard stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("System.out.print()", "System.out.print($1);", "void - Standard stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.d(TAG, message)", "Log.d(TAG, \"$1\");", "Android Logger (Debug)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.e(TAG, message)", "Log.e(TAG, \"$1\");", "Android Logger (Error)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()", "Toast.makeText(this, \"$1\", Toast.LENGTH_SHORT).show();", "Android Toast", CompletionItemKind.SNIPPET),
        CodeCompletionItem("findViewById(R.id.name)", "findViewById(R.id.$1);", "View lookup", CompletionItemKind.FUNCTION),
        CodeCompletionItem("setContentView(R.layout.activity_main)", "setContentView(R.layout.$1);", "Activity Layout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("setOnClickListener", "setOnClickListener(v -> {\n    $1\n});", "View click listener lambda", CompletionItemKind.SNIPPET),
        CodeCompletionItem("onCreate(Bundle)", "@Override\nprotected void onCreate(Bundle savedInstanceState) {\n    super.onCreate(savedInstanceState);\n    setContentView(R.layout.$1);\n}", "Activity onCreate method", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Intent intent = new Intent(this, Target.class)", "Intent intent = new Intent(this, $1.class);\nstartActivity(intent);", "Start Activity Intent", CompletionItemKind.SNIPPET),
        CodeCompletionItem("public static void main(String[] args)", "public static void main(String[] args) {\n    $1\n}", "Main entry point", CompletionItemKind.SNIPPET),
        CodeCompletionItem("new ArrayList<>()", "new ArrayList<>()", "List instantiation", CompletionItemKind.CLASS),
        CodeCompletionItem("new HashMap<>()", "new HashMap<>()", "Map instantiation", CompletionItemKind.CLASS),
        CodeCompletionItem("StringBuilder", "StringBuilder sb = new StringBuilder();", "Mutable string builder", CompletionItemKind.CLASS),
        CodeCompletionItem("AlertDialog.Builder", "new AlertDialog.Builder(this)\n    .setTitle(\"$1\")\n    .setMessage(\"$2\")\n    .setPositiveButton(\"OK\", null)\n    .show();", "Android AlertDialog", CompletionItemKind.SNIPPET),
        CodeCompletionItem("SharedPreferences", "SharedPreferences prefs = getSharedPreferences(\"$1\", MODE_PRIVATE);", "Android key-value storage", CompletionItemKind.CLASS),
        CodeCompletionItem("Handler(Looper.getMainLooper())", "new Handler(Looper.getMainLooper()).post(() -> {\n    $1\n});", "Post task to main thread", CompletionItemKind.SNIPPET)
    )

    // Dart & Flutter builtins
    private val DART_BUILTINS = listOf(
        CodeCompletionItem("import material", "import 'package:flutter/material.dart';", "Import Flutter Material library", CompletionItemKind.SNIPPET),
        CodeCompletionItem("void main()", "void main() {\n  runApp(const $1());\n}", "Flutter entry point", CompletionItemKind.SNIPPET),
        CodeCompletionItem("StatelessWidget", "class $1 extends StatelessWidget {\n  const $1({super.key});\n\n  @override\n  Widget build(BuildContext context) {\n    return $2;\n  }\n}", "Flutter StatelessWidget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("StatefulWidget", "class $1 extends StatefulWidget {\n  const $1({super.key});\n\n  @override\n  State<$1> createState() => _$1State();\n}\n\nclass _$1State extends State<$1> {\n  @override\n  Widget build(BuildContext context) {\n    return $2;\n  }\n}", "Flutter StatefulWidget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Widget build(BuildContext)", "@override\nWidget build(BuildContext context) {\n  return $1;\n}", "Widget build method", CompletionItemKind.SNIPPET),
        CodeCompletionItem("setState(() { })", "setState(() {\n  $1\n});", "Trigger widget rebuild", CompletionItemKind.FUNCTION),
        CodeCompletionItem("initState()", "@override\nvoid initState() {\n  super.initState();\n  $1\n}", "State initialization", CompletionItemKind.SNIPPET),
        CodeCompletionItem("dispose()", "@override\nvoid dispose() {\n  $1\n  super.dispose();\n}", "State cleanup", CompletionItemKind.SNIPPET),
        CodeCompletionItem("MaterialApp", "MaterialApp(\n  title: '$1',\n  theme: ThemeData(useMaterial3: true),\n  home: const $2(),\n)", "Root Material application", CompletionItemKind.CLASS),
        CodeCompletionItem("Scaffold", "Scaffold(\n  appBar: AppBar(title: const Text('$1')),\n  body: $2,\n)", "Material page scaffold", CompletionItemKind.CLASS),
        CodeCompletionItem("AppBar", "AppBar(\n  title: const Text('$1'),\n)", "Top app bar widget", CompletionItemKind.CLASS),
        CodeCompletionItem("Container", "Container(\n  padding: const EdgeInsets.all(16),\n  child: $1,\n)", "Box container widget", CompletionItemKind.CLASS),
        CodeCompletionItem("Center", "Center(\n  child: $1,\n)", "Center child widget", CompletionItemKind.CLASS),
        CodeCompletionItem("Column", "Column(\n  mainAxisAlignment: MainAxisAlignment.center,\n  children: [\n    $1\n  ],\n)", "Vertical flex layout", CompletionItemKind.CLASS),
        CodeCompletionItem("Row", "Row(\n  mainAxisAlignment: MainAxisAlignment.spaceBetween,\n  children: [\n    $1\n  ],\n)", "Horizontal flex layout", CompletionItemKind.CLASS),
        CodeCompletionItem("Stack", "Stack(\n  children: [\n    $1\n  ],\n)", "Overlay stack layout", CompletionItemKind.CLASS),
        CodeCompletionItem("Expanded", "Expanded(\n  child: $1,\n)", "Expand inside Row/Column", CompletionItemKind.CLASS),
        CodeCompletionItem("SizedBox", "const SizedBox(height: $1)", "Fixed-size box / spacer", CompletionItemKind.CLASS),
        CodeCompletionItem("Padding", "Padding(\n  padding: const EdgeInsets.all($1),\n  child: $2,\n)", "Padding wrapper widget", CompletionItemKind.CLASS),
        CodeCompletionItem("Card", "Card(\n  child: Padding(\n    padding: const EdgeInsets.all(12),\n    child: $1,\n  ),\n)", "Material Card widget", CompletionItemKind.CLASS),
        CodeCompletionItem("ListView.builder", "ListView.builder(\n  itemCount: $1,\n  itemBuilder: (context, index) {\n    return $2;\n  },\n)", "Lazy scrolling list", CompletionItemKind.SNIPPET),
        CodeCompletionItem("SingleChildScrollView", "SingleChildScrollView(\n  child: $1,\n)", "Scrollable container", CompletionItemKind.CLASS),
        CodeCompletionItem("Text", "const Text('$1')", "Text display widget", CompletionItemKind.CLASS),
        CodeCompletionItem("TextStyle", "const TextStyle(fontSize: $1, fontWeight: FontWeight.bold)", "Text styling", CompletionItemKind.CLASS),
        CodeCompletionItem("ElevatedButton", "ElevatedButton(\n  onPressed: () {\n    $1\n  },\n  child: const Text('$2'),\n)", "Elevated Material button", CompletionItemKind.SNIPPET),
        CodeCompletionItem("TextButton", "TextButton(\n  onPressed: () {\n    $1\n  },\n  child: const Text('$2'),\n)", "Text button widget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("OutlinedButton", "OutlinedButton(\n  onPressed: () {\n    $1\n  },\n  child: const Text('$2'),\n)", "Outlined button widget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("IconButton", "IconButton(\n  onPressed: () {\n    $1\n  },\n  icon: const Icon(Icons.$2),\n)", "Icon button widget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("FloatingActionButton", "FloatingActionButton(\n  onPressed: () {\n    $1\n  },\n  child: const Icon(Icons.add),\n)", "Floating action button", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Icon", "const Icon(Icons.$1)", "Material icon widget", CompletionItemKind.CLASS),
        CodeCompletionItem("TextField", "TextField(\n  decoration: const InputDecoration(labelText: '$1'),\n  onChanged: (value) {\n    $2\n  },\n)", "Input text field", CompletionItemKind.SNIPPET),
        CodeCompletionItem("TextEditingController", "final TextEditingController _controller = TextEditingController();", "TextField controller", CompletionItemKind.CLASS),
        CodeCompletionItem("CircularProgressIndicator", "const CircularProgressIndicator()", "Loading spinner", CompletionItemKind.CLASS),
        CodeCompletionItem("SnackBar", "ScaffoldMessenger.of(context).showSnackBar(\n  const SnackBar(content: Text('$1')),\n);", "Show Material SnackBar", CompletionItemKind.SNIPPET),
        CodeCompletionItem("showDialog", "showDialog(\n  context: context,\n  builder: (context) => AlertDialog(\n    title: const Text('$1'),\n    content: const Text('$2'),\n  ),\n);", "Show Material dialog", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Navigator.push", "Navigator.push(\n  context,\n  MaterialPageRoute(builder: (_) => const $1()),\n);", "Navigate to route", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Navigator.pop", "Navigator.pop(context);", "Pop current route", CompletionItemKind.FUNCTION),
        CodeCompletionItem("FutureBuilder", "FutureBuilder<$1>(\n  future: $2,\n  builder: (context, snapshot) {\n    if (snapshot.hasData) {\n      return $3;\n    }\n    return const CircularProgressIndicator();\n  },\n)", "Async Future widget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("StreamBuilder", "StreamBuilder<$1>(\n  stream: $2,\n  builder: (context, snapshot) {\n    return $3;\n  },\n)", "Reactive Stream widget", CompletionItemKind.SNIPPET),
        CodeCompletionItem("ThemeData", "ThemeData(colorSchemeSeed: Colors.$1, useMaterial3: true)", "Material 3 theme", CompletionItemKind.CLASS),
        CodeCompletionItem("EdgeInsets.all", "EdgeInsets.all($1)", "Uniform padding/margin", CompletionItemKind.FUNCTION),
        CodeCompletionItem("EdgeInsets.symmetric", "EdgeInsets.symmetric(horizontal: $1, vertical: $2)", "Symmetric padding/margin", CompletionItemKind.FUNCTION),
        CodeCompletionItem("BorderRadius.circular", "BorderRadius.circular($1)", "Rounded corners", CompletionItemKind.FUNCTION),
        CodeCompletionItem("BoxDecoration", "BoxDecoration(\n  color: Colors.$1,\n  borderRadius: BorderRadius.circular(12),\n)", "Container decoration", CompletionItemKind.CLASS),
        CodeCompletionItem("BuildContext", "BuildContext", "Widget tree context", CompletionItemKind.CLASS),
        CodeCompletionItem("Future<void> async", "Future<void> $1() async {\n  $2\n}", "Async Dart function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("print()", "print($1);", "Print to console", CompletionItemKind.FUNCTION),
        CodeCompletionItem("final", "final ", "Single-assignment variable", CompletionItemKind.KEYWORD),
        CodeCompletionItem("const", "const ", "Compile-time constant", CompletionItemKind.KEYWORD),
        CodeCompletionItem("class", "class $1 {\n  $2\n}", "Dart class declaration", CompletionItemKind.KEYWORD)
    )

    // XML (Android layouts, Manifest, resources)
    private val XML_BUILTINS = listOf(
        CodeCompletionItem("android:layout_width=\"match_parent\"", "android:layout_width=\"match_parent\"", "Fill parent width", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_width=\"wrap_content\"", "android:layout_width=\"wrap_content\"", "Wrap content width", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_height=\"match_parent\"", "android:layout_height=\"match_parent\"", "Fill parent height", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_height=\"wrap_content\"", "android:layout_height=\"wrap_content\"", "Wrap content height", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:id=\"@+id/name\"", "android:id=\"@+id/$1\"", "View resource ID", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:text=\"@string/app_name\"", "android:text=\"@string/$1\"", "String resource reference", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:textSize=\"16sp\"", "android:textSize=\"$1sp\"", "Text size in sp", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:textColor=\"#FFFFFF\"", "android:textColor=\"#$1\"", "Text color hex/ref", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:background=\"@color/...\"", "android:background=\"$1\"", "Background color/drawable", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:padding=\"16dp\"", "android:padding=\"$1dp\"", "Inner padding", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_margin=\"8dp\"", "android:layout_margin=\"$1dp\"", "Outer margin", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:orientation=\"vertical\"", "android:orientation=\"vertical\"", "LinearLayout vertical", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:orientation=\"horizontal\"", "android:orientation=\"horizontal\"", "LinearLayout horizontal", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:gravity=\"center\"", "android:gravity=\"center\"", "Child alignment", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_gravity=\"center\"", "android:layout_gravity=\"center\"", "Self alignment in parent", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_weight=\"1\"", "android:layout_weight=\"1\"", "LinearLayout flex weight", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:visibility=\"gone\"", "android:visibility=\"gone\"", "Visibility: visible/invisible/gone", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:hint=\"...\"", "android:hint=\"$1\"", "EditText placeholder hint", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:inputType=\"text\"", "android:inputType=\"$1\"", "EditText keyboard type", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:src=\"@drawable/...\"", "android:src=\"@drawable/$1\"", "ImageView drawable", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:name=\"...\"", "android:name=\"$1\"", "Manifest component name", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:exported=\"true\"", "android:exported=\"true\"", "Component exported flag", CompletionItemKind.PROPERTY),
        CodeCompletionItem("xmlns:android", "xmlns:android=\"http://schemas.android.com/apk/res/android\"", "Android XML namespace", CompletionItemKind.PROPERTY),
        CodeCompletionItem("xmlns:app", "xmlns:app=\"http://schemas.android.com/apk/res-auto\"", "App/Material namespace", CompletionItemKind.PROPERTY),
        CodeCompletionItem("<LinearLayout>...</LinearLayout>", "<LinearLayout\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"wrap_content\"\n    android:orientation=\"vertical\">\n    $1\n</LinearLayout>", "LinearLayout container", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<FrameLayout>...</FrameLayout>", "<FrameLayout\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"match_parent\">\n    $1\n</FrameLayout>", "FrameLayout container", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<ScrollView>...</ScrollView>", "<ScrollView\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"match_parent\">\n    $1\n</ScrollView>", "ScrollView container", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<TextView ... />", "<TextView\n    android:id=\"@+id/$1\"\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$2\" />", "TextView element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<EditText ... />", "<EditText\n    android:id=\"@+id/$1\"\n    android:layout_width=\"match_parent\"\n    android:layout_height=\"wrap_content\"\n    android:hint=\"$2\" />", "EditText input element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<Button ... />", "<Button\n    android:id=\"@+id/$1\"\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$2\" />", "Button element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<ImageView ... />", "<ImageView\n    android:id=\"@+id/$1\"\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:src=\"@drawable/$2\" />", "ImageView element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<CheckBox ... />", "<CheckBox\n    android:id=\"@+id/$1\"\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$2\" />", "CheckBox element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<ProgressBar ... />", "<ProgressBar\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\" />", "Loading indicator", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<uses-permission ... />", "<uses-permission android:name=\"android.permission.$1\" />", "Android permission entry", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<activity ... />", "<activity\n    android:name=\".$1\"\n    android:exported=\"false\" />", "Manifest activity entry", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<string name=\"...\">", "<string name=\"$1\">$2</string>", "String resource entry", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<color name=\"...\">", "<color name=\"$1\">#$2</color>", "Color resource entry", CompletionItemKind.SNIPPET)
    )

    // Rust builtins
    private val RUST_BUILTINS = listOf(
        CodeCompletionItem("let", "let $1 = $2;", "Immutable binding", CompletionItemKind.KEYWORD),
        CodeCompletionItem("let mut", "let mut $1 = $2;", "Mutable binding", CompletionItemKind.KEYWORD),
        CodeCompletionItem("fn name() { }", "fn $1() {\n    $2\n}", "Rust function declaration", CompletionItemKind.SNIPPET),
        CodeCompletionItem("pub fn name() -> T", "pub fn $1() -> $2 {\n    $3\n}", "Public Rust function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("async fn name()", "pub async fn $1() -> Result<$2, Box<dyn std::error::Error>> {\n    $3\n}", "Async Rust function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("println!(fmt, ...)", "println!(\"{}\", $1);", "Macro - Print formatted line to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("eprintln!(fmt, ...)", "eprintln!(\"{}\", $1);", "Macro - Print formatted line to stderr", CompletionItemKind.FUNCTION),
        CodeCompletionItem("format!(fmt, ...)", "format!(\"{}\", $1)", "Macro - Allocate formatted String", CompletionItemKind.FUNCTION),
        CodeCompletionItem("dbg!(expr)", "dbg!($1)", "Macro - Debug print expression", CompletionItemKind.FUNCTION),
        CodeCompletionItem("vec![...]", "vec![$1]", "Macro - Construct Vec<T>", CompletionItemKind.SNIPPET),
        CodeCompletionItem("panic!(msg)", "panic!(\"$1\");", "Macro - Panic with message", CompletionItemKind.FUNCTION),
        CodeCompletionItem("assert_eq!(a, b)", "assert_eq!($1, $2);", "Macro - Assert equality", CompletionItemKind.FUNCTION),
        CodeCompletionItem("todo!()", "todo!(\"$1\")", "Macro - Placeholder panic", CompletionItemKind.FUNCTION),
        CodeCompletionItem("struct Name { }", "pub struct $1 {\n    $2\n}", "Rust struct definition", CompletionItemKind.CLASS),
        CodeCompletionItem("enum Name { }", "pub enum $1 {\n    VariantA,\n    VariantB,\n}", "Rust enum definition", CompletionItemKind.CLASS),
        CodeCompletionItem("impl Name { }", "impl $1 {\n    pub fn new() -> Self {\n        Self { $2 }\n    }\n}", "Implementation block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("trait Name { }", "pub trait $1 {\n    fn execute(&self);\n}", "Rust trait definition", CompletionItemKind.CLASS),
        CodeCompletionItem("match expr { }", "match $1 {\n    Some(v) => v,\n    None => return,\n}", "Pattern matching expression", CompletionItemKind.SNIPPET),
        CodeCompletionItem("if let Some(v)", "if let Some($1) = $2 {\n    $3\n}", "Optional pattern binding", CompletionItemKind.SNIPPET),
        CodeCompletionItem("for x in iter", "for $1 in $2 {\n    $3\n}", "Iterator for loop", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Result<T, E>", "Result<$1, Box<dyn std::error::Error>>", "Fallible return Result type", CompletionItemKind.CLASS),
        CodeCompletionItem("Option<T>", "Option<$1>", "Nullable Option type", CompletionItemKind.CLASS),
        CodeCompletionItem("Some(v)", "Some($1)", "Option Some variant", CompletionItemKind.FUNCTION),
        CodeCompletionItem("None", "None", "Option None variant", CompletionItemKind.KEYWORD),
        CodeCompletionItem("Ok(v)", "Ok($1)", "Result Ok variant", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Err(e)", "Err($1)", "Result Err variant", CompletionItemKind.FUNCTION),
        CodeCompletionItem("String::from(\"\")", "String::from(\"$1\")", "Heap-allocated UTF-8 String", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Vec::new()", "Vec::new()", "Empty growable array", CompletionItemKind.FUNCTION),
        CodeCompletionItem("HashMap::new()", "std::collections::HashMap::new()", "Hash map collection", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Arc::new()", "std::sync::Arc::new($1)", "Atomic reference-counted ptr", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Mutex::new()", "std::sync::Mutex::new($1)", "Mutual exclusion lock", CompletionItemKind.FUNCTION),
        CodeCompletionItem("unwrap_or()", ".unwrap_or($1)", "Fallback value if None/Err", CompletionItemKind.FUNCTION),
        CodeCompletionItem("expect()", ".expect(\"$1\")", "Unwrap with panic message", CompletionItemKind.FUNCTION),
        CodeCompletionItem("to_string()", ".to_string()", "Convert to owned String", CompletionItemKind.FUNCTION),
        CodeCompletionItem("clone()", ".clone()", "Clone value", CompletionItemKind.FUNCTION),
        CodeCompletionItem("serde_json::to_string", "serde_json::to_string(&$1)?", "Serialize struct to JSON", CompletionItemKind.FUNCTION),
        CodeCompletionItem("serde_json::from_str", "serde_json::from_str::<$1>(&$2)?", "Deserialize JSON to struct", CompletionItemKind.FUNCTION),
        CodeCompletionItem("#[derive(Debug, Clone)]", "#[derive(Debug, Clone, PartialEq)]", "Standard Rust derive attributes", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[derive(Serialize, Deserialize)]", "#[derive(Debug, serde::Serialize, serde::Deserialize)]", "Serde JSON derive attributes", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[no_mangle] pub extern \"C\" fn", "#[no_mangle]\npub extern \"C\" fn Java_$1(env: jni::JNIEnv) {\n    $2\n}", "Android JNI exported native function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[cfg(test)] mod tests", "#[cfg(test)]\nmod tests {\n    use super::*;\n\n    #[test]\n    fn it_works() {\n        assert_eq!(2 + 2, 4);\n    }\n}", "Rust unit test module", CompletionItemKind.SNIPPET)
    )

    // Gradle / Gradle KTS builtins
    private val GRADLE_BUILTINS = listOf(
        CodeCompletionItem("plugins { }", "plugins {\n    $1\n}", "Gradle plugins block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("android { }", "android {\n    namespace = \"$1\"\n    compileSdk = 35\n}", "Android extension block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("defaultConfig { }", "defaultConfig {\n    applicationId = \"$1\"\n    minSdk = 26\n    targetSdk = 35\n    versionCode = 1\n    versionName = \"1.0\"\n}", "Android defaultConfig block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("buildTypes { }", "buildTypes {\n    release {\n        isMinifyEnabled = false\n    }\n}", "Build types block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("dependencies { }", "dependencies {\n    $1\n}", "Dependencies block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("implementation(\"...\")", "implementation(\"$1\")", "Implementation dependency", CompletionItemKind.FUNCTION),
        CodeCompletionItem("testImplementation(\"...\")", "testImplementation(\"$1\")", "Unit test dependency", CompletionItemKind.FUNCTION),
        CodeCompletionItem("androidTestImplementation(\"...\")", "androidTestImplementation(\"$1\")", "Instrumented test dependency", CompletionItemKind.FUNCTION),
        CodeCompletionItem("debugImplementation(\"...\")", "debugImplementation(\"$1\")", "Debug-only dependency", CompletionItemKind.FUNCTION),
        CodeCompletionItem("compileSdk", "compileSdk = $1", "Target compile SDK level", CompletionItemKind.PROPERTY),
        CodeCompletionItem("minSdk", "minSdk = $1", "Minimum Android API level", CompletionItemKind.PROPERTY),
        CodeCompletionItem("targetSdk", "targetSdk = $1", "Target Android API level", CompletionItemKind.PROPERTY),
        CodeCompletionItem("buildFeatures { compose = true }", "buildFeatures {\n    compose = true\n}", "Enable Jetpack Compose", CompletionItemKind.SNIPPET),
        CodeCompletionItem("buildFeatures { viewBinding = true }", "buildFeatures {\n    viewBinding = true\n}", "Enable ViewBinding", CompletionItemKind.SNIPPET),
        CodeCompletionItem("repositories { }", "repositories {\n    google()\n    mavenCentral()\n}", "Maven repositories", CompletionItemKind.SNIPPET)
    )

    private val JSON_BUILTINS = listOf(
        CodeCompletionItem("\"name\"", "\"name\": \"$1\"", "JSON name field", CompletionItemKind.PROPERTY),
        CodeCompletionItem("\"version\"", "\"version\": \"$1\"", "JSON version field", CompletionItemKind.PROPERTY),
        CodeCompletionItem("\"description\"", "\"description\": \"$1\"", "JSON description field", CompletionItemKind.PROPERTY),
        CodeCompletionItem("\"dependencies\"", "\"dependencies\": {\n  $1\n}", "JSON dependencies object", CompletionItemKind.PROPERTY),
        CodeCompletionItem("true", "true", "Boolean true", CompletionItemKind.KEYWORD),
        CodeCompletionItem("false", "false", "Boolean false", CompletionItemKind.KEYWORD),
        CodeCompletionItem("null", "null", "Null literal", CompletionItemKind.KEYWORD)
    )

    /**
     * Returns the (prefixStartOffset, prefixText) right before the cursor for the given language.
     * Shared by both getSuggestions() and CodeEditorView's insertion logic so replacements never duplicate characters.
     */
    fun computePrefixRange(textBeforeCursor: String, language: Language): Pair<Int, String> {
        val regex = when (language) {
            Language.XML -> XML_PREFIX_REGEX
            Language.RUST -> RUST_PREFIX_REGEX
            else -> IDENT_PREFIX_REGEX
        }
        val match = regex.find(textBeforeCursor)
        return if (match != null) {
            match.range.first to match.value
        } else {
            textBeforeCursor.length to ""
        }
    }

    /**
     * Strips snippet placeholders ($1, $2, ...) and returns (cleanInsertText, cursorOffsetWithinInsert).
     * If a $1 placeholder exists, the cursor lands right at its position!
     */
    fun resolveSnippet(insertText: String): Pair<String, Int> {
        val firstMatch = SNIPPET_PLACEHOLDER_REGEX.find(insertText)
        val cursorOffset = if (firstMatch != null) {
            // Find exact offset of $1 (or first placeholder) after removing all earlier placeholders
            val targetPlaceholder = if (insertText.contains("$1")) "$1" else firstMatch.value
            val beforeTarget = insertText.substringBefore(targetPlaceholder)
            SNIPPET_PLACEHOLDER_REGEX.replace(beforeTarget, "").length
        } else {
            insertText.length
        }
        val cleaned = SNIPPET_PLACEHOLDER_REGEX.replace(insertText, "")
        return cleaned to cursorOffset.coerceIn(0, cleaned.length)
    }

    /**
     * Extracts declared symbols (functions, classes, variables, XML ids/resources) from the current document.
     */
    fun extractDocumentSymbols(code: String, language: Language): List<CodeCompletionItem> {
        val items = mutableListOf<CodeCompletionItem>()
        val lines = code.lines()

        when (language) {
            Language.KOTLIN -> {
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//")) continue
                    for (m in KT_VAL_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "local variable / property", CompletionItemKind.VARIABLE))
                    }
                    for (m in KT_FUN_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        val params = m.groupValues[2]
                        items.add(CodeCompletionItem("$name($params)", "$name($1)", "function declared in file", CompletionItemKind.FUNCTION))
                    }
                    for (m in KT_CLASS_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "class declared in file", CompletionItemKind.CLASS))
                    }
                }
            }
            Language.JAVA -> {
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//")) continue
                    for (m in JAVA_CLASS_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Java class in file", CompletionItemKind.CLASS))
                    }
                    for (m in JAVA_VAR_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Java variable in file", CompletionItemKind.VARIABLE))
                    }
                    for (m in JAVA_METHOD_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        if (name !in JAVA_CONTROL_KEYWORDS) {
                            items.add(CodeCompletionItem("$name(${m.groupValues[2]})", "$name($1)", "Java method in file", CompletionItemKind.FUNCTION))
                        }
                    }
                }
            }
            Language.DART -> {
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//")) continue
                    for (m in DART_CLASS_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Dart class in file", CompletionItemKind.CLASS))
                    }
                    for (m in DART_VAR_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Dart variable/field in file", CompletionItemKind.VARIABLE))
                    }
                    for (m in DART_FN_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        val params = m.groupValues[2]
                        items.add(CodeCompletionItem("$name($params)", "$name($1)", "Dart function in file", CompletionItemKind.FUNCTION))
                    }
                }
            }
            Language.RUST -> {
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//")) continue
                    for (m in RUST_LET_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Rust binding in scope", CompletionItemKind.VARIABLE))
                    }
                    for (m in RUST_FN_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        val params = m.groupValues[2]
                        items.add(CodeCompletionItem("fn $name($params)", "$name($1)", "Rust function in file", CompletionItemKind.FUNCTION))
                    }
                    for (m in RUST_TYPE_REGEX.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Rust type/module in file", CompletionItemKind.CLASS))
                    }
                }
            }
            Language.XML -> {
                for (line in lines) {
                    for (m in XML_ID_REGEX.findAll(line)) {
                        val id = m.groupValues[1]
                        items.add(CodeCompletionItem("@+id/$id", "@id/$id", "View ID in file", CompletionItemKind.RESOURCE))
                    }
                    for (m in XML_STRING_REGEX.findAll(line)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem("@string/$name", "@string/$name", "String resource", CompletionItemKind.RESOURCE))
                    }
                    for (m in XML_COLOR_REGEX.findAll(line)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem("@color/$name", "@color/$name", "Color resource", CompletionItemKind.RESOURCE))
                    }
                }
            }
            else -> {}
        }

        return items.distinctBy { it.label }
    }

    /**
     * Given the current source code, cursor position and language, returns VSCode-style ranked suggestions.
     */
    fun getSuggestions(
        code: String,
        cursorIndex: Int,
        language: Language
    ): List<CodeCompletionItem> = getSuggestions(code, cursorIndex, language, emptyList())

    /**
     * Cross-file overload that merges active-file symbols, workspace-indexed symbols, and language builtins.
     * Within each match bucket: local symbols (0) > workspace symbols (1) > builtins (2).
     */
    fun getSuggestions(
        code: String,
        cursorIndex: Int,
        language: Language,
        workspaceSymbols: List<CodeCompletionItem>
    ): List<CodeCompletionItem> {
        val safeCursor = cursorIndex.coerceIn(0, code.length)
        val textBeforeCursor = code.take(safeCursor)
        val (_, rawPrefix) = computePrefixRange(textBeforeCursor, language)
        val currentPrefix = rawPrefix.lowercase()

        val builtins = when (language) {
            Language.KOTLIN -> KOTLIN_BUILTINS
            Language.JAVA -> JAVA_BUILTINS
            Language.DART -> DART_BUILTINS
            Language.RUST -> RUST_BUILTINS
            Language.XML -> XML_BUILTINS
            Language.GRADLE, Language.GRADLE_KTS -> GRADLE_BUILTINS
            Language.JSON -> JSON_BUILTINS
            else -> emptyList()
        }

        val localSymbols = extractDocumentSymbols(code, language)
        val localLabels = localSymbols.mapTo(HashSet()) { it.label }
        val workspaceLabels = workspaceSymbols.mapTo(HashSet()) { it.label }
        val allAvailable = (localSymbols + workspaceSymbols + builtins).distinctBy { it.label }

        if (currentPrefix.isEmpty()) {
            return allAvailable.take(10)
        }

        // Rank like VSCode IntelliSense:
        // 0 = exact prefix match on label
        // 1 = exact prefix match on insertText (e.g., typing "println" matches "fn println")
        // 2 = contains match in label
        // 3 = contains match in insertText
        // Within each bucket: local symbols > workspace symbols > builtins, then shorter labels.
        return allAvailable.mapNotNull { item ->
            val labelLower = item.label.lowercase()
            val insertLower = item.insertText.lowercase()
            val rank = when {
                labelLower.startsWith(currentPrefix) -> 0
                insertLower.startsWith(currentPrefix) -> 1
                labelLower.contains(currentPrefix) -> 2
                insertLower.contains(currentPrefix) -> 3
                else -> return@mapNotNull null
            }
            val sourcePenalty = when (item.label) {
                in localLabels -> 0
                in workspaceLabels -> 1
                else -> 2
            }
            Triple(item, rank * 10 + sourcePenalty, item.label.length)
        }.sortedWith(compareBy({ it.second }, { it.third }))
            .map { it.first }
            .take(12)
    }
}
