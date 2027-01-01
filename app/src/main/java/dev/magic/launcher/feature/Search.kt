package dev.magic.launcher.feature

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import dev.magic.launcher.core.data.AppModel
import dev.magic.launcher.core.model.*
import dev.magic.launcher.core.theme.*

/** + - * / with brackets; null when the text is not an expression. */
fun calculate(text: String): Double? {
    val s = text.replace(" ", "").replace(',', '.')
    if (!s.matches(Regex("[0-9.+*/()-]+")) || s.none { it in "+-*/" }) return null
    var i = 0
    fun take(c: Char) = if (i < s.length && s[i] == c) { i++; true } else false
    fun sum(): Double {
        fun factor(): Double {
            if (take('-')) return -factor()
            if (take('(')) return sum().also { require(take(')')) }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(start, i).toDouble()
        }
        fun product(): Double {
            var v = factor()
            while (true) v = if (take('*')) v * factor() else if (take('/')) v / factor() else return v
        }
        var v = product()
        while (true) v = if (take('+')) v + product() else if (take('-')) v - product() else return v
    }
    return runCatching { sum().also { require(i == s.length && it.isFinite()) } }.getOrNull()
}

@Composable
fun Search(apps: List<AppModel>, config: LauncherConfig, tokens: MagicTokens, update: (LauncherConfig) -> Unit, launch: (AppKey) -> Unit, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(tokens.menu).safeDrawingPadding().imePadding().padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().glass(tokens, androidx.compose.foundation.shape.CircleShape, config.glass.strokeWidth).padding(20.dp, 14.dp)) {
            BasicTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                textStyle = TextStyle(tokens.text, 16.sp), cursorBrush = SolidColor(tokens.accent))
        }
        val result = if (config.drawer.calculator) calculate(query) else null
        if (result != null) BasicText("= " + result.toBigDecimal().stripTrailingZeros().toPlainString(), style = TextStyle(tokens.accent, 30.sp))
        if (query.isNotBlank()) Chip("Искать в браузере", tokens) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(config.drawer.webSearchUrl + Uri.encode(query)))) }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(apps.filter { it.label.contains(query, true) || it.key.packageName.contains(query, true) }) { app ->
                Row(Modifier.fillMaxWidth().clickable { close(); launch(app.key) }.padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    AppImage(app, config.icons, Modifier.size(40.dp))
                    BasicText(app.label, style = TextStyle(tokens.text, 15.sp))
                }
            }
        }
        val hidden = config.overrides.filterValues { it.hidden }
        if (hidden.isNotEmpty()) Chip("Вернуть скрытые: ${hidden.size}", tokens) {
            val restore = { update(config.copy(overrides = config.overrides.mapValues { it.value.copy(hidden = false) })) }
            if (config.drawer.lockHidden) unlock(context, restore) else restore()
        }
    }
}

@Composable
fun AppEditor(app: AppModel, config: LauncherConfig, tokens: MagicTokens, update: (LauncherConfig) -> Unit, close: () -> Unit) {
    val id = app.key.packageName + "/" + app.key.activity
    val current = config.overrides[id] ?: AppOverride()
    var name by remember { mutableStateOf(app.label) }
    fun save(value: AppOverride) { update(config.copy(overrides = config.overrides + (id to value))); close() }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(tokens.menu).safeDrawingPadding().padding(24.dp), Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(tokens.text, 22.sp), cursorBrush = SolidColor(tokens.accent))
            Chip("Сохранить имя", tokens, true) { save(current.copy(label = name.ifBlank { null })) }
            Chip("Скрыть приложение", tokens) { save(current.copy(hidden = true)) }
            Chip("Сбросить", tokens) { save(AppOverride()) }
            Chip("Отмена", tokens) { close() }
        }
    }
}
