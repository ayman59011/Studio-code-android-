package com.omnidroid.ide.designer

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State controller for the bidirectional Visual XML Layout Designer.
 *
 * Uses [Dispatchers.Default] for XML parsing and serialization with a 180ms debounce
 * so code typing and canvas gestures remain smooth at 60fps.
 */
class LayoutDesignerController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ownsScope: Boolean = true,
    private val onXmlChanged: (String) -> Unit
) {
    private companion object {
        const val MAX_UNDO_STEPS = 40
        const val DEFAULT_DEBOUNCE_MS = 180L
    }

    private val _uiState = MutableStateFlow(LayoutDesignerUiState())
    val uiState: StateFlow<LayoutDesignerUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<LayoutNode>()
    private val redoStack = ArrayDeque<LayoutNode>()

    private var activeFileId: String? = null
    private var lastEmittedXml: String? = null
    private var lastObservedXml: String? = null
    private var parseJob: Job? = null

    fun bindFile(fileId: String, xmlContent: String, debounceMs: Long = 0L) {
        val isNewFile = activeFileId != fileId
        if (isNewFile) {
            activeFileId = fileId
            undoStack.clear()
            redoStack.clear()
            lastEmittedXml = null
            lastObservedXml = null
            _uiState.update {
                it.copy(
                    selectedNodeUid = null,
                    parseError = null,
                    canUndo = false,
                    canRedo = false,
                    activeToolTab = null
                )
            }
        }

        // Skip re-parsing XML that we just emitted ourselves from a visual action
        if (!isNewFile && xmlContent == lastEmittedXml) {
            return
        }
        if (!isNewFile && xmlContent == lastObservedXml) {
            return
        }

        lastObservedXml = xmlContent
        scheduleParse(xmlContent, debounceMs = if (isNewFile) 0L else debounceMs)
    }

    fun forceReparse(xmlContent: String) {
        lastObservedXml = xmlContent
        lastEmittedXml = null
        scheduleParse(xmlContent, debounceMs = 0L)
    }

    private fun scheduleParse(xmlContent: String, debounceMs: Long) {
        parseJob?.cancel()
        parseJob = scope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            _uiState.update { it.copy(isParsing = true) }
            val result = withContext(computeDispatcher) {
                LayoutXmlEngine.parse(xmlContent)
            }
            when (result) {
                is LayoutParseResult.Success -> {
                    _uiState.update { current ->
                        val preservedSelection = if (LayoutXmlEngine.findByUid(result.root, current.selectedNodeUid) != null) {
                            current.selectedNodeUid
                        } else {
                            result.root.uid
                        }
                        current.copy(
                            root = result.root,
                            hasXmlDeclaration = result.hasXmlDeclaration,
                            selectedNodeUid = preservedSelection,
                            parseError = null,
                            isEmptyLayout = false,
                            isParsing = false
                        )
                    }
                }
                is LayoutParseResult.Empty -> {
                    _uiState.update {
                        it.copy(
                            root = null,
                            hasXmlDeclaration = result.hasXmlDeclaration,
                            selectedNodeUid = null,
                            parseError = null,
                            isEmptyLayout = true,
                            isParsing = false
                        )
                    }
                }
                is LayoutParseResult.Error -> {
                    _uiState.update {
                        it.copy(
                            parseError = result,
                            isEmptyLayout = false,
                            isParsing = false
                        )
                    }
                }
            }
        }
    }

    fun updateResourceContext(context: LayoutResourceContext) {
        _uiState.update { it.copy(resourceContext = context) }
    }

    fun setMode(mode: DesignerMode) {
        _uiState.update { current ->
            current.copy(
                mode = mode,
                activeToolTab = if (mode == DesignerMode.CODE) null else current.activeToolTab
            )
        }
    }

    fun setToolTab(tab: DesignerToolTab?) {
        _uiState.update { current ->
            current.copy(activeToolTab = if (current.activeToolTab == tab) null else tab)
        }
    }

    fun setDeviceProfile(profile: DesignerDeviceProfile) {
        _uiState.update {
            it.copy(
                deviceProfile = profile,
                isLandscape = if (profile.isTablet) true else false
            )
        }
    }

    fun toggleOrientation() {
        _uiState.update { it.copy(isLandscape = !it.isLandscape) }
    }

    fun togglePreviewDarkTheme() {
        _uiState.update { it.copy(isPreviewDarkTheme = !it.isPreviewDarkTheme) }
    }

    fun toggleBlueprintMode() {
        _uiState.update { it.copy(isBlueprintMode = !it.isBlueprintMode) }
    }

    fun setZoom(scale: Float) {
        _uiState.update { it.copy(zoomScale = scale.coerceIn(0.45f, 2.0f)) }
    }

    fun zoomIn() = setZoom(_uiState.value.zoomScale + 0.15f)
    fun zoomOut() = setZoom(_uiState.value.zoomScale - 0.15f)
    fun resetZoom() = setZoom(1.0f)

    fun selectNode(uid: String) {
        _uiState.update { it.copy(selectedNodeUid = uid) }
    }

    fun getSelectedNode(): LayoutNode? {
        val state = _uiState.value
        return LayoutXmlEngine.findByUid(state.root, state.selectedNodeUid)
    }

    fun createStarterLayout(rootTag: String = "LinearLayout") {
        val starter = LayoutXmlEngine.createStarterRoot(rootTag)
        _uiState.update {
            it.copy(
                root = starter,
                selectedNodeUid = starter.uid,
                parseError = null,
                isEmptyLayout = false
            )
        }
        emitSerialized(starter, _uiState.value.hasXmlDeclaration)
    }

    fun addWidget(item: WidgetCatalogItem) {
        val currentState = _uiState.value
        val currentRoot = currentState.root ?: run {
            createStarterLayout(if (item.isContainer) item.tagName else "LinearLayout")
            if (item.isContainer) return
            _uiState.value.root ?: return
        }

        val selected = LayoutXmlEngine.findByUid(currentRoot, currentState.selectedNodeUid) ?: currentRoot
        val targetContainer = if (selected.isContainer) {
            selected
        } else {
            LayoutXmlEngine.findParentOf(currentRoot, selected.uid) ?: currentRoot
        }

        val existingIds = LayoutXmlEngine.collectAllIds(currentRoot)
        val newId = LayoutXmlEngine.generateUniqueId(item.displayName, existingIds)
        val attrs = LinkedHashMap<String, String>().apply {
            put("android:id", "@+id/$newId")
            putAll(item.defaultAttributes)
        }
        val newNode = LayoutNode(
            uid = LayoutXmlEngine.nextUid(),
            tagName = item.tagName,
            attributes = attrs
        )

        val nextRoot = LayoutXmlEngine.updateNode(currentRoot, targetContainer.uid) { container ->
            container.copy(children = container.children + newNode)
        }
        commitTreeChange(currentRoot, nextRoot, newSelectionUid = newNode.uid)
    }

    fun updateAttribute(key: String, value: String?, pushToUndo: Boolean = true) {
        val state = _uiState.value
        val currentRoot = state.root ?: return
        val targetUid = state.selectedNodeUid ?: currentRoot.uid
        val target = LayoutXmlEngine.findByUid(currentRoot, targetUid) ?: return

        if (target.attributes[key] == value || (value.isNullOrEmpty() && !target.attributes.containsKey(key))) {
            return
        }

        val nextRoot = LayoutXmlEngine.updateNode(currentRoot, targetUid) { node ->
            node.withAttribute(key, value)
        }
        commitTreeChange(currentRoot, nextRoot, newSelectionUid = targetUid, recordUndo = pushToUndo)
    }

    fun snapshotForBatchEdit() {
        val currentRoot = _uiState.value.root ?: return
        pushUndoSnapshot(currentRoot)
        redoStack.clear()
        syncUndoRedoFlags()
    }

    fun moveSelected(delta: Int) {
        val state = _uiState.value
        val currentRoot = state.root ?: return
        val targetUid = state.selectedNodeUid ?: return
        if (targetUid == currentRoot.uid) return

        val nextRoot = LayoutXmlEngine.moveSibling(currentRoot, targetUid, delta)
        if (nextRoot !== currentRoot) {
            commitTreeChange(currentRoot, nextRoot, newSelectionUid = targetUid)
        }
    }

    fun duplicateSelected() {
        val state = _uiState.value
        val currentRoot = state.root ?: return
        val targetUid = state.selectedNodeUid ?: return
        if (targetUid == currentRoot.uid) return

        val (nextRoot, dupUid) = LayoutXmlEngine.duplicateNode(currentRoot, targetUid)
        if (dupUid != null) {
            commitTreeChange(currentRoot, nextRoot, newSelectionUid = dupUid)
        }
    }

    fun deleteSelected() {
        val state = _uiState.value
        val currentRoot = state.root ?: return
        val targetUid = state.selectedNodeUid ?: return
        if (targetUid == currentRoot.uid) return

        val parentUid = LayoutXmlEngine.findParentOf(currentRoot, targetUid)?.uid ?: currentRoot.uid
        val nextRoot = LayoutXmlEngine.deleteNode(currentRoot, targetUid)
        if (nextRoot !== currentRoot) {
            commitTreeChange(currentRoot, nextRoot, newSelectionUid = parentUid)
        }
    }

    fun undo() {
        val currentRoot = _uiState.value.root ?: return
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(currentRoot)
        applyHistorySnapshot(previous)
    }

    fun redo() {
        val currentRoot = _uiState.value.root ?: return
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(currentRoot)
        applyHistorySnapshot(next)
    }

    private fun applyHistorySnapshot(snapshot: LayoutNode) {
        _uiState.update { current ->
            val validSelection = if (LayoutXmlEngine.findByUid(snapshot, current.selectedNodeUid) != null) {
                current.selectedNodeUid
            } else {
                snapshot.uid
            }
            current.copy(
                root = snapshot,
                selectedNodeUid = validSelection,
                parseError = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        emitSerialized(snapshot, _uiState.value.hasXmlDeclaration)
    }

    private fun commitTreeChange(
        previousRoot: LayoutNode,
        nextRoot: LayoutNode,
        newSelectionUid: String?,
        recordUndo: Boolean = true
    ) {
        if (recordUndo) {
            pushUndoSnapshot(previousRoot)
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                root = nextRoot,
                selectedNodeUid = newSelectionUid ?: it.selectedNodeUid,
                parseError = null,
                isEmptyLayout = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        emitSerialized(nextRoot, _uiState.value.hasXmlDeclaration)
    }

    private fun emitSerialized(root: LayoutNode, includeDecl: Boolean) {
        val serialized = LayoutXmlEngine.serialize(root, includeXmlDeclaration = includeDecl)
        lastEmittedXml = serialized
        lastObservedXml = serialized
        onXmlChanged(serialized)
    }

    private fun pushUndoSnapshot(node: LayoutNode) {
        undoStack.addLast(node)
        while (undoStack.size > MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
    }

    private fun syncUndoRedoFlags() {
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun dispose() {
        parseJob?.cancel()
        if (ownsScope) {
            scope.cancel()
        }
    }

    fun getDefaultDebounceMs(): Long = DEFAULT_DEBOUNCE_MS
}
