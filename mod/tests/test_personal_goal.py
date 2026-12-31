"""Regression checks for private quest packaging and Android delivery integration."""
import hashlib
from pathlib import Path
import struct
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'mod/java'
ASSETS = ROOT / 'cloudflare/public/static/badges'


class PersonalGoalTest(unittest.TestCase):
    def test_inset_model_and_art(self):
        glb = (ASSETS / 'models/million_messages_v1.glb').read_bytes()
        self.assertEqual(struct.unpack('<4sII', glb[:12]), (b'glTF', 2, len(glb)))
        digest = hashlib.sha256(glb).hexdigest()
        self.assertIn(digest, (JAVA / 'TelegyouBadgeModelConfig.java').read_text())
        self.assertIn(digest, (ROOT / 'supabase/private_message_goal.sql').read_text())
        png = (ASSETS / 'million_messages.png').read_bytes()
        self.assertEqual(png[:8], b'\x89PNG\r\n\x1a\n')
        self.assertEqual(struct.unpack('>II', png[16:24]), (384, 384))

    def test_private_channel(self):
        sql = (ROOT / 'supabase/private_message_goal.sql').read_text()
        self.assertNotIn('insert into public.quest_definitions', sql)
        self.assertIn('for update of m', sql)
        self.assertIn("interval '1 second'", sql)
        self.assertIn('p_ticket = g.ticket', sql)
        self.assertIn('where l.auth_user_id=caller', sql)
        code = (JAVA / 'TelegyouPersonalGoal.java').read_text()
        self.assertIn('now - s.lastSend < 1000', code)
        self.assertIn('Boolean.FALSE.equals(args[6])', code)
        self.assertNotIn('args[2]', code)
        self.assertNotIn('args[3]', code)
        self.assertNotIn('put("count"', code)

    def test_goal_for_paired_accounts(self):
        screen = (JAVA / 'TelegyouQuestsFragment.java').read_text()
        self.assertLess(screen.index('!TelegyouDataConsent.isPaired'), screen.index('TelegyouPersonalGoal.refresh'))
        self.assertLess(screen.index('TelegyouPersonalGoal.refresh'), screen.index('call("admin_status"'))
        self.assertIn('goal = TelegyouPersonalGoal.snapshot(currentAccount);', screen)
        self.assertEqual(screen.count('TelegyouPersonalGoal.refresh(currentAccount,'), 2)
        self.assertNotIn('if (isOwnerAdmin) TelegyouPersonalGoal.refresh', screen)
        self.assertIn('if (isOwnerAdmin) {\n            LinearLayout adminCard', screen)
