"""Support package-style imports in addition to Chaquopy's from-import hook."""
import os

from java import jclass

# File plugins.py coexists with the plugins/ directory holding submodules
# (models.py); expose that directory so `...plugins.models` resolves.
__path__ = [os.path.join(os.path.dirname(__file__), "plugins")]

PluginsController = jclass("com.exteragram.messenger.plugins.PluginsController")
Plugin = jclass("com.exteragram.messenger.plugins.Plugin")
PluginsConstants = jclass("com.exteragram.messenger.plugins.PluginsConstants")
