package com.omnidroid.ide.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NetworkInspectorViewModel : ViewModel() {

    private val _trafficList = MutableStateFlow<List<NetworkTrafficItem>>(emptyList())
    val trafficList: StateFlow<List<NetworkTrafficItem>> = _trafficList.asStateFlow()

    private val _selectedItem = MutableStateFlow<NetworkTrafficItem?>(null)
    val selectedItem: StateFlow<NetworkTrafficItem?> = _selectedItem.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMethodFilter = MutableStateFlow<HttpMethod?>(null)
    val selectedMethodFilter: StateFlow<HttpMethod?> = _selectedMethodFilter.asStateFlow()

    private val _selectedStatusFilter = MutableStateFlow<HttpStatusCategory?>(null)
    val selectedStatusFilter: StateFlow<HttpStatusCategory?> = _selectedStatusFilter.asStateFlow()

    private val _isRecording = MutableStateFlow(IdeNetworkTrafficRecorder.isRecording)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isExecutingRequest = MutableStateFlow(false)
    val isExecutingRequest: StateFlow<Boolean> = _isExecutingRequest.asStateFlow()

    private val _lastRequestError = MutableStateFlow<String?>(null)
    val lastRequestError: StateFlow<String?> = _lastRequestError.asStateFlow()

    val filteredTraffic: StateFlow<List<NetworkTrafficItem>> = combine(
        _trafficList,
        _searchQuery,
        _selectedMethodFilter,
        _selectedStatusFilter
    ) { items, query, method, status ->
        items.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.url.contains(query, ignoreCase = true) ||
                item.statusCode.toString().contains(query) ||
                (item.requestBody?.contains(query, ignoreCase = true) == true) ||
                (item.responseBody?.contains(query, ignoreCase = true) == true)

            val matchesMethod = method == null || item.method == method
            val matchesStatus = status == null || item.statusCategory == status

            matchesQuery && matchesMethod && matchesStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            IdeNetworkTrafficRecorder.traffic.collect { liveItems ->
                _trafficList.value = liveItems
                val currentSel = _selectedItem.value
                if (currentSel == null && liveItems.isNotEmpty()) {
                    _selectedItem.value = liveItems.first()
                } else if (currentSel != null && liveItems.none { it.id == currentSel.id }) {
                    _selectedItem.value = liveItems.firstOrNull()
                }
            }
        }
    }

    fun selectItem(item: NetworkTrafficItem) {
        _selectedItem.value = item
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMethodFilter(method: HttpMethod?) {
        _selectedMethodFilter.value = method
    }

    fun setStatusFilter(status: HttpStatusCategory?) {
        _selectedStatusFilter.value = status
    }

    fun toggleRecording() {
        val next = !_isRecording.value
        _isRecording.value = next
        IdeNetworkTrafficRecorder.isRecording = next
    }

    fun clearTraffic() {
        IdeNetworkTrafficRecorder.clear()
        _selectedItem.value = null
        _lastRequestError.value = null
    }

    fun clearRequestError() {
        _lastRequestError.value = null
    }

    fun executeLiveRequest(
        method: HttpMethod,
        url: String,
        body: String? = null,
        onComplete: (Result<Int>) -> Unit = {}
    ) {
        if (_isExecutingRequest.value) return
        _isExecutingRequest.value = true
        _lastRequestError.value = null

        viewModelScope.launch {
            val result = IdeNetworkTrafficRecorder.executeLiveRequest(method, url, body)
            _isExecutingRequest.value = false
            result.onFailure { err ->
                _lastRequestError.value = err.message ?: "فشل تنفيذ الطلب الشبكي"
            }.onSuccess {
                _selectedItem.value = _trafficList.value.firstOrNull()
            }
            onComplete(result)
        }
    }
}
