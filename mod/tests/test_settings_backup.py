import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

MOD = Path(__file__).resolve().parents[1]


class SettingsBackup(unittest.TestCase):
    def test_settings_entry(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "mod").symlink_to(MOD, target_is_directory=True)
            base = root / "TMessagesProj/src/main"
            web = base / "java/org/telegram/ui/TelegyouWebFragment.java"
            web.parent.mkdir(parents=True)
            web.write_text((MOD / "049-settings-webview.sh").read_text().split("<<'TGYJAVA'")[1].split("TGYJAVA")[0])
            page = base / "assets/telegyou/index.html"
            page.parent.mkdir(parents=True)
            page.write_text("""      <div class="card row-card" onclick="nativeOpen('downloads')">""")
            for _ in range(2):
                subprocess.run(["bash", "mod/118-settings-backup.sh"], cwd=root, check=True, capture_output=True)
            self.assertEqual(page.read_text().count("nativeOpen('settingsBackup')"), 1)
            self.assertEqual(web.read_text().count('settingsBackup.result('), 1)
            self.assertIn("settingsBackup.dispose()", web.read_text())
            self.assertIn("settingsBackup.show()", web.read_text())
            dictionary = json.loads((MOD / "i18n.json").read_text())
            code = (MOD / "java/TelegyouSettingsBackup.java").read_text()
            for key in re.findall(r'"([^"\n]*[А-Яа-яЁё][^"\n]*)"', code):
                self.assertIn(key, dictionary)

    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "JDK required")
    def test_format(self):
        with tempfile.TemporaryDirectory() as directory:
            test = Path(directory) / "Test.java"
            test.write_text(r"""
package org.telegram.ui;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import static org.telegram.ui.TelegyouSettingsFormat.*;
public class Test {
    static void reject(byte[] bytes, int limit) throws Exception {
        try {
            read(new ByteArrayInputStream(bytes), new File("temp"), limit);
            throw new AssertionError("accepted bad file");
        } catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Map<String,Object> values = new LinkedHashMap<>();
        for (String key : fields.keySet()) values.put(key, null);
        values.put("telegyou/no_online", true);
        values.put("telegyou_font/name", "Шрифт.ttf");
        values.put("telegyou_newyear/snow_size", 1.25f);
        values.put("telegyou_theme/arch_forced", new HashSet<>(Arrays.asList("-12","345")));
        values.put("mainconfig/fons_size", 19);
        values.put("mainconfig/user_save_gallery_limitVideo", 3200000000L);
        values.put("@main/wifiPreset", "1_1_2_3_1024_2048_2048_128_1_0_1_0_100_1");
        values.put("@notify/EnableInAppSounds", false);
        values.put(ICON, 2);
        for (String k : fields.keySet()) {
            assert !k.matches(".*(token|passcode|session|deleted_ids|proxy|password|consent|gh_token|master|src_|/log).*");
        }
        assert !applies("@notify/pushService", 0);
        assert applies("@notify/pushService", 2);
        assert group("@notify/EnableInAppSounds", 3).equals("Notifications3");
        assert group("@main/wifiPreset", 0).equals("mainconfig");
        assert group("mainconfig/fons_size", 2).equals("mainconfig");
        File font = new File("font");
        File temp = new File("temp");
        Files.write(font.toPath(), new byte[]{1,2,3,4});
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, values, font, 4);
        byte[] bytes = out.toByteArray();
        assert values.equals(read(new ByteArrayInputStream(bytes), temp, 4));
        assert Arrays.equals(Files.readAllBytes(font.toPath()), Files.readAllBytes(temp.toPath()));
        reject(bytes, 3);
        reject(Arrays.copyOf(bytes, bytes.length - 1), 4);
        reject(Arrays.copyOf(bytes, bytes.length + 1), 4);
        bytes[bytes.length-33] ^= 1;
        reject(bytes, 4);
        bytes[10] ^= 1;
        reject(bytes, 4);
        values.put("mainconfig/fons_size", Integer.MAX_VALUE);
        try { write(out, values, font, 4); throw new AssertionError(); } catch (IOException expected) {}
        System.out.println(fields.size());
    }
}
""")
            subprocess.run(["javac", "-d", directory, MOD / "java/TelegyouSettingsFormat.java", test], check=True)
            subprocess.run(["java", "-ea", "-cp", directory, "org.telegram.ui.Test"], cwd=directory, check=True)
