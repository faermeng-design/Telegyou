package org.telegram.messenger

import android.app.Activity
import android.widget.EditText
import android.widget.Toast
import com.exteragram.messenger.plugins.catalog.GitPluginRepository as Repo
import org.telegram.ui.ActionBar.AlertDialog
import kotlin.concurrent.thread

object TelegyouCatalog {
    @JvmStatic fun open(activity: Activity) { TelegyouKangelCatalog.open(activity) }
    @JvmStatic fun openRepositories(activity: Activity) {
        val prefs = activity.getSharedPreferences("telegyou_plugins", 0)
        val urls = prefs.getStringSet("catalogSources", emptySet()).orEmpty().toMutableSet()
        prefs.getString("catalogUrl", null)?.let { urls.add(it) }
        val sources = urls.sorted()
        val labels = listOf("Пульс ввода · Telegyou", "Добавить репозиторий") + sources
        AlertDialog.Builder(activity).setTitle("Каталог плагинов").setItems(labels.toTypedArray<CharSequence>()) { _, i ->
            when (i) {
                0 -> runCatching {
                    val file = java.io.File(activity.cacheDir, "typing_pulse.plugin")
                    activity.assets.open(file.name).use { input -> file.outputStream().use { input.copyTo(it) } }
                    TelegyouPlugins.offerInstall(activity, file, file.name)
                }.onFailure { Toast.makeText(activity, "Не удалось открыть плагин", 1).show() }
                1 -> {
                    val field = EditText(activity).apply { hint = "https://github.com/owner/repo"; setSingleLine() }
                    AlertDialog.Builder(activity).setTitle("GitHub · extera-plugins.json").setView(field)
                        .setPositiveButton("Добавить") { _, _ ->
                            val url = Repo.normalizeUrl(field.text.toString().trim())
                            if (url == null) Toast.makeText(activity, "Проверьте адрес репозитория", 1).show()
                            else load(activity, url)
                        }.setNegativeButton("Отмена", null).show()
                }
                else -> load(activity, sources[i - 2])
            }
        }.show()
    }

    private fun load(activity: Activity, url: String) {
        Toast.makeText(activity, "Загрузка каталога…", 0).show()
        thread(name = "telegyou-catalog") {
            val index = runCatching {
                Repo.getIndexUrls(url).firstNotNullOfOrNull {
                    (Repo.loadIndex(it, null) as? Repo.IndexResult.Loaded)?.index
                }
            }.getOrNull()
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                if (index == null || index.plugins.isEmpty()) {
                    Toast.makeText(activity, "Каталог пуст или недоступен", 1).show()
                } else {
                    val prefs = activity.getSharedPreferences("telegyou_plugins", 0)
                    val urls = prefs.getStringSet("catalogSources", emptySet()).orEmpty() + url
                    prefs.edit().putStringSet("catalogSources", urls).apply()
                    show(activity, index)
                }
            }
        }
    }

    private fun show(activity: Activity, index: Repo.Index) {
        val labels = index.plugins.map { "${it.name} · ${it.version}" }.toTypedArray<CharSequence>()
        AlertDialog.Builder(activity).setTitle(index.name).setItems(labels) { _, i ->
            val entry = index.plugins[i]
            if (entry.size !in 1L..8388608L || !TelegyouPlugins.isSupported(entry.fileName)) {
                Toast.makeText(activity, "Неподдерживаемый формат или размер больше 8 МБ", 1).show()
            } else {
                thread(name = "telegyou-plugin-file") {
                    val file = runCatching { Repo.downloadFile(entry.fileUrl, entry.fileName, entry.sha256, entry.size) }.getOrNull()
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            if (file == null) Toast.makeText(activity, "Не удалось загрузить и проверить файл", 1).show()
                            else TelegyouPlugins.offerInstall(activity, file, entry.fileName)
                        }
                    }
                }
            }
        }.show()
    }
}
