from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT=Path(__file__).resolve().parents[2]

class PluginBuildVisibility(unittest.TestCase):
    def test_engine_detection_does_not_initialize_plugins(self):
        src=(ROOT/'mod/java/TelegyouPluginOpen.java').read_text()
        method=src[src.index('    private static volatile Boolean engineAvailable;'):src.index('    public static boolean isPlugin')]
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/'org/telegram/messenger'
            path.mkdir(parents=True)
            source=path/'TelegyouPluginOpen.java'
            source.write_text('package org.telegram.messenger; public class TelegyouPluginOpen {\n'+method+'''
public static void main(String[] args) {
    assert available()==Boolean.parseBoolean(args[0]);
    assert available()==Boolean.parseBoolean(args[0]);
}
}''')
            subprocess.run(['javac',str(source)],check=True)
            subprocess.run(['java','-ea','-cp',directory,'org.telegram.messenger.TelegyouPluginOpen','false'],check=True)
            engine=path/'TelegyouPlugins.java'
            engine.write_text('''package org.telegram.messenger;
public class TelegyouPlugins {
 static { if (System.nanoTime()!=0) throw new AssertionError("Engine must not initialize for menu detection"); }
}''')
            subprocess.run(['javac',str(engine)],check=True)
            subprocess.run(['java','-ea','-cp',directory,'org.telegram.messenger.TelegyouPluginOpen','true'],check=True)
