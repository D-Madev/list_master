package ar.matias.listmaster.ui.components

import android.content.Context
import android.content.Intent
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.ProjectShare
import ar.matias.listmaster.domain.model.Project
import ar.matias.listmaster.domain.model.Task

/**
 * Abre el menú de compartir del sistema con el proyecto como lista numerada en texto plano
 * (subproyectos y tareas), para pegarlo donde haga falta. Ahí mismo está «Copiar».
 */
fun shareProject(context: Context, project: Project, projects: List<Project>, tasks: List<Task>) {
    val text = ProjectShare.text(project.id, projects, tasks)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, project.title)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(
        Intent.createChooser(send, context.getString(R.string.project_share_chooser))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
