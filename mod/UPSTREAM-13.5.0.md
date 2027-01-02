# Telegram 13.5.0 preparation

Upstream: `TelegramMessenger/Telegram-Android` commit `6121048fa20114a8a44534ffad0758a5587be63d` (13.5.0, build 7494).
Current Telegyou base: Telegram 13.4.0 (`378037ad`, build 7371).

The upstream range changes 2,911 paths. It introduces `org.telegram.tlgen` and new round-video UI (`RoundVideoShapes`, `VideoMessageShapeIsland`, and changes to `RoundVideoProgressView`, `TelegramRoundVideoUpload`, camera controller, and timeline). The new UI cannot be copied into the 13.4.0 client alone: its recorder and protocol dependencies must move together.

The upstream source is merged into `upgrade/telegram-13.5`. Old `ConnectionSocket` files were removed with the new network architecture. `LoginActivity` was restored from upstream TLGen code after the old 13.4 login patch produced incompatible mixed types. The direct code-page transition and basic diagnostic events were then reapplied. The remaining Telegyou scripts need review against the new source anchors. Validate both standard and plugin APKs before merging into master.

For the round-video redesign, use the upstream shape and timeline architecture as the integration target. Apply Telegyou's Material 3 colors to the shape selector and controls after the upstream recorder works; do not graft only the visual classes onto 13.4.0.

`mod/121-camera-header.sh` now skips its legacy recorder edits when `RoundVideoShapes` is present. `mod/122-round-video-135.sh` applies Telegyou's Material 3 colors to the upstream shape selector and recording progress only when that module exists. The patch was checked twice against the upstream 13.5.0 source to verify repeatable application. The current 13.4.0 build keeps its existing round-video controls.

The round-video Material 3 style now has its own `round_video_m3` switch in Design. It controls the Telegyou palette and a gentler shape spring and selector movement. The shape mask and progress arc both use Telegram's new round-video architecture, as shown in the user-supplied recording. Upstream shape selection still depends on Telegram's server capability and is not forced on.

Additional user reports from builds 7884–7885 show repeated pairing HTTP 403 on several Android versions, with both JSON and non-JSON responses. The same reports contain native exits with signal/status 6 and 11 but no native backtrace. Two Java stacks attached to build 7885 reports identify older builds 7862 and 7866; they must not be treated as current crash causes. The local crash diagnostics change filters stale Java stacks and attempts to attach native backtraces. The 403 responses need server-side request logs and regional network checks before their cause can be assigned.

At 2027-01-01 19:11:03–06 UTC, matching one reported 403 window, the Neon function invocation log contained 13 completed requests, all with status 200; no 403 reached the function in that interval. This does not identify the rejecting hop, but it argues against the function itself returning that 403. Pairing diagnostics now distinguish a non-JSON HTML response from other non-JSON responses without recording the response body, code, or account identifier.

The upgrade branch is not a release. Quick Java check run 53198061874 failed during `compileDebugJavaWithJavac`: the first 100 errors include Telegyou and fork classes still referring to protocol types removed from `TLRPC` in favor of `TLGen`, plus changed profile APIs. No APK has been built or tested from this branch. Complete the protocol migration and repeat the Java check before merging into master.

Migration progress: common Telegyou references are converted to generated TL types on the 13.5 build, and the account switch, profile styling, dialog recovery, chat history, navigation, and capture patches were adapted to upstream anchors. The round-video patch and the affected source patch scripts were checked for repeatable application. Quick Java check 53282744833 reached five errors; their navigation, capture-owner and update-status causes were addressed in commit cdd1fca6. Further Java checks and APK builds are required, followed by device testing of recording, shape selection, sending and playback before release. The 13.5 branch remains an integration branch until these checks pass.

Quick Java check 53283135342 passed for commit 82a956bc. The 13.5 patch modules completed without module-error warnings; full standard and plugin APK build 53283583647 is running for the same code. Runtime validation on an Android device remains necessary.

Plugin integration: the Telegram 13.5 network and update event hooks were adapted in commit 621ef977. Quick plugin Java check 53284315228 passed; standard and plugin APK build 53284262672 runs against that code. Device testing is still required.
