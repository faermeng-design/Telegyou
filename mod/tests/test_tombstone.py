import pathlib
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]

def v(n):
    out = bytearray()
    while n > 127:
        out.append((n & 127) | 128)
        n >>= 7
    return bytes(out + bytes([n]))

def field(n, value):
    return v(n << 3 | 2) + v(len(value)) + value

class TombstoneTest(unittest.TestCase):
    def test_native_proto_and_privacy(self):
        with tempfile.TemporaryDirectory() as tmp:
            tmp = pathlib.Path(tmp)
            harness = tmp / 'Harness.java'
            harness.write_text('''package org.telegram.ui;
import java.io.*;
public class Harness {
    public static void main(String[] args) throws Exception {
        System.out.print(TelegyouTombstone.read(new FileInputStream(args[0])));
    }
}''')
            subprocess.run(['javac', '-d', str(tmp), str(ROOT / 'mod/java/TelegyouTombstone.java'), str(harness)], check=True)
            frame = b'\x08' + v(4660) + field(6, b'/data/user/0/private/libfoo.so') + field(8, b'12345678abcdef00')
            thread = field(2, b'private-thread') + field(4, frame)
            entry = b'\x08' + v(42) + field(2, thread)
            payload = b'\x30' + v(42) + field(16, entry) + field(9, b'secret-command')
            sample = tmp / 'trace'; sample.write_bytes(payload)
            def run():
                return subprocess.check_output(['java', '-cp', str(tmp), 'org.telegram.ui.Harness', str(sample)], text=True)
            result = run()
            self.assertIn('#00 pc 1234 libfoo.so (BuildId: 12345678abcdef00)', result)
            self.assertNotIn('private', result)
            self.assertNotIn('secret', result)
            sample.write_bytes(payload + b'\x92\x01\xff')
            self.assertIn('libfoo.so', run())
            sample.write_bytes(b'*** tombstone\nbacktrace:\n #00 pc 0001234 /private/libfoo.so (function)\n')
            self.assertEqual(run().strip(), '#00 pc 0001234 libfoo.so')
            sample.write_bytes(b'\x82\x01\xff')
            self.assertEqual(run(), '')

if __name__ == '__main__': unittest.main()
