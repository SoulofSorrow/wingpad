package app.wingpad

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wingpad.core.Alert
import app.wingpad.core.AlertWatch
import app.wingpad.core.DEFAULT_PORT
import app.wingpad.core.DeckPage
import app.wingpad.core.DemoLink
import app.wingpad.core.Endpoint
import app.wingpad.core.GameAction
import app.wingpad.core.GameLink
import app.wingpad.core.InputError
import app.wingpad.core.LinkState
import app.wingpad.core.OwnKey
import app.wingpad.core.OwnPage
import app.wingpad.core.PageFollower
import app.wingpad.core.PageKey
import app.wingpad.core.PanelId
import app.wingpad.core.Parsed
import app.wingpad.core.Passphrase
import app.wingpad.core.SharedPages
import app.wingpad.core.Telemetry
import app.wingpad.core.TelemetryClient
import app.wingpad.core.TriggerResult
import app.wingpad.core.WingViewLink
import app.wingpad.core.findGames
import app.wingpad.core.homeNetworkHosts
import app.wingpad.core.parseEndpoint
import app.wingpad.core.ringAlerts
import app.wingpad.core.suggestedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** The search for the computer in the home network. */
sealed interface GameSearch {
    data object Idle : GameSearch
    data object Running : GameSearch
    data class Done(val found: List<Endpoint>) : GameSearch
}

/** What happened to a button press, for feedback on screen. */
data class PressFeedback(val action: String, val result: TriggerResult)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val banner = BannerStore(application)
    private val pictureRejected = MutableStateFlow(false)
    private val foreground = MutableStateFlow(false)
    private val networkAllowed = MutableStateFlow(true)
    private val follower = MutableStateFlow(PageFollower())
    private val feedbackQueue = Channel<PressFeedback>(Channel.BUFFERED)
    private val editing = MutableStateFlow(false)
    private val mutableSearch = MutableStateFlow<GameSearch>(GameSearch.Idle)
    private var pageSwitchedAt = 0L
    private val player = AlertPlayer()
    private val alertWatch = AlertWatch()

    val settings: StateFlow<Settings> = store.settings
    val search: StateFlow<GameSearch> = mutableSearch.asStateFlow()
    val bannerPicture: StateFlow<Bitmap?> = banner.picture

    /** True after a chosen picture could not be read. */
    val bannerFailed: StateFlow<Boolean> = pictureRejected.asStateFlow()
    val localNetworkAllowed: StateFlow<Boolean> = networkAllowed.asStateFlow()
    val feedback: Flow<PressFeedback> = feedbackQueue.receiveAsFlow()

    private data class Target(val demo: Boolean, val settings: Settings)

    /** A new link for each new connection; other settings do not touch it. */
    private val link: StateFlow<GameLink?> = settings
        .map { Target(it.demo, Settings(endpoint = it.endpoint, passphrase = it.passphrase)) }
        .distinctUntilChanged()
        .map { (demo, connection) ->
            when {
                demo -> DemoLink()
                connection.endpoint != null -> TelemetryClient(connection.endpoint, connection.passphrase)
                else -> null
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** On the main thread like every other change, so that none of them gets lost. */
    private val sharedPages = object : SharedPages {
        override suspend fun read() = withContext(Dispatchers.Main) { settings.value.layout.own to editing.value }

        override suspend fun replace(before: List<OwnPage>, after: List<OwnPage>) = withContext(Dispatchers.Main) {
            if (editing.value || settings.value.layout.own != before) return@withContext
            store.update { it.copy(layout = it.layout.copy(own = after)) }
            // The buttons may have moved under the finger.
            pageSwitchedAt = SystemClock.elapsedRealtime()
        }
    }

    /** Null in the demo, without a passphrase and when the player does not want to share. */
    private val wingView: StateFlow<WingViewLink?> = settings
        .map { now -> (now.endpoint?.host to now.passphrase).takeIf { now.shareLayout && !now.demo } }
        .distinctUntilChanged()
        .map { target ->
            val (host, passphrase) = target ?: return@map null
            if (host == null || passphrase == null) null else WingViewLink(host, passphrase, ownPages = sharedPages)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The panels WingView shows on the PC, or null without WingView. */
    val panelsOnPc: StateFlow<Set<PanelId>?> = wingView
        .flatMapLatest { it?.onPc ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val linkState: StateFlow<LinkState> = link
        .flatMapLatest { it?.state ?: flowOf(LinkState.Offline()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LinkState.Offline())
    val telemetry: StateFlow<Telemetry?> = link
        .flatMapLatest { it?.telemetry ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val actions: StateFlow<List<GameAction>?> = link
        .flatMapLatest { it?.actions ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Alerts for current values only: outdated ones must not keep ringing. */
    val alerts: StateFlow<Set<Alert>> = combine(telemetry, linkState) { values, state ->
        alertWatch.update(values.takeIf { state == LinkState.Online(stale = false) }, SystemClock.elapsedRealtime())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val page: StateFlow<PageKey> = combine(follower, settings) { now, settings ->
        // An own page may be gone by now.
        now.page.takeIf { it in settings.layout.keys } ?: DeckPage.FLIGHT
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DeckPage.FLIGHT)

    init {
        viewModelScope.launch(Dispatchers.IO) { banner.load() }
        viewModelScope.launch(Dispatchers.Default) {
            ringAlerts(alerts, settings.map { it.alertSound }, play = player::play)
        }
        viewModelScope.launch {
            combine(link, foreground, networkAllowed) { link, visible, allowed ->
                link.takeIf { visible && (allowed || it is DemoLink) }
            }.distinctUntilChanged().collectLatest { active ->
                if (active != null) launch(Dispatchers.Default) { active.run() }.join()
            }
        }
        viewModelScope.launch {
            combine(wingView, foreground, networkAllowed) { link, visible, allowed -> link.takeIf { visible && allowed } }
                .distinctUntilChanged()
                .collectLatest { active -> if (active != null) launch(Dispatchers.Default) { active.run() }.join() }
        }
        viewModelScope.launch {
            combine(telemetry.map(::suggestedPage).distinctUntilChanged(), settings.map { it.autoPage }.distinctUntilChanged(), editing) { page, auto, busy ->
                page.takeIf { auto && !busy }
            }.collect { suggestion ->
                val before = follower.value.page
                follower.update { it.suggest(suggestion) }
                if (follower.value.page != before) pageSwitchedAt = SystemClock.elapsedRealtime()
            }
        }
    }

    override fun onCleared() = player.release()

    /** The connection lives only while the app is on screen, to save battery. */
    fun setForeground(visible: Boolean) {
        foreground.value = visible
    }

    fun setLocalNetworkAllowed(allowed: Boolean) {
        networkAllowed.value = allowed
    }

    /** While true, the deck stays on its page. */
    fun setEditing(on: Boolean) {
        editing.value = on
    }

    fun openPage(page: PageKey) = follower.update { it.opened(page) }

    /** Adds an empty page of the player and opens it. */
    fun addPage(name: String) {
        val page = OwnPage(UUID.randomUUID().toString().take(8), name)
        change { it.copy(layout = it.layout.copy(own = it.layout.own + page)) }
        openPage(OwnKey(page.id))
    }

    fun retry() {
        link.value?.retryNow()
    }

    /** Sends one action. Only a press by the player may lead here. */
    fun press(action: String, holdMs: Int? = null) {
        // The page may have changed under the finger; that press was meant for another button.
        if (SystemClock.elapsedRealtime() - pageSwitchedAt < PAGE_SWITCH_GUARD_MS) return
        val target = link.value
        viewModelScope.launch {
            val result = target?.trigger(action, holdMs) ?: TriggerResult.NOT_CONNECTED
            feedbackQueue.trySend(PressFeedback(action, result))
        }
    }

    /** Looks for the game in the home network. It only offers addresses; the player decides to connect. */
    fun searchGame(port: String) {
        if (mutableSearch.value == GameSearch.Running) return
        mutableSearch.value = GameSearch.Running
        viewModelScope.launch(Dispatchers.IO) {
            val number = port.toIntOrNull()?.takeIf { it in 1024..65535 } ?: DEFAULT_PORT
            mutableSearch.value = GameSearch.Done(findGames(homeNetworkHosts(), number))
        }
    }

    /** Drops an old result, so that it does not overwrite an address typed later. */
    fun forgetSearch() {
        mutableSearch.update { if (it is GameSearch.Done) GameSearch.Idle else it }
    }

    fun change(change: (Settings) -> Settings) = store.update(change)

    fun chooseBanner(source: Uri) {
        viewModelScope.launch(Dispatchers.IO) { pictureRejected.value = !banner.choose(source) }
    }

    fun clearBanner() {
        pictureRejected.value = false
        viewModelScope.launch(Dispatchers.IO) { banner.clear() }
    }

    fun setDemo(on: Boolean) = store.update { it.copy(demo = on) }

    fun forgetConnection() = store.forget()

    /** Checks and saves what the player typed. An empty passphrase keeps the stored one. */
    fun connect(host: String, port: String, typedPassphrase: String): ConnectOutcome {
        val endpoint = when (val parsed = parseEndpoint(host, port)) {
            is Parsed.Bad -> return ConnectOutcome.Invalid(parsed.error)
            is Parsed.Ok -> parsed.value
        }
        val passphrase = when (val parsed = Passphrase.parse(typedPassphrase)) {
            is Parsed.Bad -> return ConnectOutcome.Invalid(parsed.error)
            is Parsed.Ok -> parsed.value
        }
        val unchanged = settings.value.let { !it.demo && it.endpoint == endpoint && (passphrase == null || it.passphrase == passphrase) }
        val stored = store.connect(endpoint, passphrase, typedPassphrase.takeIf { passphrase != null })
        if (unchanged) retry()
        return if (stored) ConnectOutcome.Saved else ConnectOutcome.NotStored
    }

    private companion object {
        const val PAGE_SWITCH_GUARD_MS = 400L
    }
}

sealed interface ConnectOutcome {
    data object Saved : ConnectOutcome
    data object NotStored : ConnectOutcome
    data class Invalid(val error: InputError) : ConnectOutcome
}
