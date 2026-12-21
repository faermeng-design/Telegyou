"""Use Telegram's actual state constants and the production panel selection code."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2] / "TMessagesProj/src/main/java/org/telegram"


class AudioPanelTest(unittest.TestCase):
    def test_audio_phases_and_media_availability(self):
        code = (ROOT / "ui/VoIPFragment.java").read_text()
        select = code[code.index("private static boolean showAudioPanel"):code.index("private void updateCallPanel")]
        update = code.split("private void updateCallPanel()", 1)[1].split("if (!audio)", 1)[0]
        self.assertNotIn("isVideoCall", update)
        self.assertNotIn("isVideoAvailable", update)
        self.assertNotIn("screenHeightDp", update)
        self.assertIn("state.isCallingVideo() || currentUserIsVideo || callingUserIsVideo", update)
        capability = code.split("public void onVideoAvailableChange", 1)[1].split("@Override", 1)[0]
        self.assertNotIn("isVideoCall = true", capability)
        self.assertIn("updateViewState()", capability)

        harness = "class CallStates {\n"
        for name in ("Instance", "VoIPService"):
            source = (ROOT / f"messenger/voip/{name}.java").read_text()
            constants = re.findall(r"public static final int STATE_\w+ = [\w.]+;", source)
            harness += "static class " + name + "{\n" + "\n".join(constants) + "\n}\n"
        harness += select + """
        public static void main(String[] args) {
            for (int p = 0; p <= 17; p++) {
                boolean incoming = p == VoIPService.STATE_WAITING_INCOMING;
                boolean live = p == VoIPService.STATE_CREATING || p == VoIPService.STATE_REQUESTING
                    || p == VoIPService.STATE_WAITING || p == VoIPService.STATE_RINGING
                    || p == VoIPService.STATE_EXCHANGING_KEYS || p == VoIPService.STATE_WAIT_INIT
                    || p == VoIPService.STATE_WAIT_INIT_ACK || p == VoIPService.STATE_ESTABLISHED
                    || p == VoIPService.STATE_RECONNECTING;
                for (int flags = 0; flags < 16; flags++) {
                    boolean service = (flags & 8) != 0;
                    boolean expected = (flags & 7) == 0 && (incoming || (live && service));
                    assert showAudioPanel(p, (flags&1)!=0, (flags&2)!=0, (flags&4)!=0, service)
                        == expected : p + "/" + flags;
                }
            }
        }
        }
        """
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "CallStates.java"
            path.write_text(harness)
            subprocess.run(["java", "-ea", str(path)], check=True)

    def test_video_routing(self):
        source = (ROOT / "ui/VoIPFragment.java").read_text()
        select = source[source.index("private static boolean showAudioPanel"):source.index("private void updateCallPanel")]
        route = source.split("private void updateCallPanel()", 1)[1].split("if (!audio)", 1)[0]
        route = route[route.index("boolean video ="):]
        route = route.replace("if (cameraScreen) showVideoPanel();", "")
        route = route.replace("else if (videoPanelVisible()) videoPanel.setVisibility(View.GONE);", "")
        java = "class VideoStates {\n"
        for name in ("Instance", "VoIPService"):
            src = (ROOT / f"messenger/voip/{name}.java").read_text()
            constants = re.findall(r"public static final int STATE_\w+ = [\w.]+;", src)
            java += "static class " + name + "{\n" + "\n".join(constants) + "\n}\n"
        java += select + """
        static boolean videoCall, group, share, pip;
        boolean isCallingVideo(){return videoCall;}
        boolean isConference(){return group;}
        boolean isScreencast(){return share;}
        static class AndroidUtilities {
            static boolean isInPictureInPictureMode(Object activity){return pip;}
        }
        public static void main(String[] args) {
            VideoStates state = new VideoStates(), service = state;
            Object callingUser = new Object(), activity = new Object();
            for (int mask = 0; mask < 512; mask++) {
                boolean incoming = (mask&1)!=0;
                int currentState = incoming ? VoIPService.STATE_WAITING_INCOMING : VoIPService.STATE_ESTABLISHED;
                videoCall = (mask&2)!=0;
                boolean currentUserIsVideo = (mask&4)!=0, callingUserIsVideo = (mask&8)!=0;
                group = (mask&16)!=0;
                share = (mask&32)!=0;
                pip = (mask&64)!=0;
                boolean cameraForceExpanded=(mask&128)!=0, emojiExpanded=(mask&256)!=0, switchingToPip=false;
        """ + route + """
                assert !(audio && cameraScreen);
                assert cameraScreen == ((mask&14)!=0 && (mask&~14)==0) : mask;
                assert audio == (!group && !emojiExpanded && (incoming || (mask&14)==0)) : mask;
            }
        }
        }
        """
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "VideoStates.java"
            path.write_text(java)
            subprocess.run(["java", "-ea", str(path)], check=True)
