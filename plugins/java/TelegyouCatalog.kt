package org.telegram.messenger

import android.app.Activity
import android.widget.EditText
import android.widget.Toast
import com.exteragram.messenger.plugins.catalog.GitPluginRepository as Repo
import org.telegram.ui.ActionBar.AlertDialog
import kotlin.concurrent.thread

object TelegyouCatalog {
    @JvmStatic fun open(activity: Activity) {
        val prefs = activity.getSharedPreferences("telegyou_plugins", 0)
        val field = EditText(activity).apply {
            hint = "https://github.com/owner/repo"
            setSingleLine()
            setText(prefs.getString("catalogUrl", ""))
        }
        AlertDialog.Builder(activity).setTitle("Каталог плагинов").setView(field)
            .setPositiveButton("Открыть") { _, _ ->
                val url = Repo.normalizeUrl(field.text.toString())
                if (url == null) {
                    Toast.makeText(activity, "Укажите репозиторий GitHub или ссылку на extera-plugins.json", 1).show()
                } else {
                    Toast.makeText(activity, "Загрузка каталога…", 0).show()
                    thread(name = "telegyou-catalog") {
                        val index = Repo.getIndexUrls(url).firstNotNullOfOrNull {
                            (Repo.loadIndex(it, null) as? Repo.IndexResult.Loaded)?.index
                        }
                        activity.runOnUiThread {
                            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                            if (index == null || index.plugins.isEmpty()) {
                                Toast.makeText(activity, "Каталог пуст или недоступен", 1).show()
                            } else {
                                prefs.edit().putString("catalogUrl", url).apply()
                                show(activity, index)
                            }
                        }
                    }
                }
            }.setNegativeButton("Отмена", null).show()
    }

    private fun show(activity: Activity, index: Repo.Index) {
        val labels = index.plugins.map { "${it.name} · ${it.version}" }.toTypedArray<CharSequence>()
        AlertDialog.Builder(activity).setTitle(index.name).setItems(labels) { _, i ->
            val entry = index.plugins[i]
            if (entry.size !in 1L..8388608L || !TelegyouPlugins.isSupported(entry.fileName)) {
                Toast.makeText(activity, "Неподдерживаемый формат или размер больше 8 МБ", 1).show()
            } else {
                thread(name = "telegyou-plugin-file") {
                    val file = Repo.downloadFile(entry.fileUrl, entry.fileName, entry.sha256, entry.size)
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
