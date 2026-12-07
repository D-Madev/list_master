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

private fun isCombiningMark(codePoint: Int): Boolean {
    val type = Character.getType(codePoint)
    return type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt()
}

/**
 * Minúsculas y sin acentos, conservando un mapa al texto original. Trabaja por
 * code point y sólo normaliza lo que no es ASCII: normalizar y compilar una
 * expresión por carácter hacía que la búsqueda se sintiera pesada al escribir.
 */
private fun foldWithMap(text: String): Pair<String, List<Int>> {
    val folded = StringBuilder(text.length)
    val map = ArrayList<Int>(text.length)
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        if (codePoint < 128) {
            folded.append(codePoint.toChar().lowercaseChar())
            map.add(index)
        } else {
            val chunk = Normalizer.normalize(
                String(Character.toChars(codePoint)),
                Normalizer.Form.NFD,
            )
            var cursor = 0
            while (cursor < chunk.length) {
                val part = chunk.codePointAt(cursor)
                if (!isCombiningMark(part)) {
                    String(Character.toChars(part)).lowercase().forEach { lowered ->
                        folded.append(lowered)
                        map.add(index)
                    }
                }
                cursor += Character.charCount(part)
            }
        }
        index += Character.charCount(codePoint)
    }
    return folded.toString() to map
}

fun foldText(text: String): String = foldWithMap(text).first

/** 0 = exacto, 1 = empieza igual, 2 = empieza una palabra, 3 = aparece. */
private fun startsWord(title: String, needle: String): Boolean {
    var index = title.indexOf(needle)
    while (index >= 0) {
        if (index == 0) return true
        val previous = title[index - 1]
        if (previous.isWhitespace() || previous == '-' || previous == '_' || previous == '/') {
            return true
        }
        index = title.indexOf(needle, index + 1)
    }
    return false
}

private fun scoreFolded(title: String, needle: String): Int {
    if (needle.isEmpty()) return Int.MAX_VALUE
    if (title == needle) return 0
    if (title.startsWith(needle)) return 1
    if (startsWord(title, needle)) return 2
    if (title.contains(needle)) return 3
    return Int.MAX_VALUE
}

fun searchScore(text: String, query: String): Int {
    val title = foldText(text).trim()
    val needle = foldText(query).trim()
    return scoreFolded(title, needle)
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

private data class SearchEntry(
    val kind: SearchKind,
    val id: String,
    val parentId: String?,
    val title: String,
    val foldedTitle: String,
    val segments: List<SearchSegment>,
)

/**
 * Índice armado una sola vez por versión de los datos. Al escribir sólo se
 * recorre y se puntúa; títulos, caminos y normalización ya están listos.
 */
class SearchIndex private constructor(
    private val entries: List<SearchEntry>,
) {
    fun search(query: String, limit: Int = 12): List<SearchResult> {
        val needle = foldText(query).trim()
        if (needle.isEmpty()) return emptyList()
        val matches = ArrayList<ScoredEntry>()
        for (entry in entries) {
            val score = scoreFolded(entry.foldedTitle, needle)
            if (score != Int.MAX_VALUE) matches.add(ScoredEntry(entry, score))
        }
        return matches
            .sortedWith(
                compareBy<ScoredEntry>(
                    { it.score },
                    { it.entry.kind.order },
                    { it.entry.foldedTitle },
                ),
            )
            .take(limit)
            .map { scored ->
                val entry = scored.entry
                SearchResult(
                    kind = entry.kind,
                    id = entry.id,
                    parentId = entry.parentId,
                    title = entry.title,
                    segments = entry.segments,
                    score = scored.score,
                )
            }
    }

    private data class ScoredEntry(val entry: SearchEntry, val score: Int)

    companion object {
        fun build(data: AppData): SearchIndex {
            val projectIndex = data.projects.associateBy { it.id }
            val listIndex = data.lists.associateBy { it.id }
            val entries = ArrayList<SearchEntry>()

            data.projects.forEach { project ->
                entries.add(
                    SearchEntry(
                        kind = SearchKind.PROJECT,
                        id = project.id,
                        parentId = null,
                        title = project.title,
                        foldedTitle = foldText(project.title).trim(),
                        segments = projectSegments(project, projectIndex),
                    ),
                )
            }

            data.lists.forEach { list ->
                entries.add(
                    SearchEntry(
                        kind = SearchKind.LIST,
                        id = list.id,
                        parentId = null,
                        title = list.title,
                        foldedTitle = foldText(list.title).trim(),
                        segments = listSegments(list, listIndex),
                    ),
                )
            }

            data.tasks.forEach { task ->
                val project = projectIndex[task.projectId] ?: return@forEach
                entries.add(
                    SearchEntry(
                        kind = SearchKind.TASK,
                        id = task.id,
                        parentId = project.id,
                        title = task.title,
                        foldedTitle = foldText(task.title).trim(),
                        segments = projectSegments(project, projectIndex, value = false) +
                            SearchSegment(label = "Tarea") +
                            SearchSegment(text = task.title, value = true),
                    ),
                )
            }

            data.lists.forEach { list ->
                list.items.forEach { item: ListItem ->
                    entries.add(
                        SearchEntry(
                            kind = SearchKind.ITEM,
                            id = item.id,
                            parentId = list.id,
                            title = item.title,
                            foldedTitle = foldText(item.title).trim(),
                            segments = listSegments(list, listIndex, value = false) +
                                SearchSegment(label = "Ítem") +
                                SearchSegment(text = item.title, value = true),
                        ),
                    )
                }
            }

            return SearchIndex(entries)
        }
    }
}

fun buildSearchIndex(data: AppData): SearchIndex = SearchIndex.build(data)

/**
 * Búsqueda sobre proyectos, listas, tareas e ítems. Mantiene la API simple
 * para tests y llamadas sueltas; la UI reutiliza el índice para no recalcular
 * todo en cada tecla.
 */
fun buildSearchResults(data: AppData, query: String, limit: Int = 12): List<SearchResult> =
    buildSearchIndex(data).search(query, limit)

/** Resultado de búsqueda que se puede abrir aunque la tarea o ítem no exista. */
fun SearchResult.foundTask(data: AppData): Task? =
    if (kind == SearchKind.TASK) data.tasks.firstOrNull { it.id == id } else null
