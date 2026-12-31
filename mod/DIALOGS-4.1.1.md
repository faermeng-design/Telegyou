Telegyou 4.1.1 dialog visibility and proxy sponsors

Cached dialogs previously disappeared from folder lists when their last message predated dialogsLoadedTillDate. A stalled subsequent page made that apparent disappearance last indefinitely. The date cutoff is removed from sortDialogs. Normal membership, deletion, folders, archive and explicit unread filters still apply. Pagination offsets and end-of-list state remain unchanged.

The upstream sorter skips null-chat sorts in the background. DialogsActivity now rebuilds its derived folder lists before notifying adapters on resume. Transient page failures notify the UI after clearing the loading state. Exhausted page loads can restart on foreground or connected transport events, only for active accounts, only for failed unfinished folders, and with a thirty-second shared cooldown. Permanent RPC errors are not automatic reconnect retry candidates.

Proxy promotions are rejected before the promo peer request and database write. Their suggestions are still processed and non-proxy announcements retain upstream behavior. Old proxy promotion metadata is removed on startup. Existing channel membership and user pins are not changed. This does not stop a proxy operator from changing its own network behavior.

Regression checks execute the generated recovery method and proxy response branch on the JVM. Full mod and plugin suites, generated Java compilation and APK packaging checks supplement these tests. No user report includes a diagnostic trace identifying every possible missing-chat cause, so real-device testing remains necessary.
