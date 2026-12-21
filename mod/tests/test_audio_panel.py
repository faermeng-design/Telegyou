"""Compile the actual routing block with the service state constants from Telegram."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2] / "TMessagesProj/src/main/java/org/telegram"
SOURCE = (ROOT / "ui/VoIPFragment.java").read_text()


class CallPanelTest(unittest.TestCase):
    def test_legacy_controls_detached(self):
        for child in ("buttonsLayout", "acceptDeclineView", "statusLayout", "speakerPhoneIcon",
                      "rateCallLayout", "callingUserPhotoViewMini", "backIcon"):
            self.assertIn("telegramControls.addView(" + child, SOURCE)
            self.assertNotIn("frameLayout.addView(" + child, SOURCE)
        for child in ("telegramControls", "gradientLayout", "voIpCoverView", "voIpSnowView"):
            self.assertIn("fragmentView.removeView(" + child + ")", SOURCE)
        capability = SOURCE.split("public void onVideoAvailableChange", 1)[1].split("@Override", 1)[0]
        self.assertNotIn("isVideoCall = true", capability)
        self.assertIn("updateViewState()", capability)

    def test_service_and_call_transitions(self):
        route = SOURCE.split("private void updateCallPanel()", 1)[1].split("if (!audio)", 1)[0]
        route = route[route.index("boolean retry ="):]
        self.assertNotIn("isVideoAvailable", route)
        self.assertNotIn("isVideoCall", route)
        self.assertNotIn("screenHeightDp", route)
        java = "class CallStates {\n"
        for name in ("Instance", "VoIPService"):
            src = (ROOT / f"messenger/voip/{name}.java").read_text()
            constants = re.findall(r"public static final int STATE_\w+ = [\w.]+;", src)
            java += "static class " + name + "{\n" + "\n".join(constants)
            if name == "VoIPService":
                java += """
                    static VoIPService getSharedInstance(){return servicePresent ? new VoIPService() : null;}
                    boolean isScreencast(){return share;}
                """
            java += "\n}\n"
        java += """
        static boolean videoCall, group, share, pip, servicePresent;
        boolean isCallingVideo(){return videoCall;}
        boolean isConference(){return group;}
        static class AndroidUtilities {
            static boolean isInPictureInPictureMode(Object activity){return pip;}
        }
        Object callingUser=new Object(), activity=new Object(), videoPanel;
        boolean rating, currentUserIsVideo, callingUserIsVideo, switchingToPip, closing;
        int result, currentState;
        void hideVerification(){}
        void useTelegramControls(boolean use){ result=use?1:2; }
        void showVideoPanel(){result=3;}
        boolean videoPanelVisible(){return false;}
        void route(CallStates state) {
        """ + route.split("else if (videoPanelVisible())")[0] + """
            assert audio == (result==2);
        }
        public static void main(String[] args) {
            CallStates ui = new CallStates();
            for(int phase=0;phase<=17;phase++) for(int flags=0;flags<1024;flags++) {
                ui.currentState=phase;
                ui.result=0;
                videoCall=(flags&1)!=0;
                ui.currentUserIsVideo=(flags&2)!=0;
                ui.callingUserIsVideo=(flags&4)!=0;
                group=(flags&8)!=0;
                share=(flags&16)!=0;
                ui.rating=(flags&32)!=0;
                pip=(flags&64)!=0;
                ui.switchingToPip=(flags&128)!=0;
                servicePresent=(flags&256)==0;
                boolean missing=(flags&512)!=0;
                ui.route(missing ? null : ui);
                boolean special=ui.rating || (!missing && group) || (servicePresent && share);
                boolean busy=phase==VoIPService.STATE_BUSY;
                boolean incoming=phase==VoIPService.STATE_WAITING_INCOMING;
                boolean terminal=phase==VoIPService.STATE_HANGING_UP || phase==VoIPService.STATE_ENDED
                    || phase==VoIPService.STATE_FAILED;
                int expected;
                if(pip || ui.switchingToPip) expected=0;
                else if(special) expected=1;
                else if(terminal || (!busy && (missing || (!incoming && !servicePresent)))) expected=0;
                else if(incoming || busy || (flags&7)==0) expected=2;
                else expected=3;
                assert ui.result==expected : phase+"/"+flags;
            }
        }
        }
        """
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "CallStates.java"
            path.write_text(java)
            subprocess.run(["java", "-ea", str(path)], check=True)
