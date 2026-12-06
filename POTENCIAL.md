# List Master — Análisis de Potencial y Mejora Continuada

*Version: 2.6.0 — Agosto 2026*

> *Este documento lista oportunidades de mejora, extensiones y refactoring para la versión actual y futuras iteraciones. No son errores críticos; la versión 2.6.0 está funcional y lista para publicar.*

---

## 1. Introducción

El presente análisis surgió a partir de una revisión exhaustiva del código implementado en la versión 2.6.0, que incluye:

- Objetivo de proyecto (`description`) en Android y PWA.
- Dependencias entre tareas (`dependsOn`) con validación de ciclos y bloqueo en ambas plataformas.
- UI rediseñada para escritorio (layout 2 columnas, prioridad `<select>`).
- Atajo de edición `F2` en PWA.
- Migración Room v8, mappers, backup codec y tests integrales.

Este documento sugiere mejoras para llevar la app al siguiente nivel, organizadas por categoría y prioridad.

---

## 2. UI / UX y Flujos de Trabajo

| # | Mejoras propuestas | Impacto | Comentario |
|---|---|---|---|
| 1 | **Indicadores de bloqueo en listas** — Agregar un ícono de candado pequeño en los ítems de tarea en `PendingScreen` y `ProjectDetailScreen` cuando están bloqueados, y un subtítulo "Bloqueado" si corresponde. | Alta | El usuario sabe al instante por qué no puede completar la tarea. Reutiliza `TaskDependencies.blockedBy` ya implementado. |
| 2 | **Vista "Quién depende de mí"** — Nueva sección en el detalle de tarea que muestra qué otras tareas dependen de esta (transitivo). Usar `TaskDependencies.wouldCreateCycle` al revés para construir el grafo. | Media | Valor agregado para entender el efecto en cadena de completar/borrar una tarea. |
| 3 | **Selector de dependencia con búsqueda reciente** — Recordar las últimas 3–5 búsquedas en `TaskDependencyPickerSheet` usando `remember` con `mutableStateOf`. | Media | Reduce el esfuerzo de encontrar tareas repetidas. |
| 4 | **Validación preventiva al guardar** — Deshabilitar el botón "Guardar" en `TaskFormSheet` cuando `dependsOn` apunta a una tarea incompleta, con un tooltip explicativo. | Alta | Evita la frustración de completar el formulario y que den error al guardar. |
| 5 | **Contador de dependencias en el proyecto** — En `ProjectDetailScreen`, debajo del árbol: "X tareas bloqueadas / Y total con dependencias". | Media | Health check rápido del proyecto. |
| 6 | **Estado "Sin dependencia" explícito** — Cuando `dependsOn = null`, mostrar "Esta tarea no tiene dependencias" como línea de ayuda bajo el selector. | Baja | Claridad para usuarios nuevos. |
| 7 | **Navegación por teclado en pickers** — Flechas ↑/↓ para navegar entre opciones en `TaskDependencyPickerSheet`, y `Enter` para seleccionar. | Alta | Power users y accesibilidad. Requiere manejar `keyEvent` en el composable. |
| 8 | **Empty state en objective** — Si el proyecto tiene `description = ""`, mostrar "Objetivo no definido" en lugar de vacío en el listado. | Baja | Consistencia visual en listados. |
| 9 | **Confirmación al borrar tarea con dependientes** — Al `deleteTask`, si hay tareas que dependen de ella, preguntar: "Esto desbloqueará a Z tareas. ¿Continuar?". | Alta | Previene borrados accidentales con efecto en cadena. |
| 10 | **Mejoras en el formulario "Nueva Tarea" desktop** — Añadir ayuda inline bajo cada campo (ej: al lado de `dependsOn`, un texto "Selecciona una tarea que debas completar antes"). | Baja | Pequeños detalles que mejoran la primera experiencia. |

---

## 3. Validación y Lógica de Negocio

| # | Mejoras propuestas | Impacto | Comentario |
|---|---|---|---|
| 11 | **Validación de dependencia cruzada en importación** — En `BackupCodec`, al decodificar, verificar que ninguna dependencia cruce proyectos si el JSON viene de otra fuente (ya hay validación de ciclos, pero se podría endurecer con mensajes más específicos). | Media | Robustez en importaciones mixtas (Android ↔ PWA). |
| 12 | **Limpieza automática de dependencias órfanas al sincronizar** — Agregar un job `runBlocking { repository.clearOrphanDependencies() }` al `onResume` de `MainActivity` o en `Settings → Reconstruir datos`. | Baja | Datos limpios si el usuario usa varias fuentes o restaura backups antiguos. |
| 13 | **Regla de "máxima prioridad para depender"** — Opcional: en `ListMasterRepository.updateTask`, rechazar `dependsOn` si la tarea dependiente tiene `priority = null` y la previa tiene `priority = HIGH`. Configurable en `Preferences`. | Baja | Regla de negocio opcional; si no se aprueba, queda como comentario en el código. |
| 14 | **Historial de cambios de dependencia** — Guardar en `BackupCodec` una versión mínima de grafo de dependencias para poder "deshacer" cambios recientes. | Baja | Feature avanzado; requeriría columna/tabla adicional o versión mayor del formato JSON. |
| 15 | **Validación de "auto-bloqueo" circular al mover proyectos** — Si se mueve un proyecto que es `parentId` de tareas con `dependsOn`, validar y avisar. | Media | Evita que el usuario "rompa" su árbol al reestructurar proyectos. |
| 16 | **Regla de "máximo profundidad de dependencia"** — Opcional: limitar la cadena de dependencias (ej: no permitir que A dependa de B y B de C y C de A, aunque `wouldCreateCycle` ya lo evite a nivel de par). | Baja | Caso extremo; ya está cubierto por el ciclo detector, pero podría limitarse a N niveles. |

---

## 4. Tests y Cobertura

| # | Mejoras propuestas | Impacto | Comentario |
|---|---|---|---|
| 17 | **Tests de ciclos parciales** — Agregar tests que verifiquen que `wouldCreateCycle` detecte ciclos que involucran solo 2 de 3 tareas en una cadena larga (no solo ciclos completos). | Alta | Seguridad contra regresiones en el algoritmo de detección. |
| 18 | **Test de dependencias cruzadas de lista** — Probar que `dependsOn` de una tarea en `List A` puede apuntar a tarea en `Project B` y que la validación funciona. | Alta | Cubre el caso "de cualquier proyecto o lista" que es el requisito principal. |
| 19 | **Test de limpieza en borrado en cascada** — Testear que `deleteProject` + `clearOrphanDependencies` no deje `dependsOn = "algún-uuid-falso"` en la base. | Alta | Previene basura en la base de datos si el usuario borra proyectos. |
| 20 | **Test de combinación de prioridad + dependencia** — Verificar que las tareas bloqueadas respetan el order `TaskOrder` (priority first, then age). | Baja | Consistencia lógica; opcional si el orden actual ya es el esperado. |
| 21 | **Test de import/export con dependencias** — Cycle tests: export data con dependencias → import → validar que se mantienen o falla con mensaje claro. | Alta | End-to-end confidence para el formato JSON español. |

---

## 5. Performance y Escala

| # | Mejoras propuestas | Impacto | Comentario |
|---|---|---|---|
| 22 | **Memoización del `blockedBy` en `ProjectDetailScreen`** — Actualmente se calcula en `buildDetailRows` por fila. Considerar `StateFlow` o `LiveData` que recalcule solo cuando cambian las tareas proyecto. | Media | Si hay cientos de tareas, evita recomputes innecesarios en el LazyColumn. |
| 23 | **Paginación o load más en PendingScreen** — Si el usuario tiene miles de tareas, considerar `PagingSource` de Room en lugar de cargar todo en memoria. | Alta | Escalabilidad a largo plazo; requiere arquitecturar el `ViewModel` con `PagingData`. |
| 24 | **Cacheo de `TaskDependencies.clearMissing`** — El resultado depende de la lista completa de tareas; podría volverse a calcular solo si la lista cambia. | Baja | Micro-optimización; el impacto es bajo por volumen actual. |

---

## 5. Configuraciones y Preferencias

| # | Mejoras propuestas | Impacto | Comentario |
|---|---|---|---|
| 25 | **Preferencia "Mostrar dependencias en Pending"** — Switch en `SettingsScreen`: "Mostrar indicador de bloqueo en la lista Pendientes". | Baja | Potencia vs simplicidad; puede ocultárselo al usuario nuevo. |
| 26 | **Preferencia "Depender solo de tareas hechas"** — Toggle: "Permitir depender de tareas pendientes (solo avisa, no bloquea)". | Baja | Caso de uso alternativo; cambiaría la lógica de `blockedBy`. |
| 27 | **Preferencia "Limpieza automática de dependencias órfanas"** — Toggle: "Limpiar dependencias de tareas que ya no existen al iniciar la app". | Baja | Evita acumulación de basura si se borran tareas fuera de la app o por bugs. |

---

## 6. Roadmap Futuro (Fuera del alcance 2.6.0 pero viable)

| Feature | Esfuerzo | Valor | Comentario |
|---|---|---|---|
| **Dependency Graph View** | Medio-Alto | Alto | Visualización interactiva de quién bloquea a quién; útil para debugging y planificación. Podría reutilizar el algoritmo `wouldCreateCycle` y `blockedBy`. |
| **"Who depends on me" en detalle de tarea** | Medio | Medio | Lista de tareas que esperan a esta; impacto en cadena si se completa/borra. Pequeño agregado sobre la vista actual. |
| **Reglas de dependencia configurables** | Medio | Medio | Ej: "solo depender de tareas con priority Alta", "avisar pero no bloquear". Requeriría `Preferences` + lógica condicional. |
| **Import/Export de solo dependencias** | Bajo | Medio | Archivo JSON aparte para compartir graficos de dependencias entre usuarios. Reutilizaría el `BackupCodec` existente. |
| **Modo "Auditoría de dependencias"** | Bajo | Bajo | Revisar todo el árbol por inconsistencias (cíclicos, órfanos, prioridad inconsistente). Botón en `Settings`. |
| **Integración con A.R.G.O.S. (formato)** | Bajo-Alto | Altísimo | El prompt original ya pide esto; ajustar el esquema JSON para compatibilidad con el segundo cerebro. Nueva versión mayor de `BackupCodec`. |

---

## 7. Priorización Recomendada

Si decides invertir tiempo ahora, este es el orden sugerido:

| Prioridad | Items | Por qué primero |
|---|---|---|
| **Alta (1‑2 sprints)** | 1, 4, 8, 17, 18, 19 | Impacto directo en UX y seguridad de datos. Los tests evitan regresiones futuras. |
| **Media (2‑4 sprints)** | 2, 3, 11, 15, 22 | Mejoras de flujo y performance a mediano plazo. |
| **Baja (opcional / versiones posteriores)** | 5, 6, 7, 9, 10, 12‑16, 20‑27 | Detalles pulidor; no bloquean el producto. |

---

## 8. Próximos Pasos Recomendados

1. **Definir el próximo hito** — Decidir si la próxima versión (2.7.0) se foca en:
   - **Estabilidad y tests** (items 17‑19), o
   - **Arquitectura escalable** (item 23: PagingSource), o
   - **Polish UX** (items 1‑4, 8).
2. **Crear un issue por cada item de "Alta"** en el repositorio para trackear el progreso.
3. **Asignar due dates** si el equipo trabaja en sprints.
4. **Revisar la decisión 24‑25 en `docs/decisiones/0003-modelo-de-datos.md`** para documentar estos nuevos items si se implementan.
5. **Mantener el `CHANGELOG` o `HISTORIAL` actualizado** con cada release; el `README.md` ya tiene la sección de versión, pero un archivo dedicado es más mantenible a largo plazo.

---

## 9. Conclusión

La versión **2.6.0** cubre el alcance acordado: objetivo de proyecto y dependencias de tareas en Mobile y Desktop, con UI alineada, validación de ciclos, backup compatible y tests integrales. El código es robusto y listo para publicar.

Las mejoras listadas arriba son **oportunidades de crecimiento**, no obligatorias. Priorizar los items "Alta" garantiza que la app siga siendo fiable y amigable mientras se desbloquean capacidades nuevas en iteraciones subsiguientes.

---

*Generado automáticamente a partir del análisis de código base (2026‑08‑05).*