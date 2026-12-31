"""Package the Android SDK modules from exteraGram 13.2.2 for Telegyou."""
from pathlib import Path
import shutil

import sys
source = Path(sys.argv[1])
app = Path('TMessagesProj_App/src/main')
sdk = source / 'plugins-pysdk/src'
for name in ('android_utils', 'log_utils', 'hook_utils', 'extera_utils/classes', 'extera_utils/lifecycle',
             'extera_utils/get_caller', 'extera_utils/metadata_parser',
             'extera_utils/text_formatting', 'markdown_utils', 'ui/alert',
             'ui/bulletin', 'ui/settings', 'client_utils', 'elyxcore/assets',
             'elyxcore/utils', 'elyxcore/localization', 'elyxcore/__init__'):
    target = app / 'python' / (name + '.py')
    target.parent.mkdir(parents=True, exist_ok=True)
    code = (sdk / (name + '.py')).read_text()
    code = code.replace('import _sdk_version\n_sdk_version.Z.c()', '# Telegyou uses the bundled SDK.')
    code = code.replace('from _sdk_version import X', '# Telegyou includes the modern ClassProxy API.').replace('X.BUILD_VERSION >= 66690', 'True')
    if name == 'elyxcore/localization':
        # The unused UI imports reference classes specific to the exteraGram app.
        code = code[:code.index('from androidx.core')] + code[code.index('import plugin_settings'):]
    if name == 'elyxcore/__init__':
        code = code.replace('from elyxcore.settings import SettingsController',
                            'from plugin_settings import SettingsController')
        code = code[:code.index('def get_environment')] + code[code.index('__all__ ='):code.index('def _public_api')]
        code = code.replace('    "get_environment",', '').replace('    "import_module",', '')
    if name == 'log_utils':
        code = code.replace('    limit = _MAX_ENTRY_BYTES - len(tag.encode', '    from org.telegram.messenger import PluginJournal\n    PluginJournal.record(str(tag), text, int(priority))\n    limit = _MAX_ENTRY_BYTES - len(tag.encode')
    if name == 'android_utils':
        code = code.replace("from com.exteragram.messenger.utils import AppUtils",
                            "from android.util import Log\nfrom org.telegram.messenger import PluginJournal")
        code = code.replace('    for chunk in _split_for_logcat(text, _LEGACY_LOG_CHUNK_BYTES):',
                            '    PluginJournal.record("Система", text, 4)\n    for chunk in _split_for_logcat(text, _LEGACY_LOG_CHUNK_BYTES):')
        code = code.replace("AppUtils.log(chunk)", 'Log.i("TelegyouPlugins", chunk)')
        code += '\ndef get_logs():\n    return PluginJournal.dump()\n'
    if name == 'ui/settings':
        code = code.replace('    default: bool\n', '    default: bool = False\n')
        code += '\nCheckBox = Checkbox = Switch\n'
    if name == 'client_utils':
        code = code.replace('call_info, plugin_id = get_plugin_id(fn)', 'scope = capture_scope(fn)\n            plugin_id = scope.plugin_id if scope else get_plugin_id(fn)[1]')
        code = code.replace('field = Utilities.getClass()', 'if queue_name == PLUGINS_QUEUE:\n            return PluginsController.getInstance().pluginsQueue\n        field = Utilities.getClass()')
    compile(code, name, 'exec')
    target.write_text(code)

proxy = 'com/exteragram/messenger/plugins/utils/ClassProxy.java'
target = app / 'java' / proxy
target.parent.mkdir(parents=True, exist_ok=True)
code = (source / 'TMessagesProj/src/full/java' / proxy).read_text()
target.write_text(code.replace('import com.exteragram.messenger.utils.AppUtils;', 'import org.telegram.messenger.FileLog;').replace('AppUtils.log(', 'FileLog.e('))
for name in ('LICENSE', 'ADDITIONAL_TERMS.md'):
    target = app / 'assets/exteragram' / name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy(source / name, target)

gradle = Path('TMessagesProj_App/build.gradle')
if 'com.exteragram.hook:hook-core' not in gradle.read_text():
    with gradle.open('a') as f:
        f.write("""
dependencies {
    implementation 'androidx.core:core:1.16.0'
    implementation 'com.exteragram.hook:hook-core:1.0.0'
    implementation 'com.exteragram.hook.thirdparty:lsplant:6.4-extera.8'
    implementation 'com.bytedance.android:shadowhook:2.0.1'
    implementation 'org.lsposed.hiddenapibypass:hiddenapibypass:6.1'
    implementation 'com.linkedin.dexmaker:dexmaker:2.28.6'
    implementation 'io.github.immat0x1:simplifiles:0.1.6'
    implementation 'com.google.code.gson:gson:2.15.0'
    // 5.5.1 requires Android SDK 37. Telegram compiles against 36.
    implementation 'com.squareup.okhttp3:okhttp:5.4.0'
    implementation 'org.mvel:mvel2:2.5.4.Final'
}
android.packaging.jniLibs.pickFirsts += ['**/libc++_shared.so', '**/libshadowhook.so']
""")
s = gradle.read_text()
if 'Tools/maven' not in s:
    anchor = 'repositories {'
    assert s.count(anchor) == 1
    gradle.write_text(s.replace(anchor, anchor + """
        maven {
            url = uri('EXTERA_MAVEN')
            content {
                includeGroup 'com.exteragram.hook'
                includeGroup 'com.exteragram.hook.thirdparty'
                includeGroup 'com.bytedance.android'
            }
        }""".replace("EXTERA_MAVEN", (source / "Tools/maven").resolve().as_uri())))

# Use the original Kotlin callbacks and filters with Telegyou's plugin registry.
package = Path('com/exteragram/messenger/plugins')
for path in ('pip/PipController.kt', 'PluginsConstants.kt', 'utils/PyObjectUtils.kt', 'hooks/HookFilter.kt',
             'xposed/PyMethodHook.kt', 'xposed/PyMethodReplacement.kt',
             'models/CustomSetting.kt', 'models/SettingItem.kt'):
    dest = app / 'java' / package / path
    dest.parent.mkdir(parents=True, exist_ok=True)
    code = (source / 'TMessagesProj/src/full/java' / package / path).read_text()
    if path.startswith('pip/'):
        code = code.replace('import com.exteragram.messenger.utils.network.ExteraHttpClient', 'import okhttp3.OkHttpClient')
        code = code.replace('ExteraHttpClient.client', 'OkHttpClient()')
    if path == 'models/CustomSetting.kt':
        code = code.replace('item.settingItem = this', '// Telegyou binds the item in the settings page.')
    if path == 'models/SettingItem.kt':
        code = code.split('    fun getLink(')[0].replace('import com.exteragram.messenger.preferences.utils.SettingsRegistry', '') + '}\n'
    dest.write_text(code.replace('import com.exteragram.messenger.utils.AppUtils',
                                 'import org.telegram.messenger.FileLog').replace('AppUtils.log(e)', 'FileLog.e(e)'))

# The Android build supplies the SDK hook classes. The registry, settings and
# lifecycle are shared with the desktop test loader.
ref = (sdk / 'base_plugin.py').read_text()
local = Path('plugins/python/base_plugin.py').read_text()
header = ref[:ref.index('class BasePlugin:')]
header = header.replace('import _sdk_version', 'import threading\nimport android_utils')

start = header.index('    if not hasattr(PluginsController.getInstance(), "addPartialHook")')
header = header[:start] + header[header.index('    class _Interceptor', start):]
header = header.replace('scope = self._plugin._lifecycle', 'scope = self._plugin')
header = header.replace('scope = self._lifecycle', 'scope = self')
header = header.replace('with scope._lock:', 'with scope._hook_lock:')
body = local[local.index('class UnsupportedPluginFeature'):]
body = body.replace('self._stop_event = threading.Event()', '''self._stop_event = threading.Event()
        self._lifecycle = lifecycle.capture_scope(type(self))
        self._hook_lock = threading.RLock()
        self.__fh, self.__ih = {}, {}
        self._native_count = 0
        self._native_warning = ""
''')
body = body.replace('self._cleanups: List[Callable] = []', 'self._cleanups: List[Callable] = [self._cleanup_native]')
body = body.replace('self._settings = json.loads(data)', '''self._settings = json.loads(data)
            if reload_settings:
                PluginsController.getInstance().loadPluginSettings(self.id)''')
body = 'SETTINGS_DIR = None\n' + body
hooks = ref[ref.index('    @final\n    def __get_java_callback_instance'):ref.index('    @property\n    def logger')]
hooks = hooks.replace('PluginsController.getInstance().addXposedHook(self.id, unhook)', 'self._track_handle(unhook)')
hooks = hooks.replace('PluginsController.getInstance().addXposedHooks(self.id, ArrayList(unhooks.stream().toList()))',
                      'for handle in unhooks.toArray(): self._track_handle(handle)')
hooks = hooks.replace('PluginsController.getInstance().addPartialHook(self.id, handle)', 'self._track_handle(handle)')
hooks = hooks.replace('PluginsController.getInstance().removePartialHook(self.id, handle)', 'handle.unhook()')
hooks = hooks.replace('PluginsController.getInstance().removeXposedHook(self.id, unhook)', 'unhook.unhook()')
hooks = hooks.replace('self.log(', 'self._hook_warning(')
hooks = hooks.replace('if not unhooks:\n                    return None',
                      'if not unhooks:\n                    self._hook_warning(f"No matching methods in {hook_class}")\n                    return None')
files = ref[ref.index('    @final\n    @_while_plugin_active\n    def add_file_hook'):ref.index('    @final\n    def get_setting')]
files = files.replace('if h.handler_id ==', 'if h.handler_id !=').replace('BasePlugin.__', 'self.__')
body = body[:body.index('    def _install_hook')] + '''
    def _track_handle(self, handle):
        self._native_count += 1
        self.register_cleanup(handle.unhook)

    def _hook_warning(self, message):
        self._native_warning = message
        self.log(message)

    def _cleanup_native(self):
        for ext, key in self.__fh.pop(self.id, []):
            try:
                FilesController.unregister(ext, key)
            except Exception:
                log(traceback.format_exc())
        for handler in self.__ih.pop(self.id, []):
            try:
                handler.unhandle()
            except Exception:
                log(traceback.format_exc())

''' + files + hooks + body[body.index('    def add_menu_item'):]
logger = ref[ref.index('    @property\n    def logger'):ref.index('    @final\n    def log(')]
body = body.replace('    def log(self, message):', logger + '    def log(self, message):')
body = body.replace('    def _cleanup_native(self):', '    def _cleanup_native(self):\n        _reset_plugin_logger(self.id)')
header += '''
_hook_init_lock = threading.Lock()
_hook_ready = False

def _ensure_hook_runtime():
    global _hook_ready
    with _hook_init_lock:
        if not _hook_ready:
            from com.exteragram.hook import ExteraHook
            if not ExteraHook.initialize():
                raise PluginError("exteraHook initialization failed")
            _hook_ready = True

'''
body = body.replace('_sdk_version.Z.c()', '_ensure_hook_runtime()')
for name, code in [('base_plugin', header + body), ('file_utils', (sdk / 'file_utils.py').read_text()),
                   ('intents', (sdk / 'intents.py').read_text())]:
    if name == 'file_utils':
        code = code.replace('import _sdk_version\n_sdk_version.Z.c()', '').replace('from _sdk_version import X', '')
        code = code.replace('PluginsController.getInstance().pluginsDir','PluginsController.getInstance().getPluginsDir()')
        code = code.replace('if X.BUILD_VERSION is None:', 'if not hasattr(PluginsController, "registerFileIcon"):')
        code = code.replace('X.BUILD_VERSION is not None and X.BUILD_VERSION >= 66690','FilesController.DIRECT_FILE_ICONS')
    if name == 'intents':
        code = code[:code.index('import _sdk_version')] + code[code.index('import inspect'):]
        code = code.replace('from com.exteragram.messenger.utils import IntentsController', 'from org.telegram.ui import LaunchActivity')
        code = code.replace('IntentsController.getClass().getDeclaredMethod("handleIntent", Intent.getClass())',
                            'next(m for m in LaunchActivity.getClass().getDeclaredMethods() if m.getName() == "handleIntent" and len(m.getParameterTypes()) == 7)')
    compile(code, name, 'exec')
    (app / 'python' / (name + '.py')).write_text(code)
for name in ('PluginScreens', 'PluginAnalysis', 'PluginViews'):
    shutil.copy(f'plugins/java/{name}.kt', app / f'java/org/telegram/messenger/{name}.kt')

shutil.copy('plugins/java/TelegyouKangelCatalog.kt', app / 'java/org/telegram/messenger/TelegyouKangelCatalog.kt')
