from pathlib import Path
import os
import subprocess
import tempfile
import unittest

JAVA = Path(__file__).parents[1] / 'java'


class Startup(unittest.TestCase):
    def test_notification_before_account_init(self):
        service = (JAVA/'NotificationsService.java').read_text()
        self.assertLess(service.index('!promote(true)'), service.index('ApplicationLoader.postInitApplication()'))
        self.assertLess(service.index('if (starting) return'), service.index('String[] m = mood(this)'))

    def test_crash_handler_does_not_store_messages_or_swallow_errors(self):
        source = (JAVA/'TelegyouCrash.java').read_text()
        code = source[source.index('    private static final String NAME'):source.index('    static String nativeBacktrace')] + source[source.index('    public static void install'):source.index('    private static String reasonName')]
        harness = '''
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
class Run {
    static class Application {
        File getNoBackupFilesDir() { return new File("."); }
    }
    static class TelegyouRelease { static int BUILD=7861; }
    static class Build { static String MANUFACTURER="Tecno", MODEL="Camon 30"; static String[] SUPPORTED_ABIS={"arm64-v8a"}; static class VERSION { static int SDK_INT=37; } }
''' + code + '''
    static int calls;
    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t,e) -> calls++);
        install(new Application());
        Throwable e = new IllegalArgumentException("private-message", new IOException("private-data"));
        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), e);
        String report = Files.readString(new File(NAME).toPath());
        boolean ok = report.contains("IllegalArgumentException") && report.contains("IOException")
                && !report.contains("private") && report.contains("Run.main") && calls == 1;
        install(new Application() { File getNoBackupFilesDir() { throw new SecurityException(); } });
        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), e);
        if (!ok || calls != 2) System.exit(1);
        Thread.setDefaultUncaughtExceptionHandler((t,th) -> calls++);
        install(new Application());
        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), new ClassCastException("private text"));
        String privateReport = Files.readString(new File(NAME).toPath());
        if (privateReport.contains("private")) System.exit(2);
        Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(), new ClassCastException("class a.A cannot be cast to class b.B"));
        if (!Files.readString(new File(NAME).toPath()).contains("ClassCast: a.A -> b.B")) System.exit(3);
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'Run.java'
            path.write_text(harness)
            compiler = ['java','-jar',os.environ['ECJ_JAR'],'-17','-nowarn'] if 'ECJ_JAR' in os.environ else ['javac']
            subprocess.run(compiler + [str(path)], check=True)
            subprocess.run(['java','-cp',d,'Run'], cwd=d, check=True)
