"""Regression checks for recovery when fused-location settings cannot be satisfied."""
import pathlib
import unittest


ROOT = pathlib.Path(__file__).resolve().parents[2]


class LocationProviderFallbackTest(unittest.TestCase):
    def test_settings_failure_restarts_location_controller_fallback(self):
        source = (ROOT / "TMessagesProj/src/main/java/org/telegram/messenger/LocationController.java").read_text(encoding="utf-8")
        branch = source.split("case ILocationServiceProvider.STATUS_SETTINGS_CHANGE_UNAVAILABLE:", 1)[1].split("case ", 1)[0]
        self.assertIn("servicesAvailable = false;", branch)
        self.assertIn("started = false;", branch)
        self.assertLess(branch.index("started = false;"), branch.index("start();"))
        self.assertIn("locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER", source)
        self.assertIn("locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER", source)

    def test_google_and_huawei_settings_errors_always_complete_callback(self):
        paths = (
            ROOT / "TMessagesProj/src/main/java/org/telegram/messenger/GoogleLocationProvider.java",
            ROOT / "TMessagesProj_AppHuawei/src/main/java/org/telegram/messenger/HuaweiLocationProvider.java",
        )
        for path in paths:
            with self.subTest(provider=path.name):
                source = path.read_text(encoding="utf-8")
                settings_check = source.split("checkLocationSettings(", 1)[1].split("@Override", 1)[0]
                self.assertIn("default:", settings_check)
                self.assertIn("callback.accept(STATUS_SETTINGS_CHANGE_UNAVAILABLE);", settings_check)
                self.assertIn("catch (Exception exception)", settings_check)


if __name__ == "__main__":
    unittest.main()
