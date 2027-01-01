package ar.matias.listmaster.data

import android.content.Context
import ar.matias.listmaster.data.sync.PreferenciasSync
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.ProjectFilter
import ar.matias.listmaster.domain.model.ProjectStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

/** Conexión opcional con Segundo Cerebro. Apagada por defecto: sin ella la app no usa la red. */
data class Conexion(
    val activa: Boolean = false,
    val url: String = "",
    val token: String = "",
    val rev: Int = 0,
    val ultimaSync: String? = null,
    val ultimoError: String? = null,
)

/** Aviso diario de lo que vence hoy y lo atrasado. [minutos] es la hora del día (9:00 = 540). */
data class Recordatorios(
    val activos: Boolean = false,
    val minutos: Int = 9 * 60,
)

/** Copia automática del respaldo a una carpeta que elige el usuario. */
data class RespaldoAuto(
    val activo: Boolean = false,
    /** Uri de la carpeta (selector del sistema). Null = todavía no eligió. */
    val carpeta: String? = null,
    val conservar: Int = 5,
    val ultimo: String? = null,
    val error: String? = null,
)

class AppPreferences(context: Context) : PreferenciasSync {

    private val preferences = context.applicationContext.getSharedPreferences(
        "list_master_settings",
        Context.MODE_PRIVATE,
    )

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _showDoneTasks = MutableStateFlow(preferences.getBoolean(KEY_SHOW_DONE, false))

    /** Si las tareas hechas se ven dentro de los proyectos. Por defecto, ocultas. */
    val showDoneTasks: StateFlow<Boolean> = _showDoneTasks.asStateFlow()

    private val _showDoneListItems =
        MutableStateFlow(preferences.getBoolean(KEY_SHOW_DONE_LIST_ITEMS, false))

    /** Si los ítems tildados se ven dentro de las listas. Por defecto, ocultos, igual que en los proyectos. */
    val showDoneListItems: StateFlow<Boolean> = _showDoneListItems.asStateFlow()

    private val _showProjectCover =
        MutableStateFlow(preferences.getBoolean(KEY_SHOW_PROJECT_COVER, true))

    /** Si la portada se ve al abrir un proyecto. Por defecto, visible. */
    val showProjectCover: StateFlow<Boolean> = _showProjectCover.asStateFlow()

    private val _projectFilter = MutableStateFlow(loadProjectFilter())
    val projectFilter: StateFlow<ProjectFilter> = _projectFilter.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setShowDoneTasks(show: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_DONE, show).apply()
        _showDoneTasks.value = show
    }

    fun setShowDoneListItems(show: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_DONE_LIST_ITEMS, show).apply()
        _showDoneListItems.value = show
    }

    fun setShowProjectCover(show: Boolean) {
        preferences.edit().putBoolean(KEY_SHOW_PROJECT_COVER, show).apply()
        _showProjectCover.value = show
    }

    fun setProjectFilter(filter: ProjectFilter) {
        preferences.edit()
            .putStringSet(KEY_FILTER_STATUSES, filter.statuses.map { it.storedValue }.toSet())
            .putStringSet(
                KEY_FILTER_PRIORITIES,
                filter.priorities.map { it?.storedValue ?: NO_PRIORITY }.toSet(),
            )
            .apply()
        _projectFilter.value = filter
    }

    private val _conexion = MutableStateFlow(cargarConexion())
    val conexion: StateFlow<Conexion> = _conexion.asStateFlow()

    fun configurarConexion(url: String, token: String) {
        val limpia = normalizarUrl(url)
        preferences.edit().putString(KEY_SYNC_URL, limpia).putString(KEY_SYNC_TOKEN, token.trim()).apply()
        _conexion.value = _conexion.value.copy(url = limpia, token = token.trim())
    }

    fun activarConexion(activa: Boolean) {
        preferences.edit().putBoolean(KEY_SYNC_ACTIVA, activa).apply()
        _conexion.value = _conexion.value.copy(activa = activa)
    }

    fun guardarEstadoSync(rev: Int, ultimaSync: String?, error: String?) {
        preferences.edit()
            .putInt(KEY_SYNC_REV, rev)
            .putString(KEY_SYNC_ULTIMA, ultimaSync)
            .putString(KEY_SYNC_ERROR, error)
            .apply()
        _conexion.value = _conexion.value.copy(rev = rev, ultimaSync = ultimaSync, ultimoError = error)
    }

    /** Olvida hasta dónde se había sincronizado (al desconectar): la próxima vez se compara todo. */
    fun reiniciarSync() = guardarEstadoSync(0, null, null)

    private val _recordatorios = MutableStateFlow(
        Recordatorios(
            activos = preferences.getBoolean(KEY_REMINDERS_ON, false),
            minutos = preferences.getInt(KEY_REMINDERS_MINUTES, 9 * 60),
        ),
    )
    val recordatorios: StateFlow<Recordatorios> = _recordatorios.asStateFlow()

    fun setRecordatorios(activos: Boolean, minutos: Int = _recordatorios.value.minutos) {
        preferences.edit()
            .putBoolean(KEY_REMINDERS_ON, activos)
            .putInt(KEY_REMINDERS_MINUTES, minutos.coerceIn(0, 24 * 60 - 1))
            .apply()
        _recordatorios.value = Recordatorios(activos, minutos.coerceIn(0, 24 * 60 - 1))
    }

    private val _respaldoAuto = MutableStateFlow(cargarRespaldoAuto())
    val respaldoAuto: StateFlow<RespaldoAuto> = _respaldoAuto.asStateFlow()

    fun configurarRespaldoAuto(activo: Boolean = _respaldoAuto.value.activo, carpeta: String? = _respaldoAuto.value.carpeta, conservar: Int = _respaldoAuto.value.conservar) {
        preferences.edit()
            .putBoolean(KEY_BACKUP_ON, activo)
            .putString(KEY_BACKUP_FOLDER, carpeta)
            .putInt(KEY_BACKUP_KEEP, conservar)
            .apply()
        _respaldoAuto.value = _respaldoAuto.value.copy(activo = activo, carpeta = carpeta, conservar = conservar)
    }

    fun guardarEstadoRespaldoAuto(ultimo: String?, error: String?) {
        preferences.edit().putString(KEY_BACKUP_LAST, ultimo).putString(KEY_BACKUP_ERROR, error).apply()
        _respaldoAuto.value = _respaldoAuto.value.copy(ultimo = ultimo, error = error)
    }

    private fun cargarRespaldoAuto() = RespaldoAuto(
        activo = preferences.getBoolean(KEY_BACKUP_ON, false),
        carpeta = preferences.getString(KEY_BACKUP_FOLDER, null),
        conservar = preferences.getInt(KEY_BACKUP_KEEP, 5),
        ultimo = preferences.getString(KEY_BACKUP_LAST, null),
        error = preferences.getString(KEY_BACKUP_ERROR, null),
    )

    // --- preferencias que viajan a Segundo Cerebro (PreferenciasSync) -------

    override fun leer(): Map<String, String> {
        val salida = linkedMapOf<String, String>()
        for (clave in CLAVES_SYNC) {
            if (!preferences.contains(clave)) continue
            when (clave) {
                KEY_SHOW_DONE, KEY_SHOW_DONE_LIST_ITEMS, KEY_SHOW_PROJECT_COVER ->
                    salida[clave] = preferences.getBoolean(
                        clave,
                        clave == KEY_SHOW_PROJECT_COVER,
                    ).toString()
                else -> preferences.getStringSet(clave, null)?.let {
                    salida[clave] = gson.toJson(it.sorted())
                }
            }
        }
        return salida
    }

    override fun escribir(clave: String, valor: String) {
        when (clave) {
            KEY_SHOW_DONE -> setShowDoneTasks(valor.toBoolean())
            KEY_SHOW_DONE_LIST_ITEMS -> setShowDoneListItems(valor.toBoolean())
            KEY_SHOW_PROJECT_COVER -> setShowProjectCover(valor.toBoolean())
            KEY_FILTER_STATUSES, KEY_FILTER_PRIORITIES -> {
                val conjunto = runCatching {
                    gson.fromJson<List<String>>(valor, object : TypeToken<List<String>>() {}.type)
                }.getOrNull()?.toSet() ?: return
                preferences.edit().putStringSet(clave, conjunto).apply()
                _projectFilter.value = loadProjectFilter()
            }
        }
    }

    private fun cargarConexion() = Conexion(
        activa = preferences.getBoolean(KEY_SYNC_ACTIVA, false),
        url = preferences.getString(KEY_SYNC_URL, "").orEmpty(),
        token = preferences.getString(KEY_SYNC_TOKEN, "").orEmpty(),
        rev = preferences.getInt(KEY_SYNC_REV, 0),
        ultimaSync = preferences.getString(KEY_SYNC_ULTIMA, null),
        ultimoError = preferences.getString(KEY_SYNC_ERROR, null),
    )

    private fun loadThemeMode(): ThemeMode {
        val stored = preferences.getString(KEY_THEME, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(stored) }.getOrDefault(ThemeMode.SYSTEM)
    }

    private fun loadProjectFilter(): ProjectFilter {
        val statuses = preferences.getStringSet(KEY_FILTER_STATUSES, null)
            ?.mapNotNull(ProjectStatus::fromStored)
            ?.toSet()
            ?: ProjectFilter.DEFAULT_STATUSES
        val priorities = preferences.getStringSet(KEY_FILTER_PRIORITIES, null)
            ?.map { if (it == NO_PRIORITY) null else Priority.fromStored(it) }
            ?.toSet()
            ?: ProjectFilter.ALL_PRIORITIES
        return ProjectFilter(statuses = statuses, priorities = priorities)
    }

    companion object {
        /** `192.168.1.20` → `http://192.168.1.20:8420`; respeta esquema y puerto si ya vienen. */
        fun normalizarUrl(crudo: String): String {
            var url = crudo.trim().trimEnd('/')
            if (url.isEmpty()) return ""
            if (!url.contains("://")) url = "http://$url"
            val sinEsquema = url.substringAfter("://")
            val autoridad = sinEsquema.substringBefore('/')
            if (!autoridad.contains(':') && url.startsWith("http://")) url += ":8420"
            return url
        }

        private val gson = Gson()
        private val CLAVES_SYNC = listOf(
            "show_done_tasks", "show_done_list_items", "show_project_cover",
            "filter_statuses", "filter_priorities",
        )
        private const val KEY_SYNC_ACTIVA = "sync_activa"
        private const val KEY_SYNC_URL = "sync_url"
        private const val KEY_SYNC_TOKEN = "sync_token"
        private const val KEY_SYNC_REV = "sync_rev"
        private const val KEY_SYNC_ULTIMA = "sync_ultima"
        private const val KEY_SYNC_ERROR = "sync_error"
        const val KEY_THEME = "theme_mode"
        const val KEY_SHOW_DONE = "show_done_tasks"
        const val KEY_SHOW_DONE_LIST_ITEMS = "show_done_list_items"
        const val KEY_SHOW_PROJECT_COVER = "show_project_cover"
        const val KEY_FILTER_STATUSES = "filter_statuses"
        const val KEY_FILTER_PRIORITIES = "filter_priorities"
        private const val KEY_REMINDERS_ON = "reminders_on"
        private const val KEY_REMINDERS_MINUTES = "reminders_minutes"
        private const val KEY_BACKUP_ON = "auto_backup_on"
        private const val KEY_BACKUP_FOLDER = "auto_backup_folder"
        private const val KEY_BACKUP_KEEP = "auto_backup_keep"
        private const val KEY_BACKUP_LAST = "auto_backup_last"
        private const val KEY_BACKUP_ERROR = "auto_backup_error"
        const val NO_PRIORITY = "_ninguna"
    }
}
