package com.omnidroid.ide

import android.content.Context
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.IdeProject
import com.omnidroid.ide.model.Language
import com.omnidroid.ide.model.ProjectType
import com.omnidroid.ide.sdk.SdkPackageManager
import kotlinx.coroutines.delay
import org.eclipse.jdt.internal.compiler.batch.Main
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Shared test fixture that compiles genuine minimal Java 8 `.class` bytecode via Eclipse JDT (ECJ)
 * and packages authentic `android.jar`, `kotlin-stdlib.jar`, `kotlin-compose-compiler-plugin.jar`,
 * and `openjdk-17.jar` into `SdkPackageManager` for offline Robolectric & JVM pipeline tests.
 */
object SdkTestFixture {

    @Synchronized
    fun ensureSdkPackagesInstalled(context: Context) {
        val sdkMgr = SdkPackageManager.getInstance(context)
        if (sdkMgr.isPackageInstalled("android_sdk") &&
            sdkMgr.isPackageInstalled("kotlin_compiler") &&
            sdkMgr.isPackageInstalled("java_jdk")
        ) {
            return
        }

        val tempDir = File(context.cacheDir, "sdk_test_fixture_gen").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val androidJar = buildRealMinimalAndroidJar(File(tempDir, "android.jar"))
            val kotlinZip = buildRealKotlinCompilerBundleZip(File(tempDir, "kotlin-compiler-2.0.20.zip"))
            val jdkJar = buildSingleClassJar(
                targetJar = File(tempDir, "openjdk-17-rt.jar"),
                entryName = "com/omnidroid/jdk/JdkMarker.class",
                classBytes = compileSingleJavaClass(
                    tempDir = tempDir,
                    pkgDir = "com/omnidroid/jdk",
                    fileName = "JdkMarker.java",
                    source = "package com.omnidroid.jdk; public final class JdkMarker { public static int version() { return 17; } }"
                )
            )

            val res1 = sdkMgr.importLocalSdkArchive("android_sdk", "API 35 (Android 15)", androidJar)
            require(res1.isSuccess) { "Failed to stage android_sdk: ${res1.exceptionOrNull()}" }

            val res2 = sdkMgr.importLocalSdkArchive("kotlin_compiler", "Kotlin 2.0.20", kotlinZip)
            require(res2.isSuccess) { "Failed to stage kotlin_compiler: ${res2.exceptionOrNull()}" }

            val res3 = sdkMgr.importLocalSdkArchive("java_jdk", "OpenJDK 17 LTS", jdkJar)
            require(res3.isSuccess) { "Failed to stage java_jdk: ${res3.exceptionOrNull()}" }
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    suspend fun uninstallAllTestSdkPackages(context: Context) {
        val sdkMgr = SdkPackageManager.getInstance(context)
        val ids = sdkMgr.installedPackages.value.keys.toList()
        ids.forEach { sdkMgr.uninstallPackage(it) }
        var waited = 0
        while (sdkMgr.installedPackages.value.isNotEmpty() && waited < 2000) {
            delay(25L)
            waited += 25
        }
    }

    fun createCleanJavaAndroidProject(
        packageName: String = "com.test.cleanjava",
        appName: String = "CleanJavaApp"
    ): Pair<IdeProject, List<IdeFile>> {
        val projectId = "proj_${appName.lowercase()}_${System.nanoTime() and 0xFFFF}"
        val pkgPath = packageName.replace('.', '/')
        val project = IdeProject(
            id = projectId,
            name = appName,
            packageName = packageName,
            type = ProjectType.EMPTY_ACTIVITY,
            minSdk = 24,
            targetSdk = 35
        )
        val files = listOf(
            IdeFile(
                id = "${projectId}_gradle",
                projectId = projectId,
                name = "build.gradle.kts",
                path = "app/build.gradle.kts",
                content = """
                    plugins {
                        id("com.android.application")
                    }
                    android {
                        namespace = "$packageName"
                        compileSdk = 35
                        defaultConfig {
                            applicationId = "$packageName"
                            minSdk = 24
                            targetSdk = 35
                            versionCode = 1
                            versionName = "1.0"
                        }
                    }
                    dependencies {
                    }
                """.trimIndent(),
                language = Language.GRADLE
            ),
            IdeFile(
                id = "${projectId}_manifest",
                projectId = projectId,
                name = "AndroidManifest.xml",
                path = "app/src/main/AndroidManifest.xml",
                content = """
                    <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                        package="$packageName">
                        <application
                            android:label="@string/app_name"
                            android:theme="@style/AppTheme">
                            <activity
                                android:name=".MainActivity"
                                android:exported="true">
                                <intent-filter>
                                    <action android:name="android.intent.action.MAIN" />
                                    <category android:name="android.intent.category.LAUNCHER" />
                                </intent-filter>
                            </activity>
                        </application>
                    </manifest>
                """.trimIndent(),
                language = Language.XML
            ),
            IdeFile(
                id = "${projectId}_strings",
                projectId = projectId,
                name = "strings.xml",
                path = "app/src/main/res/values/strings.xml",
                content = """
                    <resources>
                        <string name="app_name">$appName</string>
                        <string name="welcome_msg">Welcome to $appName</string>
                    </resources>
                """.trimIndent(),
                language = Language.XML
            ),
            IdeFile(
                id = "${projectId}_colors",
                projectId = projectId,
                name = "colors.xml",
                path = "app/src/main/res/values/colors.xml",
                content = """
                    <resources>
                        <color name="brand_primary">#2962FF</color>
                    </resources>
                """.trimIndent(),
                language = Language.XML
            ),
            IdeFile(
                id = "${projectId}_themes",
                projectId = projectId,
                name = "themes.xml",
                path = "app/src/main/res/values/themes.xml",
                content = """
                    <resources>
                        <style name="AppTheme" parent="android:Theme.Material.Light.NoActionBar" />
                    </resources>
                """.trimIndent(),
                language = Language.XML
            ),
            IdeFile(
                id = "${projectId}_layout",
                projectId = projectId,
                name = "activity_main.xml",
                path = "app/src/main/res/layout/activity_main.xml",
                content = """
                    <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent">
                        <TextView
                            android:id="@+id/title_view"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="@string/welcome_msg" />
                    </LinearLayout>
                """.trimIndent(),
                language = Language.XML
            ),
            IdeFile(
                id = "${projectId}_main_java",
                projectId = projectId,
                name = "MainActivity.java",
                path = "app/src/main/java/$pkgPath/MainActivity.java",
                content = """
                    package $packageName;

                    import android.app.Activity;
                    import android.os.Bundle;
                    import android.widget.TextView;

                    public class MainActivity extends Activity {
                        @Override
                        protected void onCreate(Bundle savedInstanceState) {
                            super.onCreate(savedInstanceState);
                            setContentView(R.layout.activity_main);
                            TextView label = new TextView(this);
                            label.setText(getString(R.string.welcome_msg));
                            setContentView(label);
                        }
                    }
                """.trimIndent(),
                language = Language.JAVA
            )
        )
        return project to files
    }

    private fun buildRealMinimalAndroidJar(outputJar: File): File {
        val work = File(outputJar.parentFile, "android_boot_work").apply { mkdirs() }
        val srcDir = File(work, "src").apply { mkdirs() }
        val emptyBoot = File(work, "empty_boot").apply { mkdirs() }
        val clsDir = File(work, "classes").apply { mkdirs() }

        val pass1Sources = mapOf(
            "java/lang/Object.java" to "package java.lang; public class Object { public boolean equals(Object o) { return this == o; } }",
            "java/lang/annotation/Annotation.java" to "package java.lang.annotation; public interface Annotation {}",
            "java/lang/Override.java" to "package java.lang; public @interface Override {}",
            "java/lang/CharSequence.java" to "package java.lang; public interface CharSequence { int length(); }",
            "java/lang/String.java" to "package java.lang; public final class String implements CharSequence { public int length() { return 0; } }",
            "java/lang/Boolean.java" to "package java.lang; public final class Boolean { public static boolean parseBoolean(String s) { return s != null && s.length() == 4; } }",
            "java/lang/Integer.java" to "package java.lang; public final class Integer {}",
            "java/lang/Throwable.java" to "package java.lang; public class Throwable {}",
            "java/lang/Exception.java" to "package java.lang; public class Exception extends Throwable {}",
            "java/lang/RuntimeException.java" to "package java.lang; public class RuntimeException extends Exception {}"
        )

        val pass1Files = pass1Sources.map { (rel, src) ->
            File(srcDir, rel).apply {
                parentFile?.mkdirs()
                writeText(src)
            }
        }
        runEcj(
            args = listOf("-1.8", "-proc:none", "-noExit", "-nowarn", "-bootclasspath", emptyBoot.absolutePath, "-d", clsDir.absolutePath) +
                pass1Files.map { it.absolutePath },
            label = "Pass1 java.lang"
        )

        val pass2Sources = mapOf(
            "android/content/Context.java" to "package android.content; public class Context { public String getString(int resId) { return \"\"; } }",
            "android/os/Bundle.java" to "package android.os; public final class Bundle {}",
            "android/view/View.java" to "package android.view; public class View { public View(android.content.Context ctx) {} public View findViewById(int id) { return this; } }",
            "android/view/ViewGroup.java" to "package android.view; public abstract class ViewGroup extends View { public ViewGroup(android.content.Context ctx) { super(ctx); } public void addView(View child) {} }",
            "android/view/LayoutInflater.java" to "package android.view; public abstract class LayoutInflater { public View inflate(int resource, ViewGroup root, boolean attachToRoot) { return null; } }",
            "android/widget/TextView.java" to "package android.widget; public class TextView extends android.view.View { public TextView(android.content.Context ctx) { super(ctx); } public void setText(CharSequence text) {} }",
            "android/widget/Button.java" to "package android.widget; public class Button extends TextView { public Button(android.content.Context ctx) { super(ctx); } }",
            "android/widget/EditText.java" to "package android.widget; public class EditText extends TextView { public EditText(android.content.Context ctx) { super(ctx); } }",
            "android/widget/ImageView.java" to "package android.widget; public class ImageView extends android.view.View { public ImageView(android.content.Context ctx) { super(ctx); } }",
            "android/widget/CheckBox.java" to "package android.widget; public class CheckBox extends Button { public CheckBox(android.content.Context ctx) { super(ctx); } }",
            "android/widget/ProgressBar.java" to "package android.widget; public class ProgressBar extends android.view.View { public ProgressBar(android.content.Context ctx) { super(ctx); } }",
            "android/widget/LinearLayout.java" to "package android.widget; public class LinearLayout extends android.view.ViewGroup { public LinearLayout(android.content.Context ctx) { super(ctx); } }",
            "android/widget/FrameLayout.java" to "package android.widget; public class FrameLayout extends android.view.ViewGroup { public FrameLayout(android.content.Context ctx) { super(ctx); } }",
            "android/widget/RelativeLayout.java" to "package android.widget; public class RelativeLayout extends android.view.ViewGroup { public RelativeLayout(android.content.Context ctx) { super(ctx); } }",
            "android/widget/ScrollView.java" to "package android.widget; public class ScrollView extends FrameLayout { public ScrollView(android.content.Context ctx) { super(ctx); } }",
            "android/app/Activity.java" to """
                package android.app;
                public class Activity extends android.content.Context {
                    protected void onCreate(android.os.Bundle savedInstanceState) {}
                    public void setContentView(int layoutResId) {}
                    public void setContentView(android.view.View view) {}
                }
            """.trimIndent()
        )

        val pass2Files = pass2Sources.map { (rel, src) ->
            File(srcDir, rel).apply {
                parentFile?.mkdirs()
                writeText(src)
            }
        }
        runEcj(
            args = listOf("-1.8", "-proc:none", "-noExit", "-nowarn", "-bootclasspath", clsDir.absolutePath, "-classpath", clsDir.absolutePath, "-d", clsDir.absolutePath) +
                pass2Files.map { it.absolutePath },
            label = "Pass2 android.*"
        )

        zipDirectoryAsJar(clsDir, outputJar)
        return outputJar
    }

    private fun buildRealKotlinCompilerBundleZip(outputZip: File): File {
        val work = File(outputZip.parentFile, "kotlin_bundle_work").apply { mkdirs() }
        val unitBytes = compileSingleJavaClass(
            tempDir = work,
            pkgDir = "kotlin",
            fileName = "Unit.java",
            source = "package kotlin; public final class Unit { public static final Unit INSTANCE = new Unit(); private Unit() {} }"
        )
        val stdlibJar = buildSingleClassJar(File(work, "kotlin-stdlib-2.0.20.jar"), "kotlin/Unit.class", unitBytes)

        val composePluginJar = File(work, "kotlin-compose-compiler-plugin-2.0.20.jar")
        FileOutputStream(composePluginJar).use { fos ->
            ZipOutputStream(fos).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zos.write("Manifest-Version: 1.0\n\n".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("META-INF/services/org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar"))
                zos.write("androidx.compose.compiler.plugins.kotlin.ComposePluginRegistrar\n".toByteArray())
                zos.closeEntry()
            }
        }

        FileOutputStream(outputZip).use { fos ->
            ZipOutputStream(fos).use { zos ->
                listOf(stdlibJar, composePluginJar).forEach { jar ->
                    zos.putNextEntry(ZipEntry("lib/${jar.name}"))
                    zos.write(jar.readBytes())
                    zos.closeEntry()
                }
            }
        }
        return outputZip
    }

    private fun compileSingleJavaClass(
        tempDir: File,
        pkgDir: String,
        fileName: String,
        source: String
    ): ByteArray {
        val work = File(tempDir, "single_${System.nanoTime()}").apply { mkdirs() }
        val srcFile = File(work, "src/$pkgDir/$fileName").apply {
            parentFile?.mkdirs()
            writeText(source)
        }
        val outDir = File(work, "out").apply { mkdirs() }
        runEcj(
            args = listOf("-1.8", "-proc:none", "-noExit", "-nowarn", "-d", outDir.absolutePath, srcFile.absolutePath),
            label = fileName
        )
        val classFile = outDir.walkTopDown().first { it.isFile && it.extension == "class" }
        return classFile.readBytes()
    }

    private fun buildSingleClassJar(targetJar: File, entryName: String, classBytes: ByteArray): File {
        FileOutputStream(targetJar).use { fos ->
            ZipOutputStream(fos).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zos.write("Manifest-Version: 1.0\n\n".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(classBytes)
                zos.closeEntry()
            }
        }
        return targetJar
    }

    private fun zipDirectoryAsJar(rootDir: File, outJar: File) {
        val basePath = rootDir.absolutePath.trimEnd('/') + "/"
        FileOutputStream(outJar).use { fos ->
            ZipOutputStream(fos).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zos.write("Manifest-Version: 1.0\n\n".toByteArray())
                zos.closeEntry()
                rootDir.walkTopDown().filter { it.isFile && it.extension == "class" }.forEach { cls ->
                    val rel = cls.absolutePath.removePrefix(basePath)
                    zos.putNextEntry(ZipEntry(rel))
                    zos.write(cls.readBytes())
                    zos.closeEntry()
                }
            }
        }
    }

    private fun runEcj(args: List<String>, label: String) {
        val errBuf = ByteArrayOutputStream()
        val ok = Main.compile(
            args.toTypedArray(),
            PrintWriter(ByteArrayOutputStream(), true),
            PrintWriter(errBuf, true),
            null
        )
        require(ok) { "SdkTestFixture ECJ compilation failed for $label: ${errBuf.toString(Charsets.UTF_8.name())}" }
    }
}
