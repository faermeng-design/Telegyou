"""Package the Android SDK modules from exteraGram 13.2.2 for Telegyou."""
from pathlib import Path
import shutil

import sys
source = Path(sys.argv[1])
app = Path('TMessagesProj_App/src/main')
sdk = source / 'plugins-pysdk/src'
for name in ('hook_utils', 'extera_utils/classes', 'extera_utils/lifecycle',
             'extera_utils/get_caller', 'extera_utils/metadata_parser',
             'extera_utils/text_formatting', 'markdown_utils', 'ui/alert',
             'ui/bulletin', 'client_utils', 'elyxcore/assets'):
    target = app / 'python' / (name + '.py')
    target.parent.mkdir(parents=True, exist_ok=True)
    code = (sdk / (name + '.py')).read_text()
    code = code.replace('import _sdk_version\n_sdk_version.Z.c()', '# Telegyou uses the bundled SDK.')
    code = code.replace('from _sdk_version import X', '# Telegyou includes the modern ClassProxy API.').replace('X.BUILD_VERSION >= 66690', 'True')
    if name == 'client_utils':
        code = code.replace('watchdog = controller.watchdog', 'watchdog = getattr(controller, "watchdog", None)')
        code = code.replace('field = Utilities.getClass()', 'if queue_name == PLUGINS_QUEUE:\n            return PluginsController.getInstance().pluginsQueue\n        field = Utilities.getClass()')
    compile(code, name, 'exec')
    target.write_text(code)

proxy = 'com/exteragram/messenger/plugins/utils/ClassProxy.java'
target = app / 'java' / proxy
target.parent.mkdir(parents=True, exist_ok=True)
code = (source / 'TMessagesProj/src/full/java' / proxy).read_text()
target.write_text(code.replace('import com.exteragram.messenger.utils.AppUtils;', 'import org.telegram.messenger.FileLog;').replace('AppUtils.log(', 'FileLog.e('))
shutil.copy('plugins/java/PluginMethodHook.java', app / 'java/org/telegram/messenger/PluginMethodHook.java')
for name in ('LICENSE', 'ADDITIONAL_TERMS.md'):
    target = app / 'assets/exteragram' / name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy(source / name, target)

gradle = Path('TMessagesProj_App/build.gradle')
if 'com.exteragram.hook:hook-core' not in gradle.read_text():
    with gradle.open('a') as f:
        f.write("""
dependencies {
    implementation 'com.exteragram.hook:hook-core:1.0.0'
    implementation 'com.exteragram.hook.thirdparty:lsplant:6.4-extera.8'
    implementation 'com.bytedance.android:shadowhook:2.0.1'
    implementation 'org.lsposed.hiddenapibypass:hiddenapibypass:6.1'
    implementation 'com.linkedin.dexmaker:dexmaker:2.28.6'
    implementation 'org.mvel:mvel2:2.5.4.Final'
}
android.packaging.jniLibs.pickFirsts += ['**/libc++_shared.so', '**/libshadowhook.so']
""")
settings = Path('settings.gradle')
s = settings.read_text()
if 'com.exteragram.hook.thirdparty' not in s:
    anchor = 'dependencyResolutionManagement {\n    repositories {'
    assert s.count(anchor) == 1
    settings.write_text(s.replace(anchor, anchor + """
        maven {
            url = uri('EXTERA_MAVEN')
            content {
                includeGroup 'com.exteragram.hook'
                includeGroup 'com.exteragram.hook.thirdparty'
                includeGroup 'com.bytedance.android'
            }
        }""".replace("EXTERA_MAVEN", (source / "Tools/maven").resolve().as_uri())))
