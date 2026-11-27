package space.orkestrate.android

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class ActivityEntry(
  val id: Long,
  val timeMs: Long,
  val tag: String,
  val message: String,
  val isError: Boolean = false,
)

object RuntimeState {
  private val idSeq = AtomicLong(0L)

  private val _connectionStatus = MutableStateFlow("disconnected")
  val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

  private val _peerId = MutableStateFlow<String?>(null)
  val peerId: StateFlow<String?> = _peerId.asStateFlow()

  private val _computerUrl = MutableStateFlow<String?>(null)
  val computerUrl: StateFlow<String?> = _computerUrl.asStateFlow()

  private val _agents = MutableStateFlow<List<AgentEntry>>(emptyList())
  val agents: StateFlow<List<AgentEntry>> = _agents.asStateFlow()

  private val _fxState = MutableStateFlow("needs_key")
  val fxState: StateFlow<String> = _fxState.asStateFlow()

  private val _activeTurnSummary = MutableStateFlow<String?>(null)
  val activeTurnSummary: StateFlow<String?> = _activeTurnSummary.asStateFlow()

  private val _logs = MutableStateFlow<List<ActivityEntry>>(emptyList())
  val logs: StateFlow<List<ActivityEntry>> = _logs.asStateFlow()

  @Volatile var activeService: AgentService? = null

  @Synchronized
  fun log(tag: String, message: String, isError: Boolean = false) {
    val entry = ActivityEntry(
      id = idSeq.incrementAndGet(),
      timeMs = System.currentTimeMillis(),
      tag = tag,
      message = message,
      isError = isError,
    )
    val updated = listOf(entry) + _logs.value
    _logs.value = if (updated.size > 50) updated.take(50) else updated
  }

  fun clearLogs() {
    _logs.value = emptyList()
  }

  fun setConnection(status: String, peerId: String?, url: String?) {
    _connectionStatus.value = status
    _peerId.value = peerId
    _computerUrl.value = url
  }

  fun setAgents(list: List<AgentEntry>) {
    _agents.value = list.toList()
  }

  fun setFxState(state: String, summary: String? = null) {
    _fxState.value = state
    _activeTurnSummary.value = summary
  }

  fun syncFromStore(store: Store, clearRunning: Boolean = false) {
    when {
      !store.onDeviceFx -> {
        _fxState.value = "off"
        _activeTurnSummary.value = null
      }
      store.apiKey.isNullOrBlank() -> {
        _fxState.value = "needs_key"
        _activeTurnSummary.value = null
      }
      clearRunning || _fxState.value != "running" -> {
        _fxState.value = "idle"
        _activeTurnSummary.value = null
      }
    }
  }
}
