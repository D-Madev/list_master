package ar.matias.listmaster.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ar.matias.listmaster.ListMasterApplication
import ar.matias.listmaster.R
import ar.matias.listmaster.data.BackupCodec
import ar.matias.listmaster.data.BackupException
import ar.matias.listmaster.data.Conexion
import ar.matias.listmaster.data.Recordatorios
import ar.matias.listmaster.data.RespaldoAuto
import ar.matias.listmaster.data.reminders.ReminderScheduler
import android.content.Intent
import ar.matias.listmaster.data.ThemeMode
import ar.matias.listmaster.data.sync.Descubrimiento
import ar.matias.listmaster.data.remote.WebSession
import ar.matias.listmaster.domain.SearchKind
import ar.matias.listmaster.domain.SearchResult
import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.domain.model.Priority
import ar.matias.listmaster.domain.model.ProjectFilter
import ar.matias.listmaster.domain.model.ProjectStatus
import ar.matias.listmaster.domain.model.TaskState
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Algo que se acaba de borrar y se puede recuperar tocando «Deshacer». */
data class UndoOffer(val message: String, val trashId: String)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application as ListMasterApplication
    private val repository = container.repository
    private val preferences = container.preferences

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val data: StateFlow<AppData> = repository.observeData()
        .onEach { _loaded.value = true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppData.EMPTY,
        )

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
    val showDoneTasks: StateFlow<Boolean> = preferences.showDoneTasks
    val showDoneListItems: StateFlow<Boolean> = preferences.showDoneListItems
    val showProjectCover: StateFlow<Boolean> = preferences.showProjectCover
    val projectFilter: StateFlow<ProjectFilter> = preferences.projectFilter

    val webSession: StateFlow<WebSession.Snapshot?> = container.webSession.snapshot

    // Conexión opcional con Segundo Cerebro
    val conexion: StateFlow<Conexion> = preferences.conexion
    val sincronizando: StateFlow<Boolean> = container.sincronizador.sincronizando
    private val _buscandoPc = MutableStateFlow(false)
    val buscandoPc: StateFlow<Boolean> = _buscandoPc.asStateFlow()
    private val _pcEncontradas = MutableStateFlow<List<String>>(emptyList())
    val pcEncontradas: StateFlow<List<String>> = _pcEncontradas.asStateFlow()

    val recordatorios: StateFlow<Recordatorios> = preferences.recordatorios
    val respaldoAuto: StateFlow<RespaldoAuto> = preferences.respaldoAuto

    val navigation = Navigator()

    private val _undo = MutableSharedFlow<UndoOffer>(extraBufferCapacity = 4)
    val undo: SharedFlow<UndoOffer> = _undo.asSharedFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        // Con una sesión web abierta, cada cambio hecho en el celular avisa al
        // navegador para que vuelva a leer.
        viewModelScope.launch {
            data.drop(1).collect { container.webSession.notifyLocalChange() }
        }
    }

    private fun offerUndo(message: String, trashId: String?) {
        if (trashId != null) _undo.tryEmit(UndoOffer(message, trashId))
    }

    fun undoDelete(trashId: String) {
        action { repository.restoreTrashEntry(trashId) }
    }

    // Recordatorios

    fun setRecordatorios(activos: Boolean, minutos: Int = recordatorios.value.minutos) {
        preferences.setRecordatorios(activos, minutos)
        ReminderScheduler.sync(getApplication(), activos, recordatorios.value.minutos)
    }

    // Respaldo automático

    fun elegirCarpetaRespaldo(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        preferences.configurarRespaldoAuto(activo = true, carpeta = uri.toString())
        respaldarAhora()
    }

    fun configurarRespaldoAuto(activo: Boolean = respaldoAuto.value.activo, conservar: Int = respaldoAuto.value.conservar) {
        preferences.configurarRespaldoAuto(activo = activo, conservar = conservar)
    }

    fun respaldarAhora() {
        viewModelScope.launch {
            val r = container.respaldoAutomatico.ejecutar(forzar = true)
            when {
                r == null -> notify("Elegí primero una carpeta para las copias.")
                r.isSuccess -> notify("Copia guardada: ${r.getOrNull()}")
                else -> notify("No se pudo guardar la copia: ${r.exceptionOrNull()?.message ?: "error desconocido"}")
            }
        }
    }

    fun notify(message: String) {
        _messages.tryEmit(message)
    }

    fun guardarConexion(url: String, token: String) = preferences.configurarConexion(url, token)

    fun activarConexion(activa: Boolean) {
        preferences.activarConexion(activa)
        if (activa) viewModelScope.launch { container.sincronizador.ahora() }
    }

    fun sincronizarAhora() {
        viewModelScope.launch {
            val r = container.sincronizador.ahora()
            notify(if (r.ok) "Sincronizado con Segundo Cerebro" else (r.error ?: "No se pudo sincronizar"))
        }
    }

    fun buscarPc() {
        if (_buscandoPc.value) return
        viewModelScope.launch {
            _buscandoPc.value = true
            val encontradas = Descubrimiento.buscar()
            _pcEncontradas.value = encontradas
            _buscandoPc.value = false
            if (encontradas.isEmpty()) {
                notify("No se encontró Segundo Cerebro en esta red. Revisá que la PC esté prendida y en el mismo Wi-Fi.")
            }
        }
    }

    /** Apaga la conexión y olvida el punto de sincronización. Los datos del celular no se tocan. */
    fun olvidarConexion() {
        viewModelScope.launch {
            preferences.activarConexion(false)
            preferences.reiniciarSync()
            container.syncAlmacen.borrarFotos()
            _pcEncontradas.value = emptyList()
            notify("Conexión olvidada. Tus datos siguen en este celular.")
        }
    }

    // Sesión web

    fun startWebSession(minutes: Int) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            // 0 (o menos) significa "sin límite": la sesión queda abierta hasta
            // que se cierre desde Ajustes.
            val durationMillis = if (minutes <= 0) 0L else minutes * 60_000L
            when (val result = container.webSession.start(durationMillis)) {
                is WebSession.Result.Failed -> {
                    _messages.emit(
                        context.getString(
                            if (result.reason == WebSession.Reason.NO_NETWORK) {
                                R.string.web_session_no_network
                            } else {
                                R.string.web_session_error
                            },
                        ),
                    )
                }

                is WebSession.Result.Started -> Unit
            }
        }
    }

    fun stopWebSession() {
        container.webSession.stop()
    }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _messages.emit(error.message?.takeIf { it.isNotBlank() } ?: "Algo salió mal.")
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun setShowDoneTasks(show: Boolean) {
        preferences.setShowDoneTasks(show)
    }

    fun setShowDoneListItems(show: Boolean) {
        preferences.setShowDoneListItems(show)
    }

    fun setShowProjectCover(show: Boolean) {
        preferences.setShowProjectCover(show)
    }

    fun setProjectFilter(filter: ProjectFilter) {
        preferences.setProjectFilter(filter)
    }

    // Respaldo

    fun exportTo(uri: Uri, onFinished: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val result = runCatching {
                val json = BackupCodec.encode(repository.snapshot())
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("No se pudo abrir el archivo.")
                    stream.use { output ->
                        output.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            result.onSuccess {
                val name = displayName(uri) ?: "el archivo"
                _messages.emit(context.getString(R.string.export_success, name))
                onFinished(true)
            }.onFailure {
                _messages.emit(context.getString(R.string.export_error))
                onFinished(false)
            }
        }
    }

    fun importFrom(uri: Uri, onFinished: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val result = runCatching {
                val text = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw BackupException("No se pudo leer el archivo.")
                    stream.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    }
                }
                val data = BackupCodec.decode(text)
                repository.replaceAll(data)
                data
            }
            result.onSuccess { data ->
                val empty = data.projects.isEmpty() && data.tasks.isEmpty() && data.lists.isEmpty()
                _messages.emit(
                    context.getString(
                        if (empty) R.string.import_empty_warning else R.string.import_success,
                    ),
                )
                onFinished(true)
            }.onFailure { error ->
                _messages.emit(
                    if (error is BackupException && !error.message.isNullOrBlank()) {
                        error.message!!
                    } else {
                        context.getString(R.string.import_error)
                    },
                )
                onFinished(false)
            }
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        val context = getApplication<Application>()
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
    }.getOrNull()

    // Navegación

    fun switchTab(screen: Screen) {
        navigation.switchTab(screen)
    }

    fun back() {
        navigation.pop()
    }

    fun openProject(projectId: String) {
        navigation.push(Screen.ProjectDetail(projectId))
    }

    fun newProject(parentId: String? = null) {
        navigation.push(Screen.ProjectForm(parentId = parentId))
    }

    fun editProject(projectId: String) {
        navigation.push(Screen.ProjectForm(parentId = null, projectId = projectId))
    }

    fun openList(listId: String) {
        navigation.push(Screen.ListDetail(listId))
    }

    /** Abre lo que se eligió en la búsqueda, con el detalle ya enfocado. */
    fun openSearchResult(result: SearchResult) {
        val current = data.value
        when (result.kind) {
            SearchKind.PROJECT -> navigation.push(Screen.ProjectDetail(result.id))
            SearchKind.LIST -> navigation.push(Screen.ListDetail(result.id))
            SearchKind.TASK -> {
                val task = current.tasks.firstOrNull { it.id == result.id } ?: return
                navigation.push(
                    Screen.ProjectDetail(
                        projectId = task.projectId,
                        focusTaskId = task.id,
                    ),
                )
            }

            SearchKind.ITEM -> {
                val list = current.lists.firstOrNull { list ->
                    list.items.any { it.id == result.id }
                } ?: return
                navigation.push(
                    Screen.ListDetail(
                        listId = list.id,
                        focusItemId = result.id,
                    ),
                )
            }
        }
    }

    fun newList(parentId: String? = null) {
        navigation.push(Screen.ListForm(parentId = parentId))
    }

    fun editList(listId: String) {
        navigation.push(Screen.ListForm(listId = listId))
    }

    fun openAgenda() {
        if (navigation.current != Screen.Agenda) navigation.push(Screen.Agenda)
    }

    /** Abre el proyecto de la tarea con ella enfocada. */
    fun openTask(task: ar.matias.listmaster.domain.model.Task) {
        navigation.push(Screen.ProjectDetail(projectId = task.projectId, focusTaskId = task.id))
    }

    fun openTrash() {
        navigation.push(Screen.Trash)
    }

    // Proyectos

    fun createProject(
        title: String,
        parentId: String?,
        status: ProjectStatus,
        priority: Priority?,
        icon: String?,
        description: String = "",
        cover: String? = null,
    ) {
        action {
            repository.createProject(
                title = title,
                parentId = parentId,
                status = status,
                priority = priority,
                icon = icon,
                description = description,
                cover = cover,
            )
            navigation.pop()
        }
    }

    fun updateProject(
        id: String,
        title: String,
        status: ProjectStatus,
        priority: Priority?,
        icon: String?,
        newParentId: String? = null,
        description: String = "",
        cover: String? = null,
    ) {
        action {
            val currentParentId = data.value.projects.firstOrNull { it.id == id }?.parentId
            if (currentParentId != newParentId) repository.moveProject(id, newParentId)
            repository.updateProject(id, title, status, priority, icon, description, cover)
            navigation.pop()
        }
    }

    fun setProjectStatus(id: String, status: ProjectStatus) {
        action { repository.setProjectStatus(id, status) }
    }

    fun setProjectPriority(id: String, priority: Priority?) {
        action { repository.setProjectPriority(id, priority) }
    }

    fun deleteProject(id: String) {
        action {
            val title = data.value.projects.firstOrNull { it.id == id }?.title.orEmpty()
            offerUndo("Proyecto «$title» eliminado", repository.deleteProject(id))
            navigation.popToRoot()
        }
    }

    // Tareas

    fun createTask(
        projectId: String,
        title: String,
        dueDate: LocalDate?,
        description: String = "",
        priority: Priority? = null,
        location: String = "",
        dependsOn: String? = null,
        state: TaskState = TaskState.PENDING,
        dependsOnProject: String? = null,
        dependsOnList: String? = null,
        onSaved: () -> Unit = {},
    ) {
        action {
            repository.createTask(
                projectId,
                title,
                dueDate,
                description,
                priority,
                location,
                dependsOn,
                state,
                dependsOnProject,
                dependsOnList,
            )
            onSaved()
        }
    }

    fun updateTask(
        id: String,
        title: String,
        dueDate: LocalDate?,
        description: String = "",
        priority: Priority? = null,
        newProjectId: String? = null,
        location: String = "",
        dependsOn: String? = null,
        state: TaskState = TaskState.PENDING,
        dependsOnProject: String? = null,
        dependsOnList: String? = null,
        onSaved: () -> Unit = {},
    ) {
        action {
            repository.updateTask(
                id,
                title,
                dueDate,
                description,
                priority,
                newProjectId,
                location,
                dependsOn,
                state,
                dependsOnProject,
                dependsOnList,
            )
            onSaved()
        }
    }

    fun setTaskDone(id: String, done: Boolean) {
        action { repository.setTaskDone(id, done) }
    }

    fun deleteTask(id: String) {
        action {
            val title = data.value.tasks.firstOrNull { it.id == id }?.title.orEmpty()
            offerUndo("Tarea «$title» eliminada", repository.deleteTask(id))
        }
    }

    // Listas

    fun createList(title: String, projectId: String?, parentId: String? = null) {
        action {
            repository.createList(title, projectId, parentId)
            navigation.pop()
        }
    }

    fun updateList(id: String, title: String, projectId: String?, newParentId: String?) {
        action {
            val currentParentId = data.value.lists.firstOrNull { it.id == id }?.parentId
            if (currentParentId != newParentId) repository.moveList(id, newParentId)
            repository.updateList(id, title, projectId)
            navigation.pop()
        }
    }

    fun deleteList(id: String) {
        action {
            val title = data.value.lists.firstOrNull { it.id == id }?.title.orEmpty()
            offerUndo("Lista «$title» eliminada", repository.deleteList(id))
            navigation.popToRoot()
        }
    }

    fun addListItem(listId: String, title: String) {
        action { repository.addListItem(listId, title) }
    }

    fun setListItemDone(id: String, done: Boolean) {
        action { repository.setListItemDone(id, done) }
    }

    fun updateListItemTitle(id: String, title: String) {
        action { repository.updateListItemTitle(id, title) }
    }

    fun deleteListItem(id: String) {
        action {
            val title = data.value.lists.flatMap { it.items }.firstOrNull { it.id == id }?.title.orEmpty()
            offerUndo("Ítem «$title» eliminado", repository.deleteListItem(id))
        }
    }

    fun reorderListItems(listId: String, orderedIds: List<String>) {
        action { repository.reorderListChildren(listId, orderedIds) }
    }

    fun moveListItemToList(itemId: String, targetListId: String) {
        action {
            val target = data.value.lists.firstOrNull { it.id == targetListId }
            repository.moveItemToList(itemId, targetListId)
            if (target != null) notify("Ítem movido a «${target.title}».")
        }
    }

    // Papelera

    fun restoreTrashEntry(id: String) {
        action {
            repository.restoreTrashEntry(id)
            notify("Restaurado. Volvió a donde estaba.")
        }
    }

    fun deleteTrashEntry(id: String) {
        action { repository.deleteTrashEntry(id) }
    }

    fun emptyTrash() {
        action {
            repository.emptyTrash()
            notify("Papelera vacía.")
        }
    }
}
