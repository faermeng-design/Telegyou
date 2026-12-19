"""Java setting models of PluginsController.getPluginSettingsList()."""
from java import jclass

SettingItem = jclass("com.exteragram.messenger.plugins.models.SettingItem")
SwitchSetting = jclass("com.exteragram.messenger.plugins.models.SwitchSetting")
InputSetting = jclass("com.exteragram.messenger.plugins.models.InputSetting")
SelectorSetting = jclass("com.exteragram.messenger.plugins.models.SelectorSetting")
TextSetting = jclass("com.exteragram.messenger.plugins.models.TextSetting")
HeaderSetting = jclass("com.exteragram.messenger.plugins.models.HeaderSetting")
DividerSetting = jclass("com.exteragram.messenger.plugins.models.DividerSetting")
EditTextSetting = jclass("com.exteragram.messenger.plugins.models.EditTextSetting")
CustomSetting = jclass("com.exteragram.messenger.plugins.models.CustomSetting")
