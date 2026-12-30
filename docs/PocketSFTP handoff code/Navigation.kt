package app.pocketsftp.ui

/** Full screens. Screen IDs match the design canvas. */
sealed class Route(val path: String) {
    data object Welcome : Route("welcome")                     // S01
    data object EditComputer : Route("computer/edit")          // S02, S03, S04, S21
    data object KeySetup : Route("computer/key")               // S06
    data object ChangedIdentity : Route("computer/changed")    // S05
    data object PhoneAccess : Route("phone/access")            // S27
    data object PhoneFiles : Route("phone?path={path}")        // S28, S29 (Phone tab, home)
    data object Files : Route("files?path={path}")             // S07, S08, S20 (Computer tab)
    data object FolderPicker : Route("computer/pick-folder")   // S30
    data object Transfers : Route("transfers")                 // S14
    data object Summary : Route("transfers/summary/{batchId}") // S16
    data object ShareTarget : Route("share")                   // S17
    data object Computers : Route("computers")                 // S22
    data object Settings : Route("settings")                   // S23
    data object Help : Route("help")                           // S24
    data object Discovery : Route("discovery")                 // S25, v1.1
    data object Backup : Route("backup")                       // S26, v1.1
}

/** Sheets and dialogs shown over a screen (screen state, not destinations). */
sealed interface Overlay {
    data object LocalNetworkRationale : Overlay                    // S03
    data class VerifyIdentity(val fingerprint: String) : Overlay   // S04
    data object AddMenu : Overlay                                  // S09
    data object NewFolder : Overlay                                // S10
    data class ConfirmDelete(val paths: List<String>) : Overlay    // S11
    data class Rename(val path: String) : Overlay                  // S12
    data object ConfirmUpload : Overlay                            // S13
    data class Conflict(val transferId: Long) : Overlay            // S15
    data object ConfirmDownload : Overlay                          // S18
    data object ViewOptions : Overlay                              // S07 overflow
}

enum class TransferState { QUEUED, ACTIVE, PAUSED, WAITING_NETWORK, CONFLICT, DONE, SKIPPED, FAILED }

enum class ConflictChoice { KEEP_BOTH, REPLACE, SKIP }

enum class ConnectionError {
    UNREACHABLE, REFUSED, LOGIN_REJECTED, SFTP_DISABLED, HOST_KEY_CHANGED, LOCAL_NETWORK_DENIED
}
