package com.exteragram.messenger.plugins;

/**
 * Wire names of the exteraGram plugin API. Names mirror
 * exteraSquad/exteraGram PluginsConstants.kt (GPL-3.0-or-later).
 */
public final class PluginsConstants {
    private PluginsConstants() {}

    public static final String PYTHON = "python";
    public static final String SEND_MESSAGE_HOOK = "send_message_hook";
    public static final String STRATEGY = "strategy";
    public static final String PARAMS = "params";
    public static final String UPDATE = "update";
    public static final String UPDATES = "updates";
    public static final String REQUEST = "request";
    public static final String RESPONSE = "response";
    public static final String ERROR = "error";
    public static final String PLUGINS = "plugins";
    public static final String PLUGINS_EXT = ".plugin";
    public static final String PLUGINS_SDK = "plugins-sdk";
    public static final String CREATE_SETTINGS = "create_settings";
    public static final String APP_START = "app_start";
    public static final String APP_STOP = "app_stop";
    public static final String APP_PAUSE = "app_pause";
    public static final String APP_RESUME = "app_resume";
    public static final String ON_APP_EVENT = "on_app_event";
    public static final String ON_PLUGIN_LOAD = "on_plugin_load";
    public static final String ON_PLUGIN_UNLOAD = "on_plugin_unload";

    public static final class Settings {
        private Settings() {}
        public static final String TYPE = "type", KEY = "key", TEXT = "text", SUBTEXT = "subtext";
        public static final String ICON = "icon", ACCENT = "accent", RED = "red";
        public static final String ON_CLICK = "on_click", DEFAULT = "default", ITEMS = "items";
        public static final String HINT = "hint", MULTILINE = "multiline", MAX_LENGTH = "max_length";
        public static final String MASK = "mask", ON_CHANGE = "on_change";
        public static final String TYPE_SWITCH = "switch", TYPE_INPUT = "input", TYPE_SELECTOR = "selector";
        public static final String TYPE_HEADER = "header", TYPE_DIVIDER = "divider", TYPE_TEXT = "text";
        public static final String TYPE_EDIT_TEXT = "edit_text", TYPE_CUSTOM = "custom";
        public static final String VIEW = "view", ITEM = "item", FACTORY = "factory", FACTORY_ARGS = "factory_args";
        public static final String CREATE_SUB_FRAGMENT = "create_sub_fragment";
        public static final String ON_LONG_CLICK = "on_long_click", LINK_ALIAS = "link_alias";
    }

    public static final class Strategy {
        private Strategy() {}
        public static final String MODIFY = "MODIFY", CANCEL = "CANCEL";
        public static final String DEFAULT = "DEFAULT", MODIFY_FINAL = "MODIFY_FINAL";
    }

    public static final class Xposed {
        private Xposed() {}
        public static final String REPLACE_HOOKED_METHOD = "replace_hooked_method";
        public static final String BEFORE_HOOKED_METHOD = "before_hooked_method";
        public static final String AFTER_HOOKED_METHOD = "after_hooked_method";
        public static final String HOOK_FILTERS = "__hook_filters__";
    }

    public static final class DevServer {
        private DevServer() {}
        public static final String MODULE = "dev_server", CLASS = "DevServer";
        public static final String START_SERVER = "start_server", STOP_SERVER = "stop_server";
    }

    public static final class MenuItemTypes {
        private MenuItemTypes() {}
        public static final String MESSAGE_CONTEXT_MENU = "message_context_menu";
        public static final String DRAWER_MENU = "drawer_menu";
        public static final String MAIN_MENU = "main_menu";
        public static final String CHAT_ACTION_MENU = "chat_action_menu";
        public static final String PROFILE_ACTION_MENU = "profile_action_menu";
    }

    public static final class MenuItemProperties {
        private MenuItemProperties() {}
        public static final String MENU_TYPE = "menu_type", ITEM_ID = "item_id";
        public static final String TEXT = "text", SUBTEXT = "subtext", ICON = "icon";
        public static final String ON_CLICK = "on_click", ON_LONG_CLICK = "on_long_click";
        public static final String CONDITION = "condition", PRIORITY = "priority";
    }

    public static final class HookFilterTypes {
        private HookFilterTypes() {}
        public static final String RESULT_IS_NULL = "result_is_null", RESULT_IS_TRUE = "result_is_true";
        public static final String RESULT_IS_FALSE = "result_is_false", RESULT_NOT_NULL = "result_not_null";
        public static final String RESULT_IS_INSTANCE_OF = "result_is_instance_of";
        public static final String RESULT_EQUAL = "result_equal", RESULT_NOT_EQUAL = "result_not_equal";
        public static final String ARGUMENT_IS_NULL = "argument_is_null", ARGUMENT_IS_TRUE = "argument_is_true";
        public static final String ARGUMENT_IS_FALSE = "argument_is_false", ARGUMENT_NOT_NULL = "argument_not_null";
        public static final String ARGUMENT_IS_INSTANCE_OF = "argument_is_instance_of";
        public static final String ARGUMENT_EQUAL = "argument_equal", ARGUMENT_NOT_EQUAL = "argument_not_equal";
        public static final String CONDITION = "condition", OR = "or";
    }
}
