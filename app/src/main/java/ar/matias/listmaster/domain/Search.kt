package ar.matias.listmaster.domain

import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.domain.model.ListItem
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task
import ar.matias.listmaster.domain.model.TaskList
import java.text.Normalizer

/** Qué se encontró y cómo se llega hasta eso. */
enum class SearchKind(val order: Int) {
    PROJECT(0),
    LIST(1),
    TASK(2),
    ITEM(3),
}

/** Un tramo del camino: una etiqueta fija ("Proyecto") o un texto con valor. */
data class SearchSegment(
    val label: String? = null,
    val text: String = "",
    val value: Boolean = false,
)

data class SearchResult(
    val kind: SearchKind,
    val id: String,
    val parentId: String?,
    val title: String,
    val segments: List<SearchSegment>,
    val score: Int,
)

/** Minúsculas y sin acentos, conservando un mapa al texto original. */
private fun foldWithMap(text: String): Pair<String, List<Int>> {
    val source = text
    val folded = StringBuilder()
    val map = ArrayList<Int>(source.length)
    source.forEachIndexed { index, character ->
        val chunk = Normalizer.normalize(character.toString(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
        chunk.forEach { part ->
            folded.append(part)
            map.add(index)
        }
    }
    return folded.toString() to map
}

fun foldText(text: String): String = foldWithMap(text).first

/** 0 = exacto, 1 = empieza igual, 2 = empieza una palabra, 3 = aparece. */
fun searchScore(text: String, query: String): Int {
    val title = foldText(text).trim()
    val needle = foldText(query).trim()
    if (needle.isEmpty()) return Int.MAX_VALUE
    if (title == needle) return 0
    if (title.startsWith(needle)) return 1
    if (title.split(Regex("[\\s\\-_/]+")).any { it.startsWith(needle) }) return 2
    if (title.contains(needle)) return 3
    return Int.MAX_VALUE
}

/**
 * Posiciones (en el texto original) donde aparece la consulta, ignorando
 * mayúsculas y acentos. La UI las usa para resaltar sin romper el texto.
 */
fun matchRanges(text: String, query: String): List<IntRange> {
    val needle = foldText(query).trim()
    if (needle.isEmpty()) return emptyList()
    val (folded, map) = foldWithMap(text)
    val ranges = mutableListOf<IntRange>()
    var from = 0
    while (from <= folded.length) {
        val at = folded.indexOf(needle, from)
        if (at < 0) break
        val start = map.getOrNull(at) ?: break
        val end = (map.getOrNull(at + needle.length - 1) ?: start) + 1
        if (end > start) ranges.add(start until end)
        from = at + needle.length
    }
    return ranges
}

private fun ancestorsOf(id: String?, parentOf: (String) -> String?): List<String> {
    val chain = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    var current = id
    while (current != null && seen.add(current)) {
        chain.add(0, current)
        current = parentOf(current)
    }
    return chain
}

private fun projectSegments(
    project: Project,
    projects: Map<String, Project>,
    value: Boolean = true,
): List<SearchSegment> {
    val segments = mutableListOf(SearchSegment(label = "Proyecto"))
    ancestorsOf(project.parentId) { id -> projects[id]?.parentId }.forEach { id ->
        projects[id]?.let { segments.add(SearchSegment(text = it.title)) }
    }
    segments.add(SearchSegment(text = project.title, value = value))
    return segments
}

private fun listSegments(
    list: TaskList,
    lists: Map<String, TaskList>,
    value: Boolean = true,
): List<SearchSegment> {
    val segments = mutableListOf(SearchSegment(label = "Lista"))
    ancestorsOf(list.parentId) { id -> lists[id]?.parentId }.forEach { id ->
        lists[id]?.let { segments.add(SearchSegment(text = it.title)) }
    }
    segments.add(SearchSegment(text = list.title, value = value))
    return segments
}

/**
 * Busca en proyectos, listas, tareas e ítems. El límite es visual; la pantalla
 * vuelve a calcular cuando se sigue escribiendo. El orden prioriza la calidad
 * de la coincidencia y después el tipo (proyectos antes que tareas).
 */
fun buildSearchResults(data: AppData, query: String, limit: Int = 12): List<SearchResult> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    val projectIndex = data.projects.associateBy { it.id }
    val listIndex = data.lists.associateBy { it.id }
    val results = mutableListOf<SearchResult>()

    data.projects.forEach { project ->
        val score = searchScore(project.title, needle)
        if (score == Int.MAX_VALUE) return@forEach
        results.add(
            SearchResult(
                kind = SearchKind.PROJECT,
                id = project.id,
                parentId = null,
                title = project.title,
                segments = projectSegments(project, projectIndex),
                score = score,
            ),
        )
    }

    data.lists.forEach { list ->
        val score = searchScore(list.title, needle)
        if (score == Int.MAX_VALUE) return@forEach
        results.add(
            SearchResult(
                kind = SearchKind.LIST,
                id = list.id,
                parentId = null,
                title = list.title,
                segments = listSegments(list, listIndex),
                score = score,
            ),
        )
    }

    data.tasks.forEach { task ->
        val score = searchScore(task.title, needle)
        if (score == Int.MAX_VALUE) return@forEach
        val project = projectIndex[task.projectId] ?: return@forEach
        results.add(
            SearchResult(
                kind = SearchKind.TASK,
                id = task.id,
                parentId = project.id,
                title = task.title,
                segments = projectSegments(project, projectIndex, value = false) +
                    SearchSegment(label = "Tarea") +
                    SearchSegment(text = task.title, value = true),
                score = score,
            ),
        )
    }

    data.lists.forEach { list ->
        list.items.forEach { item: ListItem ->
            val score = searchScore(item.title, needle)
            if (score == Int.MAX_VALUE) return@forEach
            results.add(
                SearchResult(
                    kind = SearchKind.ITEM,
                    id = item.id,
                    parentId = list.id,
                    title = item.title,
                    segments = listSegments(list, listIndex, value = false) +
                        SearchSegment(label = "Ítem") +
                        SearchSegment(text = item.title, value = true),
                    score = score,
                ),
            )
        }
    }

    return results
        .sortedWith(
            compareBy<SearchResult>(
                { it.score },
                { it.kind.order },
                { foldText(it.title) },
            ),
        )
        .take(limit)
}

/** Resultado de búsqueda que se puede abrir aunque la tarea o ítem no exista. */
fun SearchResult.foundTask(data: AppData): Task? =
    if (kind == SearchKind.TASK) data.tasks.firstOrNull { it.id == id } else null
