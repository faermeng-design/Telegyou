"""Guard against a foreground-service start failure becoming a framework crash/restart loop."""
import pathlib
import unittest


ROOT = pathlib.Path(__file__).resolve().parents[2]


class NotificationServiceStartFailureTest(unittest.TestCase):
    def test_failed_foreground_start_is_not_reported_as_sticky_success(self):
        source = (ROOT / "mod/java/NotificationsService.java").read_text(encoding="utf-8")
        start = source.split("public int onStartCommand", 1)[1].split("public void onTimeout", 1)[0]
        self.assertIn("if (!goForeground())", start)
        self.assertIn("stopSelf(startId);", start)
        self.assertIn("return START_NOT_STICKY;", start)

    def test_failed_service_does_not_broadcast_restart_from_on_destroy(self):
        source = (ROOT / "mod/java/NotificationsService.java").read_text(encoding="utf-8")
        self.assertIn("private boolean foregroundStartFailed;", source)
        self.assertIn("if (isEnabled() && !foregroundStartFailed)", source)
        self.assertIn("private boolean goForeground()", source)
        self.assertIn("return false;", source)


if __name__ == "__main__":
    unittest.main()
