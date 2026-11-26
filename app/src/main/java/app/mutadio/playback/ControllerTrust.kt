package app.mutadio.playback

/**
 * Who may receive Mutadio's custom session commands and the standard player
 * command set.
 *
 * Media3's `ControllerInfo.isTrusted` covers system and notification-listener
 * controllers. The app's own MediaController is same-package/same-UID but is
 * not "trusted" by that flag in 1.5.1, so it is admitted explicitly. A
 * controller that is neither is a third-party app: it gets no custom commands
 * and no standard setMediaItem/prepare/play commands.
 */
internal object ControllerTrust {

    fun isPrivileged(
        isTrusted: Boolean,
        packageName: String,
        uid: Int,
        appPackageName: String,
        appUid: Int,
    ): Boolean = isTrusted || (packageName == appPackageName && uid == appUid)
}
