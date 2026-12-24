package com.omnidroid.ide.designer

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Display modes available when editing an Android XML layout file.
 */
enum class DesignerMode(val labelAr: String, val labelEn: String) {
    CODE("الشيفرة", "Code"),
    SPLIT("مقسّم", "Split"),
    DESIGN("التصميم", "Design")
}

/**
 * Bottom tool sheets inside the visual layout designer.
 */
enum class DesignerToolTab(val labelAr: String) {
    PALETTE("العناصر"),
    TREE("الشجرة"),
    ATTRIBUTES("الخصائص")
}

/**
 * Device preview presets matching common Android screen ratios.
 */
enum class DesignerDeviceProfile(
    val displayName: String,
    val widthDp: Int,
    val heightDp: Int,
    val cornerRadius: Dp,
    val isTablet: Boolean = false
) {
    SMALL_PHONE("هاتف صغير", 360, 640, 22.dp),
    PIXEL_PHONE("Pixel 8", 412, 820, 28.dp),
    TABLET("لوحي 10\"", 760, 520, 18.dp, isTablet = true)
}

/**
 * Immutable XML layout tree node preserving original attributes, namespace prefixes,
 * ordering, and source line numbers for lossless round-trip serialization.
 */
data class LayoutNode(
    val uid: String,
    val tagName: String,
    val attributes: LinkedHashMap<String, String> = linkedMapOf(),
    val children: List<LayoutNode> = emptyList(),
    val sourceLine: Int = 1
) {
    val simpleName: String get() = tagName.substringAfterLast('.')
    val idAttr: String get() = attributes["android:id"].orEmpty()
    val cleanId: String
        get() = idAttr
            .removePrefix("@+id/")
            .removePrefix("@id/")
            .trim()

    val isContainer: Boolean
        get() = LayoutXmlEngine.isContainerTag(tagName)

    fun withAttribute(key: String, value: String?): LayoutNode {
        val next = LinkedHashMap(attributes)
        if (value == null || value.isEmpty()) {
            next.remove(key)
        } else {
            next[key] = value
        }
        return copy(attributes = next)
    }

    fun deepCopyWithNewUid(uidProvider: () -> String): LayoutNode = LayoutNode(
        uid = uidProvider(),
        tagName = tagName,
        attributes = LinkedHashMap(attributes),
        children = children.map { it.deepCopyWithNewUid(uidProvider) },
        sourceLine = sourceLine
    )
}

/**
 * Result of parsing layout XML text.
 */
sealed class LayoutParseResult {
    data class Success(
        val root: LayoutNode,
        val hasXmlDeclaration: Boolean
    ) : LayoutParseResult()

    data class Empty(
        val hasXmlDeclaration: Boolean
    ) : LayoutParseResult()

    data class Error(
        val message: String,
        val line: Int,
        val column: Int
    ) : LayoutParseResult()
}

/**
 * Indexed project resources used by the live preview canvas and attribute pickers.
 */
data class LayoutResourceContext(
    val appName: String = "App",
    val strings: Map<String, String> = emptyMap(),
    val colors: Map<String, String> = emptyMap(),
    val dimens: Map<String, String> = emptyMap(),
    val drawables: Set<String> = emptySet(),
    val isDarkThemeDefault: Boolean = false
)

/**
 * Categories shown in the widget Palette bottom sheet.
 */
enum class PaletteCategory(val labelAr: String) {
    LAYOUTS("الحاويات"),
    TEXT("النصوص"),
    INPUTS("الأزرار والمدخلات"),
    MEDIA("الوسائط والفواصل")
}

/**
 * Blueprint definition for inserting a widget from the Palette.
 */
data class WidgetCatalogItem(
    val tagName: String,
    val displayName: String,
    val shortLabelAr: String,
    val category: PaletteCategory,
    val isContainer: Boolean,
    val defaultAttributes: Map<String, String>
)

object DesignerWidgetCatalog {
    val items: List<WidgetCatalogItem> = listOf(
        // Containers
        WidgetCatalogItem(
            tagName = "LinearLayout",
            displayName = "LinearLayout (Vertical)",
            shortLabelAr = "ترتيب عمودي",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:orientation" to "vertical",
                "android:padding" to "12dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "LinearLayout",
            displayName = "LinearLayout (Horizontal)",
            shortLabelAr = "ترتيب أفقي",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:orientation" to "horizontal",
                "android:gravity" to "center_vertical",
                "android:padding" to "8dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "FrameLayout",
            displayName = "FrameLayout",
            shortLabelAr = "إطار متراكب",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:padding" to "12dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "RelativeLayout",
            displayName = "RelativeLayout",
            shortLabelAr = "تخطيط نسبي",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:padding" to "12dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "androidx.constraintlayout.widget.ConstraintLayout",
            displayName = "ConstraintLayout",
            shortLabelAr = "تخطيط بالقيود",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:padding" to "12dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "ScrollView",
            displayName = "ScrollView",
            shortLabelAr = "حاوية تمرير",
            category = PaletteCategory.LAYOUTS,
            isContainer = true,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "match_parent"
            )
        ),
        // Text
        WidgetCatalogItem(
            tagName = "TextView",
            displayName = "TextView",
            shortLabelAr = "نص عادي",
            category = PaletteCategory.TEXT,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "wrap_content",
                "android:layout_height" to "wrap_content",
                "android:text" to "نص جديد",
                "android:textSize" to "15sp",
                "android:layout_marginTop" to "6dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "TextView",
            displayName = "Headline",
            shortLabelAr = "عنوان رئيسي",
            category = PaletteCategory.TEXT,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:text" to "عنوان الشاشة",
                "android:textSize" to "22sp",
                "android:textStyle" to "bold",
                "android:layout_marginBottom" to "8dp"
            )
        ),
        // Inputs & Buttons
        WidgetCatalogItem(
            tagName = "Button",
            displayName = "Button",
            shortLabelAr = "زر إجراء",
            category = PaletteCategory.INPUTS,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:text" to "متابعة",
                "android:layout_marginTop" to "10dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "EditText",
            displayName = "EditText",
            shortLabelAr = "حقل إدخال",
            category = PaletteCategory.INPUTS,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:hint" to "أدخل النص هنا...",
                "android:padding" to "12dp",
                "android:layout_marginTop" to "8dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "CheckBox",
            displayName = "CheckBox",
            shortLabelAr = "مربع اختيار",
            category = PaletteCategory.INPUTS,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "wrap_content",
                "android:layout_height" to "wrap_content",
                "android:text" to "تفعيل الخيار",
                "android:checked" to "true",
                "android:layout_marginTop" to "6dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "Switch",
            displayName = "Switch",
            shortLabelAr = "مفتاح تبديل",
            category = PaletteCategory.INPUTS,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "wrap_content",
                "android:text" to "الإشعارات",
                "android:checked" to "false",
                "android:layout_marginTop" to "6dp"
            )
        ),
        // Media & Dividers
        WidgetCatalogItem(
            tagName = "ImageView",
            displayName = "ImageView",
            shortLabelAr = "صورة / أيقونة",
            category = PaletteCategory.MEDIA,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "72dp",
                "android:layout_height" to "72dp",
                "android:contentDescription" to "image_preview",
                "android:layout_marginTop" to "8dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "ProgressBar",
            displayName = "ProgressBar",
            shortLabelAr = "مؤشر تحميل",
            category = PaletteCategory.MEDIA,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "wrap_content",
                "android:layout_height" to "wrap_content",
                "android:layout_marginTop" to "8dp"
            )
        ),
        WidgetCatalogItem(
            tagName = "View",
            displayName = "Divider",
            shortLabelAr = "فاصل أفقي",
            category = PaletteCategory.MEDIA,
            isContainer = false,
            defaultAttributes = linkedMapOf(
                "android:layout_width" to "match_parent",
                "android:layout_height" to "1dp",
                "android:background" to "#33888888",
                "android:layout_marginTop" to "8dp",
                "android:layout_marginBottom" to "8dp"
            )
        )
    )
}

/**
 * Full reactive state powering the Visual XML Layout Designer.
 */
data class LayoutDesignerUiState(
    val mode: DesignerMode = DesignerMode.DESIGN,
    val root: LayoutNode? = null,
    val hasXmlDeclaration: Boolean = true,
    val selectedNodeUid: String? = null,
    val parseError: LayoutParseResult.Error? = null,
    val isEmptyLayout: Boolean = false,
    val isParsing: Boolean = false,
    val deviceProfile: DesignerDeviceProfile = DesignerDeviceProfile.PIXEL_PHONE,
    val isLandscape: Boolean = false,
    val isPreviewDarkTheme: Boolean = false,
    val isBlueprintMode: Boolean = false,
    val zoomScale: Float = 1.0f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val activeToolTab: DesignerToolTab? = null,
    val resourceContext: LayoutResourceContext = LayoutResourceContext()
)
