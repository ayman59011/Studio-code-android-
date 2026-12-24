package com.omnidroid.ide.editor

import com.omnidroid.ide.model.Language

enum class CompletionItemKind(val label: String) {
    KEYWORD("keyword"),
    CLASS("class"),
    FUNCTION("function"),
    VARIABLE("variable"),
    PROPERTY("property"),
    SNIPPET("snippet"),
    RESOURCE("resource")
}

data class CodeCompletionItem(
    val label: String,
    val insertText: String,
    val detail: String,
    val kind: CompletionItemKind,
    val documentation: String = ""
)

object CodeCompletionEngine {

    // Common standard library classes and methods for Kotlin
    private val KOTLIN_BUILTINS = listOf(
        CodeCompletionItem("println(message)", "println($1)", "Unit - Print line to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("print(message)", "print($1)", "Unit - Print to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("remember { mutableStateOf() }", "remember { mutableStateOf($1) }", "Compose State holder", CompletionItemKind.SNIPPET),
        CodeCompletionItem("rememberCoroutineScope()", "rememberCoroutineScope()", "CoroutineScope for Compose", CompletionItemKind.FUNCTION),
        CodeCompletionItem("LaunchedEffect(key) { }", "LaunchedEffect($1) {\n    $2\n}", "Compose Coroutine side-effect", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Column(modifier = ...) { }", "Column(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Column Layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Row(modifier = ...) { }", "Row(modifier = Modifier.fillMaxWidth()) {\n    $1\n}", "M3 Row Layout", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Box(modifier = ...) { }", "Box(modifier = Modifier.fillMaxSize()) {\n    $1\n}", "M3 Box Layout", CompletionItemKind.SNIPPET),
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
        CodeCompletionItem("collectAsState()", "collectAsState()", "Compose StateFlow collector", CompletionItemKind.FUNCTION)
    )

    private val JAVA_BUILTINS = listOf(
        CodeCompletionItem("System.out.println()", "System.out.println($1);", "void - Standard stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("System.out.print()", "System.out.print($1);", "void - Standard stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.d(TAG, message)", "Log.d(TAG, \"$1\");", "Android Logger (Debug)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Log.e(TAG, message)", "Log.e(TAG, \"$1\");", "Android Logger (Error)", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()", "Toast.makeText(this, \"$1\", Toast.LENGTH_SHORT).show();", "Android Toast", CompletionItemKind.SNIPPET),
        CodeCompletionItem("findViewById(R.id.name)", "findViewById(R.id.$1);", "View lookup", CompletionItemKind.FUNCTION),
        CodeCompletionItem("setContentView(R.layout.activity_main)", "setContentView(R.layout.$1);", "Activity Layout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Intent intent = new Intent(this, Target.class)", "Intent intent = new Intent(this, $1.class);\nstartActivity(intent);", "Start Activity Intent", CompletionItemKind.SNIPPET),
        CodeCompletionItem("public static void main(String[] args)", "public static void main(String[] args) {\n    $1\n}", "Main entry point", CompletionItemKind.SNIPPET),
        CodeCompletionItem("new ArrayList<>()", "new ArrayList<>()", "List instantiation", CompletionItemKind.CLASS),
        CodeCompletionItem("new HashMap<>()", "new HashMap<>()", "Map instantiation", CompletionItemKind.CLASS)
    )

    private val XML_BUILTINS = listOf(
        CodeCompletionItem("android:layout_width=\"match_parent\"", "android:layout_width=\"match_parent\"", "Layout width", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:layout_height=\"wrap_content\"", "android:layout_height=\"wrap_content\"", "Layout height", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:id=\"@+id/name\"", "android:id=\"@+id/$1\"", "View resource ID", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:text=\"@string/app_name\"", "android:text=\"@string/$1\"", "String resource reference", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:padding=\"16dp\"", "android:padding=\"16dp\"", "Padding attribute", CompletionItemKind.PROPERTY),
        CodeCompletionItem("android:orientation=\"vertical\"", "android:orientation=\"vertical\"", "Linear orientation", CompletionItemKind.PROPERTY),
        CodeCompletionItem("<TextView ... />", "<TextView\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$1\" />", "TextView element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<Button ... />", "<Button\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:text=\"$1\" />", "Button element", CompletionItemKind.SNIPPET),
        CodeCompletionItem("<ImageView ... />", "<ImageView\n    android:layout_width=\"wrap_content\"\n    android:layout_height=\"wrap_content\"\n    android:src=\"@drawable/$1\" />", "ImageView element", CompletionItemKind.SNIPPET)
    )

    private val RUST_BUILTINS = listOf(
        CodeCompletionItem("println!(fmt, ...)", "println!(\"{}\", $1);", "Macro - Print formatted line to stdout", CompletionItemKind.FUNCTION),
        CodeCompletionItem("eprintln!(fmt, ...)", "eprintln!(\"{}\", $1);", "Macro - Print formatted line to stderr", CompletionItemKind.FUNCTION),
        CodeCompletionItem("format!(fmt, ...)", "format!(\"{}\", $1)", "Macro - Allocate formatted String", CompletionItemKind.FUNCTION),
        CodeCompletionItem("vec![...]", "vec![$1]", "Macro - Construct Vec<T>", CompletionItemKind.SNIPPET),
        CodeCompletionItem("fn name() { }", "fn $1() {\n    $2\n}", "Rust function declaration", CompletionItemKind.SNIPPET),
        CodeCompletionItem("pub fn name() -> T", "pub fn $1() -> $2 {\n    $3\n}", "Public Rust function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("struct Name { }", "pub struct $1 {\n    $2\n}", "Rust struct definition", CompletionItemKind.CLASS),
        CodeCompletionItem("enum Name { }", "pub enum $1 {\n    VariantA,\n    VariantB,\n}", "Rust enum definition", CompletionItemKind.CLASS),
        CodeCompletionItem("impl Name { }", "impl $1 {\n    pub fn new() -> Self {\n        Self { $2 }\n    }\n}", "Implementation block", CompletionItemKind.SNIPPET),
        CodeCompletionItem("trait Name { }", "pub trait $1 {\n    fn execute(&self);\n}", "Rust trait definition", CompletionItemKind.CLASS),
        CodeCompletionItem("match expr { }", "match $1 {\n    Some(v) => v,\n    None => return,\n}", "Pattern matching expression", CompletionItemKind.SNIPPET),
        CodeCompletionItem("Result<T, E>", "Result<$1, Box<dyn std::error::Error>>", "Fallible return Result type", CompletionItemKind.CLASS),
        CodeCompletionItem("Option<T>", "Option<$1>", "Nullable Option type", CompletionItemKind.CLASS),
        CodeCompletionItem("String::from(\"\")", "String::from(\"$1\")", "Heap-allocated UTF-8 String", CompletionItemKind.FUNCTION),
        CodeCompletionItem("Vec::new()", "Vec::new()", "Empty growable array", CompletionItemKind.FUNCTION),
        CodeCompletionItem("HashMap::new()", "std::collections::HashMap::new()", "Hash map collection", CompletionItemKind.FUNCTION),
        CodeCompletionItem("#[derive(Debug, Clone)]", "#[derive(Debug, Clone, PartialEq)]", "Standard Rust derive attributes", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[derive(Serialize, Deserialize)]", "#[derive(Debug, serde::Serialize, serde::Deserialize)]", "Serde JSON derive attributes", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[no_mangle] pub extern \"C\" fn", "#[no_mangle]\npub extern \"C\" fn Java_$1(env: jni::JNIEnv) {\n    $2\n}", "Android JNI exported native function", CompletionItemKind.SNIPPET),
        CodeCompletionItem("#[cfg(test)] mod tests", "#[cfg(test)]\nmod tests {\n    use super::*;\n\n    #[test]\n    fn it_works() {\n        assert_eq!(2 + 2, 4);\n    }\n}", "Rust unit test module", CompletionItemKind.SNIPPET)
    )

    /**
     * Extracts declared symbols (functions, classes, variables) from the current document.
     */
    fun extractDocumentSymbols(code: String, language: Language): List<CodeCompletionItem> {
        val items = mutableListOf<CodeCompletionItem>()
        val lines = code.lines()

        when (language) {
            Language.KOTLIN -> {
                // val/var name
                val valRegex = Regex("(?:val|var)\\s+([A-Za-z0-9_]+)")
                // fun name(
                val funRegex = Regex("fun\\s+([A-Za-z0-9_]+)\\s*\\(([^)]*)\\)")
                // class/interface/object Name
                val classRegex = Regex("(?:class|interface|object|enum class)\\s+([A-Za-z0-9_]+)")

                for (line in lines) {
                    val trimmed = line.trim()
                    valMatch@ for (m in valRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "local variable / property", CompletionItemKind.VARIABLE))
                    }
                    for (m in funRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        val params = m.groupValues[2]
                        items.add(CodeCompletionItem("$name($params)", "$name()", "function declared in file", CompletionItemKind.FUNCTION))
                    }
                    for (m in classRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "class declared in file", CompletionItemKind.CLASS))
                    }
                }
            }
            Language.JAVA -> {
                val methodRegex = Regex("(?:public|private|protected|static|final|void|int|String|boolean)\\s+([A-Za-z0-9_]+)\\s*\\(([^)]*)\\)")
                val varRegex = Regex("(?:int|String|boolean|float|double|long|List|Map|Set|[A-Z][A-Za-z0-9_]*)\\s+([A-Za-z0-9_]+)\\s*=")
                val classRegex = Regex("class\\s+([A-Za-z0-9_]+)")

                for (line in lines) {
                    val trimmed = line.trim()
                    for (m in classRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Java class in file", CompletionItemKind.CLASS))
                    }
                    for (m in varRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Java variable in file", CompletionItemKind.VARIABLE))
                    }
                    for (m in methodRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        if (name !in listOf("if", "for", "while", "switch", "catch")) {
                            items.add(CodeCompletionItem(name, "$name()", "Java method in file", CompletionItemKind.FUNCTION))
                        }
                    }
                }
            }
            Language.RUST -> {
                val letRegex = Regex("""let\s+(?:mut\s+)?([A-Za-z_][A-Za-z0-9_]*)""")
                val fnRegex = Regex("""(?:pub(?:\s*\([^)]+\))?\s+)?(?:async\s+)?(?:unsafe\s+)?fn\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?:<[^>]*>)?\s*\(([^)]*)\)""")
                val typeRegex = Regex("""(?:pub(?:\s*\([^)]+\))?\s+)?(?:struct|enum|trait|mod|type)\s+([A-Za-z_][A-Za-z0-9_]*)""")
                for (line in lines) {
                    val trimmed = line.trim()
                    for (m in letRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Rust binding in scope", CompletionItemKind.VARIABLE))
                    }
                    for (m in fnRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        val params = m.groupValues[2]
                        items.add(CodeCompletionItem("fn $name($params)", "$name()", "Rust function in file", CompletionItemKind.FUNCTION))
                    }
                    for (m in typeRegex.findAll(trimmed)) {
                        val name = m.groupValues[1]
                        items.add(CodeCompletionItem(name, name, "Rust type/module in file", CompletionItemKind.CLASS))
                    }
                }
            }
            else -> {}
        }

        return items.distinctBy { it.label }
    }

    /**
     * Given the current source code, cursor position and language, returns context-aware suggestions.
     */
    fun getSuggestions(
        code: String,
        cursorIndex: Int,
        language: Language
    ): List<CodeCompletionItem> {
        val safeCursor = cursorIndex.coerceIn(0, code.length)
        val textBeforeCursor = code.take(safeCursor)

        // Find the current typing word
        val lastWordMatch = Regex("([A-Za-z0-9_]+)$").find(textBeforeCursor)
        val currentPrefix = lastWordMatch?.groupValues?.get(1)?.lowercase() ?: ""

        val builtins = when (language) {
            Language.KOTLIN -> KOTLIN_BUILTINS
            Language.JAVA -> JAVA_BUILTINS
            Language.RUST -> RUST_BUILTINS
            Language.XML -> XML_BUILTINS
            Language.GRADLE, Language.GRADLE_KTS -> KOTLIN_BUILTINS
            else -> emptyList()
        }

        val localSymbols = extractDocumentSymbols(code, language)
        val allAvailable = (localSymbols + builtins).distinctBy { it.label }

        if (currentPrefix.isEmpty()) {
            // Return top 8 most useful context items
            return allAvailable.take(8)
        }

        return allAvailable.filter { item ->
            item.label.lowercase().contains(currentPrefix) || item.insertText.lowercase().contains(currentPrefix)
        }.sortedBy { item ->
            // Prioritize items that start with the prefix
            if (item.label.lowercase().startsWith(currentPrefix)) 0 else 1
        }.take(10)
    }
}
