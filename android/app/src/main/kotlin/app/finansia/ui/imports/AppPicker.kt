package app.finansia.ui.imports

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finansia.ui.GlassButton
import app.finansia.ui.GlassInput
import app.finansia.ui.SectionHeading
import app.finansia.ui.Tokens

@Composable
fun AppPicker(model: ImportViewModel, watched: Set<String>, onDone: () -> Unit) {
    val apps by model.apps.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    val insets = WindowInsets.safeDrawing.asPaddingValues()

    LaunchedEffect(Unit) { model.loadApps() }

    val matching = apps.orEmpty().filter { search.isBlank() || it.label.contains(search.trim(), ignoreCase = true) }
    val (banks, others) = matching.partition { it.isBank }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(top = insets.calculateTopPadding() + 20.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Apps de banco", color = Tokens.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Marca las que te avisan de tus compras. Solo se envían los avisos que mencionan dinero.",
            color = Tokens.InkMuted,
            fontSize = 15.sp,
        )
        GlassInput(search, { search = it }, "Buscar app")

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (apps == null) {
                item { Text("Leyendo tus apps…", color = Tokens.InkSubtle, fontSize = 14.sp) }
            }
            section("Parecen bancos", banks, watched, model)
            section(if (banks.isEmpty()) "Apps" else "Otras apps", others, watched, model)
        }
        GlassButton(
            "Listo",
            onDone,
            Modifier.fillMaxWidth().padding(bottom = insets.calculateBottomPadding() + 16.dp),
        )
    }
}

private fun LazyListScope.section(
    title: String,
    apps: List<InstalledApp>,
    watched: Set<String>,
    model: ImportViewModel,
) {
    if (apps.isEmpty()) return
    item(key = title) { SectionHeading(title, Modifier.padding(top = 12.dp, bottom = 4.dp)) }
    items(apps, key = { it.packageName }) { app ->
        val checked = app.packageName in watched
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(checked, role = Role.Checkbox) { model.setWatched(app.packageName, it) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
            Text(
                app.label,
                Modifier.weight(1f).padding(horizontal = 14.dp),
                color = Tokens.Ink,
                fontSize = 16.sp,
            )
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = Tokens.Accent,
                    uncheckedColor = Tokens.EdgeStrong,
                    checkmarkColor = Tokens.App,
                ),
            )
        }
    }
}
