"""Check the Android sources that are patched during a Telegyou build."""
import json
import re
import unittest
from pathlib import Path

MOD = Path(__file__).resolve().parents[1]
UI = MOD.parent / 'TMessagesProj/src/main/java/org/telegram/ui'


class ExpressiveProfiles(unittest.TestCase):
    def test_profile_modes_share_visuals_only(self):
        actions = (UI / 'Components/ProfileActionsView.java').read_text()
        predicate = actions.split('private boolean expressiveActions()', 1)[1].split('}', 1)[0]
        self.assertIn('mode == MODE_MY_PROFILE || mode == MODE_USER', predicate)
        self.assertIn('parentExpanded <', predicate)
        self.assertNotIn('MODE_GROUP', predicate)
        profile = (UI / 'ProfileActivity.java').read_text()
        self.assertIn('if (userId > 0 && !isBot', profile.split('telegyouHalo =', 1)[1].split('canvas.drawCircle', 1)[0])
        details = profile.split('TextDetailCell detailCell = (TextDetailCell) holder.itemView;', 1)[1]
        self.assertIn('userId > 0 && !isBot', details.split('detailCell.setBackground', 1)[0])
        header = (MOD / '108-server-badges-native-profile.sh').read_text()
        self.assertIn('profileTint.draw(canvas)', header.split('// telegyou:m3-profile-header', 1)[1].split('TelegyouBannerNet.draw', 1)[0])
        self.assertIn('userId == getUserConfig().getClientUserId()', (MOD / '080-profile-banner-and-languages.sh').read_text())

    def test_translated_collection_labels(self):
        dictionary = json.loads((MOD / 'i18n.json').read_text())
        for page in ('Quests', 'Inventory'):
            code = (MOD / 'java' / f'Telegyou{page}Fragment.java').read_text()
            for key in re.findall(r'"([^"\n]*[А-Яа-яЁё][^"\n]*)"', code):
                with self.subTest(page=page, key=key):
                    en, uk = dictionary[key]
                    self.assertTrue(en.strip() and uk.strip())
