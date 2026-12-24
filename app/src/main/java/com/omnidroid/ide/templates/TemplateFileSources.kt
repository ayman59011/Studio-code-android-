package com.omnidroid.ide.templates

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language

object TemplateFileSources {

    fun getSources(
        projectId: String,
        templateId: String,
        isKotlin: Boolean,
        packageName: String,
        appName: String
    ): List<IdeFile> {
        val packagePath = "app/src/main/java/" + packageName.replace('.', '/')

        return when (templateId) {
            "admob" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_admob_consent",
                        projectId = projectId,
                        name = "GoogleMobileAdsConsentManager.kt",
                        path = "$packagePath/GoogleMobileAdsConsentManager.kt",
                        content = """
package $packageName

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences

class GoogleMobileAdsConsentManager(private val context: Context) {

    interface OnConsentGatheringCompleteListener {
        fun consentGatheringComplete(statusMessage: String)
    }

    fun canRequestAds(): Boolean {
        val prefs: SharedPreferences = context.getSharedPreferences("ad_consent", Context.MODE_PRIVATE)
        return prefs.getBoolean("ads_allowed", true)
    }

    fun gatherConsent(activity: Activity, listener: OnConsentGatheringCompleteListener) {
        val prefs: SharedPreferences = activity.getSharedPreferences("ad_consent", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("ads_allowed", true).apply()
        listener.consentGatheringComplete("Consent Verified • Test Ads Ready")
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    ),
                    IdeFile(
                        id = "${projectId}_main_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var impressions: Int = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvConsent = findViewById<TextView>(R.id.tvConsentStatus)
        val btnRefresh = findViewById<Button>(R.id.btnRefreshAd)
        val adLabel = findViewById<TextView>(R.id.adBannerLabel)

        val consentManager: GoogleMobileAdsConsentManager = GoogleMobileAdsConsentManager(this)
        consentManager.gatherConsent(this) { statusMessage ->
            tvConsent.text = statusMessage
        }

        btnRefresh.setOnClickListener {
            impressions++
            adLabel.text = "TEST BANNER (320x50) • IMPRESSION #" + impressions
            Toast.makeText(this, "Ad banner refreshed (#" + impressions + ")", Toast.LENGTH_SHORT).show()
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_admob_consent_java",
                        projectId = projectId,
                        name = "GoogleMobileAdsConsentManager.java",
                        path = "$packagePath/GoogleMobileAdsConsentManager.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

public class GoogleMobileAdsConsentManager {

    private final Context context;

    public interface OnConsentGatheringCompleteListener {
        void consentGatheringComplete(String statusMessage);
    }

    public GoogleMobileAdsConsentManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean canRequestAds() {
        SharedPreferences prefs = context.getSharedPreferences("ad_consent", Context.MODE_PRIVATE);
        return prefs.getBoolean("ads_allowed", true);
    }

    public void gatherConsent(Activity activity, OnConsentGatheringCompleteListener listener) {
        SharedPreferences prefs = activity.getSharedPreferences("ad_consent", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("ads_allowed", true).apply();
        listener.consentGatheringComplete("Consent Verified • Test Ads Ready");
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    ),
                    IdeFile(
                        id = "${projectId}_main_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private int impressions = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView tvConsent = findViewById(R.id.tvConsentStatus);
        Button btnRefresh = findViewById(R.id.btnRefreshAd);
        TextView adLabel = findViewById(R.id.adBannerLabel);

        GoogleMobileAdsConsentManager consentManager = new GoogleMobileAdsConsentManager(this);
        consentManager.gatherConsent(this, statusMessage -> tvConsent.setText(statusMessage));

        btnRefresh.setOnClickListener(v -> {
            impressions++;
            adLabel.setText("TEST BANNER (320x50) • IMPRESSION #" + impressions);
            Toast.makeText(MainActivity.this, "Ad banner refreshed (#" + impressions + ")", Toast.LENGTH_SHORT).show();
        });
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "game" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_android_launcher",
                        projectId = projectId,
                        name = "AndroidLauncher.kt",
                        path = "$packagePath/AndroidLauncher.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle

class AndroidLauncher : Activity() {

    private lateinit var gameView: GameSuperClass

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GameSuperClass(this)
        setContentView(gameView)
    }

    override fun onResume() {
        super.onResume()
        gameView.resume()
    }

    override fun onPause() {
        super.onPause()
        gameView.pause()
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    ),
                    IdeFile(
                        id = "${projectId}_game_super",
                        projectId = projectId,
                        name = "GameSuperClass.kt",
                        path = "$packagePath/GameSuperClass.kt",
                        content = """
package $packageName

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.SurfaceView

class GameSuperClass(context: Context) : SurfaceView(context), Runnable {

    private var gameThread: Thread? = null
    @Volatile private var isPlaying: Boolean = false
    private val playerPaint: Paint = Paint()
    private val starPaint: Paint = Paint()
    private val hudPaint: Paint = Paint()

    private var playerX: Float = 260f
    private var playerY: Float = 360f
    private var starX: Float = 620f
    private var starY: Float = 260f
    private var starVx: Float = 5.5f
    private var starVy: Float = 4.2f
    private var score: Int = 0

    init {
        playerPaint.color = Color.parseColor("#FF38BDF8")
        playerPaint.isAntiAlias = true
        starPaint.color = Color.parseColor("#FFFACC15")
        starPaint.isAntiAlias = true
        hudPaint.color = Color.WHITE
        hudPaint.textSize = 46f
        hudPaint.isAntiAlias = true
    }

    override fun run() {
        while (isPlaying) {
            update()
            drawFrame()
            try {
                Thread.sleep(16)
            } catch (_: InterruptedException) {}
        }
    }

    private fun update() {
        val w: Float = if (getWidth() > 200) getWidth().toFloat() else 1080f
        val h: Float = if (getHeight() > 200) getHeight().toFloat() else 720f
        starX += starVx
        starY += starVy
        if (starX < 60f || starX > w - 60f) {
            starVx = -starVx
        }
        if (starY < 130f || starY > h - 60f) {
            starVy = -starVy
        }
        val dx: Float = playerX - starX
        val dy: Float = playerY - starY
        if ((dx * dx + dy * dy) < 6400f) {
            score++
            starX = if (starX > w * 0.5f) 140f else w - 140f
            starY = if (starY > h * 0.5f) 180f else h - 140f
        }
    }

    private fun drawFrame() {
        if (!holder.surface.isValid) return
        val canvas: Canvas? = holder.lockCanvas()
        if (canvas == null) return
        try {
            canvas.drawColor(Color.rgb(15, 23, 42))
            canvas.drawCircle(starX, starY, 32f, starPaint)
            canvas.drawCircle(playerX, playerY, 46f, playerPaint)
            canvas.drawText("$appName • Score: " + score, 48f, 88f, hudPaint)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    fun resume() {
        isPlaying = true
        val t: Thread = Thread(this)
        gameThread = t
        t.start()
    }

    fun pause() {
        isPlaying = false
        try {
            if (gameThread != null) {
                gameThread?.join()
            }
        } catch (_: InterruptedException) {}
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_DOWN) {
            playerX = event.x
            playerY = event.y
        }
        return true
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_android_launcher_java",
                        projectId = projectId,
                        name = "AndroidLauncher.java",
                        path = "$packagePath/AndroidLauncher.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;

public class AndroidLauncher extends Activity {

    private GameSuperClass gameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        gameView = new GameSuperClass(this);
        setContentView(gameView);
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameView.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        gameView.pause();
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    ),
                    IdeFile(
                        id = "${projectId}_game_super_java",
                        projectId = projectId,
                        name = "GameSuperClass.java",
                        path = "$packagePath/GameSuperClass.java",
                        content = """
package $packageName;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.SurfaceView;

public class GameSuperClass extends SurfaceView implements Runnable {

    private Thread gameThread;
    private volatile boolean isPlaying;
    private final Paint playerPaint = new Paint();
    private final Paint starPaint = new Paint();
    private final Paint hudPaint = new Paint();
    private float playerX = 260f;
    private float playerY = 360f;
    private float starX = 620f;
    private float starY = 260f;
    private float starVx = 5.5f;
    private float starVy = 4.2f;
    private int score = 0;

    public GameSuperClass(Context context) {
        super(context);
        playerPaint.setColor(Color.parseColor("#FF38BDF8"));
        playerPaint.setAntiAlias(true);
        starPaint.setColor(Color.parseColor("#FFFACC15"));
        starPaint.setAntiAlias(true);
        hudPaint.setColor(Color.WHITE);
        hudPaint.setTextSize(46f);
        hudPaint.setAntiAlias(true);
    }

    @Override
    public void run() {
        while (isPlaying) {
            update();
            drawFrame();
            try {
                Thread.sleep(16);
            } catch (InterruptedException ignored) {}
        }
    }

    private void update() {
        float w = getWidth() > 200 ? (float) getWidth() : 1080f;
        float h = getHeight() > 200 ? (float) getHeight() : 720f;
        starX += starVx;
        starY += starVy;
        if (starX < 60f || starX > w - 60f) {
            starVx = -starVx;
        }
        if (starY < 130f || starY > h - 60f) {
            starVy = -starVy;
        }
        float dx = playerX - starX;
        float dy = playerY - starY;
        if ((dx * dx + dy * dy) < 6400f) {
            score++;
            starX = starX > w * 0.5f ? 140f : w - 140f;
            starY = starY > h * 0.5f ? 180f : h - 140f;
        }
    }

    private void drawFrame() {
        if (!getHolder().getSurface().isValid()) return;
        Canvas canvas = getHolder().lockCanvas();
        if (canvas == null) return;
        try {
            canvas.drawColor(Color.rgb(15, 23, 42));
            canvas.drawCircle(starX, starY, 32f, starPaint);
            canvas.drawCircle(playerX, playerY, 46f, playerPaint);
            canvas.drawText("$appName • Score: " + score, 48f, 88f, hudPaint);
        } finally {
            getHolder().unlockCanvasAndPost(canvas);
        }
    }

    public void resume() {
        isPlaying = true;
        gameThread = new Thread(this);
        gameThread.start();
    }

    public void pause() {
        isPlaying = false;
        try {
            if (gameThread != null) gameThread.join();
        } catch (InterruptedException ignored) {}
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_MOVE || event.getAction() == MotionEvent.ACTION_DOWN) {
            playerX = event.getX();
            playerY = event.getY();
        }
        return true;
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "library" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_library_kt",
                        projectId = projectId,
                        name = "Library.kt",
                        path = "$packagePath/Library.kt",
                        content = """
package $packageName

class Library {
    fun someLibraryMethod(): Boolean {
        return true
    }

    fun getVersion(): String {
        return "1.0.0"
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_library_java",
                        projectId = projectId,
                        name = "Library.java",
                        path = "$packagePath/Library.java",
                        content = """
package $packageName;

public class Library {
    public boolean someLibraryMethod() {
        return true;
    }

    public String getVersion() {
        return "1.0.0";
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "java_app" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_app_kt",
                        projectId = projectId,
                        name = "App.kt",
                        path = "$packagePath/App.kt",
                        content = """
package $packageName

class App {
    fun getGreeting(): String {
        return "Hello World from $appName!"
    }

    companion object {
        fun main(args: Array<String>) {
            val app: App = App()
            System.out.println(app.getGreeting())
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_app_java",
                        projectId = projectId,
                        name = "App.java",
                        path = "$packagePath/App.java",
                        content = """
package $packageName;

public class App {
    public String getGreeting() {
        return "Hello World from $appName!";
    }

    public static void main(String[] args) {
        System.out.println(new App().getGreeting());
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "java_lib" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_java_lib_kt",
                        projectId = projectId,
                        name = "Library.kt",
                        path = "$packagePath/Library.kt",
                        content = """
package $packageName

class Library {
    fun someLibraryMethod(): Boolean {
        return true
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_java_lib_java",
                        projectId = projectId,
                        name = "Library.java",
                        path = "$packagePath/Library.java",
                        content = """
package $packageName;

public class Library {
    public boolean someLibraryMethod() {
        return true;
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "compose" -> listOf(
                IdeFile(
                    id = "${projectId}_main_compose",
                    projectId = projectId,
                    name = "MainActivity.kt",
                    path = "$packagePath/MainActivity.kt",
                    content = """
package $packageName

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var count: Int = 0
    private lateinit var counterView: TextView
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll: ScrollView = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#FFF5F7FB"))
        scroll.setFillViewport(true)

        val root: LinearLayout = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        val headerBg: GradientDrawable = GradientDrawable()
        headerBg.setColor(Color.parseColor("#FF7E22CE"))
        headerBg.cornerRadius = 0f

        val header: LinearLayout = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setBackgroundColor(Color.parseColor("#FF7E22CE"))
        header.setPadding(56, 64, 56, 56)

        val badge: TextView = TextView(this)
        badge.text = "DECLARATIVE UI ENGINE"
        badge.setTextColor(Color.parseColor("#FFE9D5FF"))
        badge.textSize = 12f
        header.addView(badge)

        val title: TextView = TextView(this)
        title.text = "$appName"
        title.setTextColor(Color.WHITE)
        title.textSize = 26f
        title.setPadding(0, 12, 0, 0)
        header.addView(title)

        root.addView(header)

        val cardBg: GradientDrawable = GradientDrawable()
        cardBg.setColor(Color.WHITE)
        cardBg.cornerRadius = 36f

        val card: LinearLayout = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = cardBg
        card.setPadding(48, 48, 48, 48)
        val cardParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        cardParams.setMargins(40, 40, 40, 40)
        card.layoutParams = cardParams
        card.elevation = 8f

        counterView = TextView(this)
        counterView.text = "State Count: 0"
        counterView.setTextColor(Color.parseColor("#FF0F172A"))
        counterView.textSize = 22f
        card.addView(counterView)

        statusView = TextView(this)
        statusView.text = getString(R.string.hello_world) + " • Interactive Material UI"
        statusView.setTextColor(Color.parseColor("#FF475569"))
        statusView.textSize = 14f
        statusView.setPadding(0, 16, 0, 32)
        card.addView(statusView)

        val btnBg: GradientDrawable = GradientDrawable()
        btnBg.setColor(Color.parseColor("#FF7E22CE"))
        btnBg.cornerRadius = 28f

        val btnInc: Button = Button(this)
        btnInc.text = "Increment State"
        btnInc.setTextColor(Color.WHITE)
        btnInc.background = btnBg
        btnInc.gravity = Gravity.CENTER
        btnInc.setOnClickListener {
            count++
            counterView.text = "State Count: " + count
            statusView.text = "Recomposed smoothly (" + count + " updates)"
        }
        card.addView(btnInc)

        val resetBg: GradientDrawable = GradientDrawable()
        resetBg.setColor(Color.parseColor("#FFF3E8FF"))
        resetBg.cornerRadius = 28f

        val btnReset: Button = Button(this)
        btnReset.text = "Reset Counter"
        btnReset.setTextColor(Color.parseColor("#FF7E22CE"))
        btnReset.background = resetBg
        val resetParams: LinearLayout.LayoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        resetParams.setMargins(0, 24, 0, 0)
        btnReset.layoutParams = resetParams
        btnReset.setOnClickListener {
            count = 0
            counterView.text = "State Count: 0"
            statusView.text = "Counter reset to initial state."
            Toast.makeText(this, "Reset complete", Toast.LENGTH_SHORT).show()
        }
        card.addView(btnReset)

        root.addView(card)
        scroll.addView(root)
        setContentView(scroll)
    }
}
                    """.trimIndent(),
                    language = Language.KOTLIN
                )
            )

            "bottom_nav" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_bottom_nav_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var topBarSubtitle: TextView
    private lateinit var tabTitleText: TextView
    private lateinit var tabDescriptionText: TextView
    private lateinit var tabActionBtn: Button
    private lateinit var btnTabHome: Button
    private lateinit var btnTabExplore: Button
    private lateinit var btnTabProfile: Button

    private var currentTab: Int = 0
    private var tabTapCount: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        topBarSubtitle = findViewById<TextView>(R.id.topBarSubtitle)
        tabTitleText = findViewById<TextView>(R.id.tabTitleText)
        tabDescriptionText = findViewById<TextView>(R.id.tabDescriptionText)
        tabActionBtn = findViewById<Button>(R.id.tabActionBtn)
        btnTabHome = findViewById<Button>(R.id.btnTabHome)
        btnTabExplore = findViewById<Button>(R.id.btnTabExplore)
        btnTabProfile = findViewById<Button>(R.id.btnTabProfile)

        btnTabHome.setOnClickListener {
            selectTab(0, "Home Feed", "Active Tab: Home", "Welcome to the Home feed. Tap the button below to test interactive actions.", "Interact in Home")
        }
        btnTabExplore.setOnClickListener {
            selectTab(1, "Explore Catalog", "Active Tab: Explore", "Discover trending modules, themes, and sample layouts right inside your app.", "Refresh Catalog")
        }
        btnTabProfile.setOnClickListener {
            selectTab(2, "User Profile", "Active Tab: Profile", "Account status: Active • Offline workspace synced cleanly.", "Verify Profile")
        }

        tabActionBtn.setOnClickListener {
            tabTapCount++
            Toast.makeText(this, "Tab #" + (currentTab + 1) + " action count: " + tabTapCount, Toast.LENGTH_SHORT).show()
            tabDescriptionText.text = "Latest interaction count on this tab: " + tabTapCount
        }

        selectTab(0, "Home Feed", "Active Tab: Home", "Welcome to the Home tab. Use the bottom navigation bar below to switch tabs instantly.", "Interact in Home")
    }

    private fun selectTab(index: Int, heading: String, subtitle: String, desc: String, btnText: String) {
        currentTab = index
        topBarSubtitle.text = subtitle
        tabTitleText.text = heading
        tabDescriptionText.text = desc
        tabActionBtn.text = btnText

        val activeBg: Int = Color.parseColor("#FF0284C7")
        val inactiveBg: Int = Color.WHITE
        val activeFg: Int = Color.WHITE
        val inactiveFg: Int = Color.parseColor("#FF475569")

        btnTabHome.setBackgroundColor(if (index == 0) activeBg else inactiveBg)
        btnTabHome.setTextColor(if (index == 0) activeFg else inactiveFg)

        btnTabExplore.setBackgroundColor(if (index == 1) activeBg else inactiveBg)
        btnTabExplore.setTextColor(if (index == 1) activeFg else inactiveFg)

        btnTabProfile.setBackgroundColor(if (index == 2) activeBg else inactiveBg)
        btnTabProfile.setTextColor(if (index == 2) activeFg else inactiveFg)
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_bottom_nav_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView topBarSubtitle;
    private TextView tabTitleText;
    private TextView tabDescriptionText;
    private Button tabActionBtn;
    private Button btnTabHome;
    private Button btnTabExplore;
    private Button btnTabProfile;

    private int currentTab = 0;
    private int tabTapCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        topBarSubtitle = findViewById(R.id.topBarSubtitle);
        tabTitleText = findViewById(R.id.tabTitleText);
        tabDescriptionText = findViewById(R.id.tabDescriptionText);
        tabActionBtn = findViewById(R.id.tabActionBtn);
        btnTabHome = findViewById(R.id.btnTabHome);
        btnTabExplore = findViewById(R.id.btnTabExplore);
        btnTabProfile = findViewById(R.id.btnTabProfile);

        btnTabHome.setOnClickListener(v ->
                selectTab(0, "Home Feed", "Active Tab: Home", "Welcome to the Home feed. Tap the button below to test interactive actions.", "Interact in Home")
        );
        btnTabExplore.setOnClickListener(v ->
                selectTab(1, "Explore Catalog", "Active Tab: Explore", "Discover trending modules, themes, and sample layouts right inside your app.", "Refresh Catalog")
        );
        btnTabProfile.setOnClickListener(v ->
                selectTab(2, "User Profile", "Active Tab: Profile", "Account status: Active • Offline workspace synced cleanly.", "Verify Profile")
        );

        tabActionBtn.setOnClickListener(v -> {
            tabTapCount++;
            Toast.makeText(MainActivity.this, "Tab #" + (currentTab + 1) + " action count: " + tabTapCount, Toast.LENGTH_SHORT).show();
            tabDescriptionText.setText("Latest interaction count on this tab: " + tabTapCount);
        });

        selectTab(0, "Home Feed", "Active Tab: Home", "Welcome to the Home tab. Use the bottom navigation bar below to switch tabs instantly.", "Interact in Home");
    }

    private void selectTab(int index, String heading, String subtitle, String desc, String btnText) {
        currentTab = index;
        topBarSubtitle.setText(subtitle);
        tabTitleText.setText(heading);
        tabDescriptionText.setText(desc);
        tabActionBtn.setText(btnText);

        int activeBg = Color.parseColor("#FF0284C7");
        int inactiveBg = Color.WHITE;
        int activeFg = Color.WHITE;
        int inactiveFg = Color.parseColor("#FF475569");

        btnTabHome.setBackgroundColor(index == 0 ? activeBg : inactiveBg);
        btnTabHome.setTextColor(index == 0 ? activeFg : inactiveFg);

        btnTabExplore.setBackgroundColor(index == 1 ? activeBg : inactiveBg);
        btnTabExplore.setTextColor(index == 1 ? activeFg : inactiveFg);

        btnTabProfile.setBackgroundColor(index == 2 ? activeBg : inactiveBg);
        btnTabProfile.setTextColor(index == 2 ? activeFg : inactiveFg);
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "nav_drawer" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_drawer_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var toolbarTitle: TextView
    private lateinit var pageHeading: TextView
    private lateinit var pageBody: TextView
    private lateinit var drawerScrim: View
    private lateinit var drawerPanel: LinearLayout
    private var isDrawerOpen: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        toolbarTitle = findViewById<TextView>(R.id.toolbarTitle)
        pageHeading = findViewById<TextView>(R.id.pageHeading)
        pageBody = findViewById<TextView>(R.id.pageBody)
        drawerScrim = findViewById<View>(R.id.drawerScrim)
        drawerPanel = findViewById<LinearLayout>(R.id.drawerPanel)

        val btnMenu = findViewById<Button>(R.id.btnMenu)
        val btnOpenCard = findViewById<Button>(R.id.btnOpenDrawerCard)
        val navHome = findViewById<Button>(R.id.navHome)
        val navGallery = findViewById<Button>(R.id.navGallery)
        val navMessages = findViewById<Button>(R.id.navMessages)
        val navSettings = findViewById<Button>(R.id.navSettings)

        btnMenu.setOnClickListener {
            if (isDrawerOpen) closeDrawer() else openDrawer()
        }
        btnOpenCard.setOnClickListener { openDrawer() }
        drawerScrim.setOnClickListener { closeDrawer() }

        navHome.setOnClickListener {
            selectSection("$appName", "Home Overview", "Your Home workspace is ready. Tap Menu anytime to switch pages.")
        }
        navGallery.setOnClickListener {
            selectSection("Gallery", "Media Gallery", "Browse bundled graphics, adaptive icons, and visual assets cleanly.")
        }
        navMessages.setOnClickListener {
            selectSection("Messages", "Team Messages", "Zero unread alerts. Everything is synced locally.")
        }
        navSettings.setOnClickListener {
            selectSection("Settings", "App Settings", "Manage notifications, display options, and storage preferences.")
        }
    }

    private fun openDrawer() {
        isDrawerOpen = true
        drawerScrim.visibility = View.VISIBLE
        drawerPanel.visibility = View.VISIBLE
    }

    private fun closeDrawer() {
        isDrawerOpen = false
        drawerScrim.visibility = View.GONE
        drawerPanel.visibility = View.GONE
    }

    private fun selectSection(barTitle: String, heading: String, body: String) {
        toolbarTitle.text = barTitle
        pageHeading.text = heading
        pageBody.text = body
        closeDrawer()
    }

    override fun onBackPressed() {
        if (isDrawerOpen) {
            closeDrawer()
        } else {
            super.onBackPressed()
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_drawer_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {

    private TextView toolbarTitle;
    private TextView pageHeading;
    private TextView pageBody;
    private View drawerScrim;
    private LinearLayout drawerPanel;
    private boolean isDrawerOpen = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        toolbarTitle = findViewById(R.id.toolbarTitle);
        pageHeading = findViewById(R.id.pageHeading);
        pageBody = findViewById(R.id.pageBody);
        drawerScrim = findViewById(R.id.drawerScrim);
        drawerPanel = findViewById(R.id.drawerPanel);

        Button btnMenu = findViewById(R.id.btnMenu);
        Button btnOpenCard = findViewById(R.id.btnOpenDrawerCard);
        Button navHome = findViewById(R.id.navHome);
        Button navGallery = findViewById(R.id.navGallery);
        Button navMessages = findViewById(R.id.navMessages);
        Button navSettings = findViewById(R.id.navSettings);

        btnMenu.setOnClickListener(v -> {
            if (isDrawerOpen) closeDrawer(); else openDrawer();
        });
        btnOpenCard.setOnClickListener(v -> openDrawer());
        drawerScrim.setOnClickListener(v -> closeDrawer());

        navHome.setOnClickListener(v ->
                selectSection("$appName", "Home Overview", "Your Home workspace is ready. Tap Menu anytime to switch pages.")
        );
        navGallery.setOnClickListener(v ->
                selectSection("Gallery", "Media Gallery", "Browse bundled graphics, adaptive icons, and visual assets cleanly.")
        );
        navMessages.setOnClickListener(v ->
                selectSection("Messages", "Team Messages", "Zero unread alerts. Everything is synced locally.")
        );
        navSettings.setOnClickListener(v ->
                selectSection("Settings", "App Settings", "Manage notifications, display options, and storage preferences.")
        );
    }

    private void openDrawer() {
        isDrawerOpen = true;
        drawerScrim.setVisibility(View.VISIBLE);
        drawerPanel.setVisibility(View.VISIBLE);
    }

    private void closeDrawer() {
        isDrawerOpen = false;
        drawerScrim.setVisibility(View.GONE);
        drawerPanel.setVisibility(View.GONE);
    }

    private void selectSection(String barTitle, String heading, String body) {
        toolbarTitle.setText(barTitle);
        pageHeading.setText(heading);
        pageBody.setText(body);
        closeDrawer();
    }

    @Override
    public void onBackPressed() {
        if (isDrawerOpen) {
            closeDrawer();
        } else {
            super.onBackPressed();
        }
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "tabs_pager" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_tabs_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var tabOverview: Button
    private lateinit var tabStats: Button
    private lateinit var tabActivity: Button
    private lateinit var panelTitle: TextView
    private lateinit var panelContent: TextView
    private var activeTab: Int = 0
    private var refreshCount: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tabOverview = findViewById<Button>(R.id.tabOverview)
        tabStats = findViewById<Button>(R.id.tabStats)
        tabActivity = findViewById<Button>(R.id.tabActivity)
        panelTitle = findViewById<TextView>(R.id.tabPanelTitle)
        panelContent = findViewById<TextView>(R.id.tabPanelContent)
        val btnRefresh = findViewById<Button>(R.id.btnRefreshTab)

        tabOverview.setOnClickListener { selectTab(0) }
        tabStats.setOnClickListener { selectTab(1) }
        tabActivity.setOnClickListener { selectTab(2) }
        btnRefresh.setOnClickListener {
            refreshCount++
            selectTab(activeTab)
        }

        selectTab(0)
    }

    private fun selectTab(index: Int) {
        activeTab = index
        val selectedBg: Int = Color.WHITE
        val unselectedBg: Int = Color.parseColor("#FF4C1D95")
        val selectedFg: Int = Color.parseColor("#FF7C3AED")
        val unselectedFg: Int = Color.WHITE

        tabOverview.setBackgroundColor(if (index == 0) selectedBg else unselectedBg)
        tabOverview.setTextColor(if (index == 0) selectedFg else unselectedFg)

        tabStats.setBackgroundColor(if (index == 1) selectedBg else unselectedBg)
        tabStats.setTextColor(if (index == 1) selectedFg else unselectedFg)

        tabActivity.setBackgroundColor(if (index == 2) selectedBg else unselectedBg)
        tabActivity.setTextColor(if (index == 2) selectedFg else unselectedFg)

        if (index == 0) {
            panelTitle.text = "Project Overview"
            panelContent.text = "All services online for $appName. Refreshed " + refreshCount + " time(s)."
        } else if (index == 1) {
            panelTitle.text = "Live Analytics"
            panelContent.text = "Active sessions: 142 • Frame time: 6.2ms • Refreshes: " + refreshCount
        } else {
            panelTitle.text = "Recent Activity"
            panelContent.text = "• App initialized cleanly\n• Tabs layout bound\n• Manual refreshes: " + refreshCount
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_tabs_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {

    private Button tabOverview;
    private Button tabStats;
    private Button tabActivity;
    private TextView panelTitle;
    private TextView panelContent;
    private int activeTab = 0;
    private int refreshCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabOverview = findViewById(R.id.tabOverview);
        tabStats = findViewById(R.id.tabStats);
        tabActivity = findViewById(R.id.tabActivity);
        panelTitle = findViewById(R.id.tabPanelTitle);
        panelContent = findViewById(R.id.tabPanelContent);
        Button btnRefresh = findViewById(R.id.btnRefreshTab);

        tabOverview.setOnClickListener(v -> selectTab(0));
        tabStats.setOnClickListener(v -> selectTab(1));
        tabActivity.setOnClickListener(v -> selectTab(2));
        btnRefresh.setOnClickListener(v -> {
            refreshCount++;
            selectTab(activeTab);
        });

        selectTab(0);
    }

    private void selectTab(int index) {
        activeTab = index;
        int selectedBg = Color.WHITE;
        int unselectedBg = Color.parseColor("#FF4C1D95");
        int selectedFg = Color.parseColor("#FF7C3AED");
        int unselectedFg = Color.WHITE;

        tabOverview.setBackgroundColor(index == 0 ? selectedBg : unselectedBg);
        tabOverview.setTextColor(index == 0 ? selectedFg : unselectedFg);

        tabStats.setBackgroundColor(index == 1 ? selectedBg : unselectedBg);
        tabStats.setTextColor(index == 1 ? selectedFg : unselectedFg);

        tabActivity.setBackgroundColor(index == 2 ? selectedBg : unselectedBg);
        tabActivity.setTextColor(index == 2 ? selectedFg : unselectedFg);

        if (index == 0) {
            panelTitle.setText("Project Overview");
            panelContent.setText("All services online for $appName. Refreshed " + refreshCount + " time(s).");
        } else if (index == 1) {
            panelTitle.setText("Live Analytics");
            panelContent.setText("Active sessions: 142 • Frame time: 6.2ms • Refreshes: " + refreshCount);
        } else {
            panelTitle.setText("Recent Activity");
            panelContent.setText("• App initialized cleanly\n• Tabs layout bound\n• Manual refreshes: " + refreshCount);
        }
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "login_auth" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_login_kt",
                        projectId = projectId,
                        name = "LoginActivity.kt",
                        path = "$packagePath/LoginActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast

class LoginActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val etEmail = findViewById<EditText>(R.id.etEmail)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnSignIn = findViewById<Button>(R.id.btnSignIn)
        val btnDemoFill = findViewById<Button>(R.id.btnDemoFill)

        btnSignIn.setOnClickListener {
            val email: String = etEmail.text.toString().trim()
            val pass: String = etPassword.text.toString().trim()
            if (!email.contains("@")) {
                Toast.makeText(this, "Enter a valid email address", Toast.LENGTH_SHORT).show()
            } else if (pass.length < 4) {
                Toast.makeText(this, "Password must be at least 4 characters", Toast.LENGTH_SHORT).show()
            } else {
                openDashboard(email)
            }
        }

        btnDemoFill.setOnClickListener {
            etEmail.setText("guest@omnidroid.dev")
            etPassword.setText("pass1234")
            openDashboard("guest@omnidroid.dev")
        }
    }

    private fun openDashboard(email: String) {
        val next: Intent = Intent(this, MainActivity::class.java)
        next.putExtra("user_email", email)
        startActivity(next)
        finish()
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    ),
                    IdeFile(
                        id = "${projectId}_main_login_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val emailView = findViewById<TextView>(R.id.welcomeUserEmail)
        val btnSignOut = findViewById<Button>(R.id.btnSignOut)

        val signedEmail: String? = intent.getStringExtra("user_email")
        if (signedEmail != null && signedEmail.isNotBlank()) {
            emailView.text = "Signed in as: " + signedEmail
        }

        btnSignOut.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_login_java",
                        projectId = projectId,
                        name = "LoginActivity.java",
                        path = "$packagePath/LoginActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

public class LoginActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        EditText etEmail = findViewById(R.id.etEmail);
        EditText etPassword = findViewById(R.id.etPassword);
        Button btnSignIn = findViewById(R.id.btnSignIn);
        Button btnDemoFill = findViewById(R.id.btnDemoFill);

        btnSignIn.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            String pass = etPassword.getText().toString().trim();
            if (!email.contains("@")) {
                Toast.makeText(LoginActivity.this, "Enter a valid email address", Toast.LENGTH_SHORT).show();
            } else if (pass.length() < 4) {
                Toast.makeText(LoginActivity.this, "Password must be at least 4 characters", Toast.LENGTH_SHORT).show();
            } else {
                openDashboard(email);
            }
        });

        btnDemoFill.setOnClickListener(v -> {
            etEmail.setText("guest@omnidroid.dev");
            etPassword.setText("pass1234");
            openDashboard("guest@omnidroid.dev");
        });
    }

    private void openDashboard(String email) {
        Intent next = new Intent(LoginActivity.this, MainActivity.class);
        next.putExtra("user_email", email);
        startActivity(next);
        finish();
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    ),
                    IdeFile(
                        id = "${projectId}_main_login_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView emailView = findViewById(R.id.welcomeUserEmail);
        Button btnSignOut = findViewById(R.id.btnSignOut);

        String signedEmail = getIntent().getStringExtra("user_email");
        if (signedEmail != null && !signedEmail.trim().isEmpty()) {
            emailView.setText("Signed in as: " + signedEmail);
        }

        btnSignOut.setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            finish();
        });
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "settings_app" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_notes_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var summaryView: TextView
    private lateinit var notesView: TextView
    private lateinit var switchNotifications: Switch
    private var noteCount: Int = 0
    private var notesText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        summaryView = findViewById<TextView>(R.id.notesCountSummary)
        notesView = findViewById<TextView>(R.id.tvNotesList)
        val etNewNote = findViewById<EditText>(R.id.etNewNote)
        val btnAdd = findViewById<Button>(R.id.btnAddNote)
        switchNotifications = findViewById<Switch>(R.id.switchNotifications)
        val checkAutoSave = findViewById<CheckBox>(R.id.checkAutoSave)

        btnAdd.setOnClickListener {
            val item: String = etNewNote.text.toString().trim()
            if (item.isEmpty()) {
                Toast.makeText(this, "Type a note first", Toast.LENGTH_SHORT).show()
            } else {
                noteCount++
                notesText = if (notesText.isEmpty()) "• " + item else notesText + "\n• " + item
                notesView.text = notesText
                etNewNote.setText("")
                updateSummary()
            }
        }

        switchNotifications.setOnClickListener {
            updateSummary()
        }

        checkAutoSave.setOnClickListener {
            val stateMsg: String = if (checkAutoSave.isChecked) "Auto-save enabled" else "Auto-save paused"
            Toast.makeText(this, stateMsg, Toast.LENGTH_SHORT).show()
        }

        updateSummary()
    }

    private fun updateSummary() {
        val bellLabel: String = if (switchNotifications.isChecked) "ON" else "OFF"
        summaryView.text = noteCount.toString() + " saved notes • Notifications " + bellLabel
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_notes_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView summaryView;
    private TextView notesView;
    private Switch switchNotifications;
    private int noteCount = 0;
    private String notesText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        summaryView = findViewById(R.id.notesCountSummary);
        notesView = findViewById(R.id.tvNotesList);
        EditText etNewNote = findViewById(R.id.etNewNote);
        Button btnAdd = findViewById(R.id.btnAddNote);
        switchNotifications = findViewById(R.id.switchNotifications);
        CheckBox checkAutoSave = findViewById(R.id.checkAutoSave);

        btnAdd.setOnClickListener(v -> {
            String item = etNewNote.getText().toString().trim();
            if (item.isEmpty()) {
                Toast.makeText(MainActivity.this, "Type a note first", Toast.LENGTH_SHORT).show();
            } else {
                noteCount++;
                notesText = notesText.isEmpty() ? "• " + item : notesText + "\n• " + item;
                notesView.setText(notesText);
                etNewNote.setText("");
                updateSummary();
            }
        });

        switchNotifications.setOnClickListener(v -> updateSummary());

        checkAutoSave.setOnClickListener(v -> {
            String stateMsg = checkAutoSave.isChecked() ? "Auto-save enabled" : "Auto-save paused";
            Toast.makeText(MainActivity.this, stateMsg, Toast.LENGTH_SHORT).show();
        });

        updateSummary();
    }

    private void updateSummary() {
        String bellLabel = switchNotifications.isChecked() ? "ON" : "OFF";
        summaryView.setText(noteCount + " saved notes • Notifications " + bellLabel);
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "libgdx" -> listOf(
                IdeFile(
                    id = "${projectId}_main_libgdx",
                    projectId = projectId,
                    name = "MainActivity.java",
                    path = "$packagePath/MainActivity.java",
                    content = """
package $packageName;

import android.os.Bundle;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import $packageName.game.MyGdxGame;

public class MainActivity extends AndroidApplication {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        initialize(new MyGdxGame(), config);
    }
}
                    """.trimIndent(),
                    language = Language.JAVA
                ),
                IdeFile(
                    id = "${projectId}_game_gdx",
                    projectId = projectId,
                    name = "MyGdxGame.java",
                    path = "$packagePath/game/MyGdxGame.java",
                    content = """
package $packageName.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class MyGdxGame extends ApplicationAdapter {
    private SpriteBatch batch;
    private Texture img;

    @Override
    public void create() {
        batch = new SpriteBatch();
        img = new Texture("badlogic.jpg");
    }

    @Override
    public void render() {
        Gdx.gl.glClearColor(0.2f, 0.2f, 0.25f, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.begin();
        batch.draw(img, 100, 100);
        batch.end();
    }

    @Override
    public void dispose() {
        batch.dispose();
        img.dispose();
    }
}
                    """.trimIndent(),
                    language = Language.JAVA
                )
            )

            "splash" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_splash_kt",
                        projectId = projectId,
                        name = "SplashActivity.kt",
                        path = "$packagePath/SplashActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView

class SplashActivity : Activity() {

    private var hasNavigated: Boolean = false
    private var splashHandler: Handler? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val splashRoot = findViewById<View>(R.id.splashRoot)
        val splashLogo = findViewById<ImageView>(R.id.splashLogo)
        val splashTitle = findViewById<TextView>(R.id.splashTitle)

        splashLogo.alpha = 0f
        splashLogo.scaleX = 0.72f
        splashLogo.scaleY = 0.72f
        splashLogo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(650L).start()

        splashTitle.alpha = 0f
        splashTitle.animate().alpha(1f).setDuration(750L).start()

        splashRoot.setOnClickListener {
            navigateToMain()
        }

        val handler = Handler(Looper.getMainLooper())
        splashHandler = handler
        handler.postDelayed({
            navigateToMain()
        }, 5000L)
    }

    private fun navigateToMain() {
        if (hasNavigated) return
        hasNavigated = true
        splashHandler?.removeCallbacksAndMessages(null)
        val nextIntent: Intent = Intent(this, MainActivity::class.java)
        startActivity(nextIntent)
        finish()
    }

    override fun onDestroy() {
        hasNavigated = true
        splashHandler?.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    ),
                    IdeFile(
                        id = "${projectId}_main_splash_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_splash_java",
                        projectId = projectId,
                        name = "SplashActivity.java",
                        path = "$packagePath/SplashActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

public class SplashActivity extends Activity {

    private boolean hasNavigated = false;
    private Handler splashHandler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        View splashRoot = findViewById(R.id.splashRoot);
        ImageView splashLogo = findViewById(R.id.splashLogo);
        TextView splashTitle = findViewById(R.id.splashTitle);

        splashLogo.setAlpha(0f);
        splashLogo.setScaleX(0.72f);
        splashLogo.setScaleY(0.72f);
        splashLogo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(650L).start();

        splashTitle.setAlpha(0f);
        splashTitle.animate().alpha(1f).setDuration(750L).start();

        splashRoot.setOnClickListener(v -> navigateToMain());

        splashHandler = new Handler(Looper.getMainLooper());
        splashHandler.postDelayed(() -> navigateToMain(), 5000L);
    }

    private void navigateToMain() {
        if (hasNavigated) return;
        hasNavigated = true;
        if (splashHandler != null) {
            splashHandler.removeCallbacksAndMessages(null);
        }
        startActivity(new Intent(SplashActivity.this, MainActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        hasNavigated = true;
        if (splashHandler != null) {
            splashHandler.removeCallbacksAndMessages(null);
        }
        super.onDestroy();
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    ),
                    IdeFile(
                        id = "${projectId}_main_splash_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "viewbinding" -> if (isKotlin) {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_binding_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import $packageName.databinding.ActivityMainBinding

class MainActivity : Activity() {

    private lateinit var binding: ActivityMainBinding
    private var tapCount: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.bindingTitleText.text = "$appName"

        binding.bindingActionBtn.setOnClickListener {
            tapCount++
            binding.bindingCounterText.text = "Binding Taps: " + tapCount
            val customInput: String = binding.bindingInput.text.toString().trim()
            if (customInput.isNotEmpty()) {
                binding.bindingSubtitleText.text = customInput
            }
            Toast.makeText(this, "Binding tap #${'$'}tapCount", Toast.LENGTH_SHORT).show()
        }

        binding.bindingResetBtn.setOnClickListener {
            tapCount = 0
            binding.bindingCounterText.text = "Binding Taps: 0"
            binding.bindingSubtitleText.text = "Every view below is strongly bound via ActivityMainBinding."
            binding.bindingInput.setText("")
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            } else {
                listOf(
                    IdeFile(
                        id = "${projectId}_main_binding_java",
                        projectId = projectId,
                        name = "MainActivity.java",
                        path = "$packagePath/MainActivity.java",
                        content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;
import $packageName.databinding.ActivityMainBinding;

public class MainActivity extends Activity {

    private ActivityMainBinding binding;
    private int tapCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.bindingTitleText.setText("$appName");

        binding.bindingActionBtn.setOnClickListener(v -> {
            tapCount++;
            binding.bindingCounterText.setText("Binding Taps: " + tapCount);
            String customInput = binding.bindingInput.getText().toString().trim();
            if (!customInput.isEmpty()) {
                binding.bindingSubtitleText.setText(customInput);
            }
            Toast.makeText(MainActivity.this, "Binding tap #" + tapCount, Toast.LENGTH_SHORT).show();
        });

        binding.bindingResetBtn.setOnClickListener(v -> {
            tapCount = 0;
            binding.bindingCounterText.setText("Binding Taps: 0");
            binding.bindingSubtitleText.setText("Every view below is strongly bound via ActivityMainBinding.");
            binding.bindingInput.setText("");
        });
    }
}
                        """.trimIndent(),
                        language = Language.JAVA
                    )
                )
            }

            "flutter" -> listOf(
                IdeFile(
                    id = "${projectId}_main_dart",
                    projectId = projectId,
                    name = "main.dart",
                    path = "lib/main.dart",
                    content = """
import 'package:flutter/material.dart';

void main() {
  runApp(const MyApp());
}

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '$appName',
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.deepPurple),
        useMaterial3: true,
      ),
      home: const MyHomePage(title: '$appName Home Page'),
    );
  }
}

class MyHomePage extends StatefulWidget {
  const MyHomePage({super.key, required this.title});
  final String title;

  @override
  State<MyHomePage> createState() => _MyHomePageState();
}

class _MyHomePageState extends State<MyHomePage> {
  int _counter = 0;

  void _incrementCounter() {
    setState(() {
      _counter++;
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        backgroundColor: Theme.of(context).colorScheme.inversePrimary,
        title: Text(widget.title),
      ),
      body: Center(
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: <Widget>[
            const Text('You have pushed the button this many times:'),
            Text(
              '${'$'}_counter',
              style: Theme.of(context).textTheme.headlineMedium,
            ),
          ],
        ),
      ),
      floatingActionButton: FloatingActionButton(
        onPressed: _incrementCounter,
        tooltip: 'Increment',
        child: const Icon(Icons.add),
      ),
    );
  }
}
                    """.trimIndent(),
                    language = Language.DART
                ),
                IdeFile(
                    id = "${projectId}_pubspec",
                    projectId = projectId,
                    name = "pubspec.yaml",
                    path = "pubspec.yaml",
                    content = """
name: ${appName.lowercase().replace(" ", "_")}
description: A new Flutter project.
publish_to: 'none'
version: 1.0.0+1

environment:
  sdk: '>=3.0.0 <4.0.0'

dependencies:
  flutter:
    sdk: flutter
  cupertino_icons: ^1.0.6

dev_dependencies:
  flutter_test:
    sdk: flutter
  flutter_lints: ^3.0.0

flutter:
  uses-material-design: true
                    """.trimIndent(),
                    language = Language.OTHER
                )
            )

            "rust_cli" -> {
                val crateName = appName.lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .ifBlank { "omni_rust_cli" }
                listOf(
                    IdeFile(
                        id = "${projectId}_cargo_toml",
                        projectId = projectId,
                        name = "Cargo.toml",
                        path = "Cargo.toml",
                        content = """
[package]
name = "$crateName"
version = "0.1.0"
edition = "2021"
description = "Rust CLI application scaffolded with OmniDroid Studio"

[dependencies]
# Add crates from crates.io via the Dependencies menu, e.g.:
# serde = { version = "1.0", features = ["derive"] }
# anyhow = "1.0"
                        """.trimIndent() + "\n",
                        language = Language.OTHER
                    ),
                    IdeFile(
                        id = "${projectId}_rust_main",
                        projectId = projectId,
                        name = "main.rs",
                        path = "src/main.rs",
                        content = """
use std::collections::BTreeMap;

#[derive(Debug, Clone)]
struct TaskItem {
    id: u32,
    title: String,
    done: bool,
}

impl TaskItem {
    fn new(id: u32, title: &str) -> Self {
        Self {
            id,
            title: title.to_string(),
            done: false,
        }
    }

    fn complete(&mut self) {
        self.done = true;
    }
}

fn summarize_tasks<'a>(tasks: &'a [TaskItem]) -> BTreeMap<&'a str, usize> {
    let mut stats = BTreeMap::new();
    let done_count = tasks.iter().filter(|t| t.done).count();
    stats.insert("total", tasks.len());
    stats.insert("completed", done_count);
    stats.insert("pending", tasks.len().saturating_sub(done_count));
    stats
}

fn run() -> Result<(), Box<dyn std::error::Error>> {
    let mut tasks = vec![
        TaskItem::new(1, "Configure Cargo.toml workspace"),
        TaskItem::new(2, "Compile Rust target binary"),
        TaskItem::new(3, "Verify crates.io dependencies"),
    ];

    if let Some(first) = tasks.first_mut() {
        first.complete();
    }

    println!("🦀 $appName (Rust 2021)");
    for item in &tasks {
        let marker = if item.done { "✓" } else { "•" };
        println!("  [{marker}] #{}: {}", item.id, item.title);
    }

    let summary = summarize_tasks(&tasks);
    println!("Summary: {:?}", summary);
    Ok(())
}

fn main() {
    if let Err(err) = run() {
        eprintln!("Application error: {err}");
        std::process::exit(1);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_task_summary() {
        let mut items = vec![TaskItem::new(1, "Build"), TaskItem::new(2, "Ship")];
        items[0].complete();
        let summary = summarize_tasks(&items);
        assert_eq!(summary.get("completed"), Some(&1));
        assert_eq!(summary.get("pending"), Some(&1));
    }
}
                        """.trimIndent() + "\n",
                        language = Language.RUST
                    ),
                    IdeFile(
                        id = "${projectId}_rust_gitignore",
                        projectId = projectId,
                        name = ".gitignore",
                        path = ".gitignore",
                        content = "/target\nCargo.lock\n*.bk\n",
                        language = Language.OTHER
                    ),
                    IdeFile(
                        id = "${projectId}_rust_readme",
                        projectId = projectId,
                        name = "README.md",
                        path = "README.md",
                        content = "# $appName\n\nRust CLI project built with Cargo.\n\n## Commands\n- `cargo check`\n- `cargo build`\n- `cargo test`\n",
                        language = Language.OTHER
                    )
                )
            }

            "rust_lib" -> {
                val crateName = appName.lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .ifBlank { "omni_rust_lib" }
                listOf(
                    IdeFile(
                        id = "${projectId}_cargo_toml",
                        projectId = projectId,
                        name = "Cargo.toml",
                        path = "Cargo.toml",
                        content = """
[package]
name = "$crateName"
version = "0.1.0"
edition = "2021"
description = "Reusable Rust library crate"

[lib]
name = "$crateName"
crate-type = ["rlib", "cdylib"]

[dependencies]
# Add crates from crates.io via the Dependencies menu
                        """.trimIndent() + "\n",
                        language = Language.OTHER
                    ),
                    IdeFile(
                        id = "${projectId}_rust_lib",
                        projectId = projectId,
                        name = "lib.rs",
                        path = "src/lib.rs",
                        content = """
use std::fmt;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum CrateError {
    EmptyInput,
    OutOfRange { value: i64, min: i64, max: i64 },
}

impl fmt::Display for CrateError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            CrateError::EmptyInput => write!(f, "input slice must not be empty"),
            CrateError::OutOfRange { value, min, max } => {
                write!(f, "value {value} is outside [{min}, {max}]")
            }
        }
    }
}

impl std::error::Error for CrateError {}

pub fn compute_weighted_average(samples: &[i64]) -> Result<f64, CrateError> {
    if samples.is_empty() {
        return Err(CrateError::EmptyInput);
    }
    let sum: i64 = samples.iter().copied().sum();
    Ok(sum as f64 / samples.len() as f64)
}

pub fn clamp_score(value: i64, min: i64, max: i64) -> Result<i64, CrateError> {
    if value < min || value > max {
        return Err(CrateError::OutOfRange { value, min, max });
    }
    Ok(value)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn average_handles_valid_and_empty_slices() {
        assert_eq!(compute_weighted_average(&[10, 20, 30]), Ok(20.0));
        assert_eq!(compute_weighted_average(&[]), Err(CrateError::EmptyInput));
    }
}
                        """.trimIndent() + "\n",
                        language = Language.RUST
                    ),
                    IdeFile(
                        id = "${projectId}_rust_integration_test",
                        projectId = projectId,
                        name = "integration_test.rs",
                        path = "tests/integration_test.rs",
                        content = """
use $crateName::{clamp_score, compute_weighted_average};

#[test]
fn verifies_public_api() {
    let avg = compute_weighted_average(&[4, 8, 12]).expect("non-empty sample slice");
    assert!((avg - 8.0).abs() < f64::EPSILON);
    assert_eq!(clamp_score(50, 0, 100), Ok(50));
}
                        """.trimIndent() + "\n",
                        language = Language.RUST
                    ),
                    IdeFile(
                        id = "${projectId}_rust_gitignore",
                        projectId = projectId,
                        name = ".gitignore",
                        path = ".gitignore",
                        content = "/target\nCargo.lock\n",
                        language = Language.OTHER
                    )
                )
            }

            "rust_android" -> {
                val crateName = appName.lowercase()
                    .replace(Regex("[^a-z0-9_]+"), "_")
                    .trim('_')
                    .ifBlank { "omni_jni" }
                val jniPkgPrefix = packageName.replace("_", "_1").replace(".", "_")
                listOf(
                    IdeFile(
                        id = "${projectId}_cargo_toml",
                        projectId = projectId,
                        name = "Cargo.toml",
                        path = "rust/Cargo.toml",
                        content = """
[package]
name = "$crateName"
version = "0.1.0"
edition = "2021"

[lib]
name = "$crateName"
crate-type = ["cdylib"]

[dependencies]
# Add jni = "0.21" or android_logger = "0.14" via Dependencies menu
                        """.trimIndent() + "\n",
                        language = Language.OTHER
                    ),
                    IdeFile(
                        id = "${projectId}_rust_jni_lib",
                        projectId = projectId,
                        name = "lib.rs",
                        path = "rust/src/lib.rs",
                        content = """
#![allow(non_snake_case)]

use std::os::raw::{c_char, c_int};

/// Pure C-ABI entry point callable from Android native code or JNI wrappers.
#[no_mangle]
pub extern "C" fn rust_compute_checksum(seed: c_int, steps: c_int) -> c_int {
    let mut acc: i32 = seed;
    let count = steps.max(0);
    for i in 0..count {
        acc = acc.wrapping_mul(31).wrapping_add(i + 7);
    }
    acc
}

/// Companion JNI export symbol signature for Android `MainActivity`.
#[no_mangle]
pub extern "C" fn Java_${jniPkgPrefix}_MainActivity_nativeStatusCString() -> *const c_char {
    b"Rust cdylib JNI engine ready\0".as_ptr() as *const c_char
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn checksum_is_deterministic() {
        let a = rust_compute_checksum(42, 4);
        let b = rust_compute_checksum(42, 4);
        assert_eq!(a, b);
    }
}
                        """.trimIndent() + "\n",
                        language = Language.RUST
                    ),
                    IdeFile(
                        id = "${projectId}_main_rust_android_kt",
                        projectId = projectId,
                        name = "MainActivity.kt",
                        path = "$packagePath/MainActivity.kt",
                        content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var seedCounter: Int = 1

    private external fun nativeComputeChecksum(seed: Int, steps: Int): Int

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val isNativeLoaded = try {
            System.loadLibrary("$crateName")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }

        val tvWelcome = findViewById<TextView>(R.id.tvWelcome)
        val tvCounter = findViewById<TextView>(R.id.tvCounter)
        val etMessage = findViewById<EditText>(R.id.etMessage)
        val btnAction = findViewById<Button>(R.id.btnAction)
        val btnReset = findViewById<Button>(R.id.btnReset)

        tvWelcome.text = if (isNativeLoaded) {
            "Rust JNI Library Loaded ($crateName.so)"
        } else {
            "$appName • Rust JNI Bridge Ready"
        }

        btnAction.setOnClickListener {
            seedCounter++
            val result = if (isNativeLoaded) {
                runCatching { nativeComputeChecksum(seedCounter, 8) }.getOrElse { seedCounter * 31 }
            } else {
                var acc = seedCounter
                for (i in 0 until 8) {
                    acc = acc * 31 + i + 7
                }
                acc
            }
            tvCounter.text = "Seed #${'$'}seedCounter • Checksum: " + result
            val msg: String = etMessage.text.toString().trim()
            if (msg.isNotEmpty()) {
                tvWelcome.text = msg
            }
        }

        btnReset.setOnClickListener {
            seedCounter = 1
            tvCounter.text = "Counter: 0"
            etMessage.setText("")
            tvWelcome.text = getString(R.string.hello_world)
            Toast.makeText(this, "Reset complete", Toast.LENGTH_SHORT).show()
        }
    }
}
                        """.trimIndent(),
                        language = Language.KOTLIN
                    )
                )
            }

            else -> { // Default Empty Activity / AndroidX
                if (isKotlin) {
                    listOf(
                        IdeFile(
                            id = "${projectId}_main_empty_kt",
                            projectId = projectId,
                            name = "MainActivity.kt",
                            path = "$packagePath/MainActivity.kt",
                            content = """
package $packageName

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var counter: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvWelcome = findViewById<TextView>(R.id.tvWelcome)
        val tvCounter = findViewById<TextView>(R.id.tvCounter)
        val etMessage = findViewById<EditText>(R.id.etMessage)
        val btnAction = findViewById<Button>(R.id.btnAction)
        val btnReset = findViewById<Button>(R.id.btnReset)

        btnAction.setOnClickListener {
            counter++
            tvCounter.text = "Counter: " + counter
            val msg: String = etMessage.text.toString().trim()
            if (msg.isNotEmpty()) {
                tvWelcome.text = msg
            }
        }

        btnReset.setOnClickListener {
            counter = 0
            tvCounter.text = "Counter: 0"
            etMessage.setText("")
            tvWelcome.text = getString(R.string.hello_world)
            Toast.makeText(this, "Reset complete", Toast.LENGTH_SHORT).show()
        }
    }
}
                            """.trimIndent(),
                            language = Language.KOTLIN
                        )
                    )
                } else {
                    listOf(
                        IdeFile(
                            id = "${projectId}_main_empty_java",
                            projectId = projectId,
                            name = "MainActivity.java",
                            path = "$packagePath/MainActivity.java",
                            content = """
package $packageName;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private int counter = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView tvWelcome = findViewById(R.id.tvWelcome);
        TextView tvCounter = findViewById(R.id.tvCounter);
        EditText etMessage = findViewById(R.id.etMessage);
        Button btnAction = findViewById(R.id.btnAction);
        Button btnReset = findViewById(R.id.btnReset);

        btnAction.setOnClickListener(v -> {
            counter++;
            tvCounter.setText("Counter: " + counter);
            String msg = etMessage.getText().toString().trim();
            if (!msg.isEmpty()) {
                tvWelcome.setText(msg);
            }
        });

        btnReset.setOnClickListener(v -> {
            counter = 0;
            tvCounter.setText("Counter: 0");
            etMessage.setText("");
            tvWelcome.setText(getString(R.string.hello_world));
            Toast.makeText(MainActivity.this, "Reset complete", Toast.LENGTH_SHORT).show();
        });
    }
}
                            """.trimIndent(),
                            language = Language.JAVA
                        )
                    )
                }
            }
        }
    }
}
