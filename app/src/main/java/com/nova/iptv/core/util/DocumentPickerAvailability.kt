package com.nova.iptv.core.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Storage Access Framework (SAF) availability.
 *
 * Android TV ships no DocumentsUI, yet the platform still *resolves*
 * `ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT`: TV builds register stub activities in
 * `com.google.android.tv.frameworkpackagestubs` (`Stubs$DocumentsStub`). Launching one starts the
 * stub, which does nothing but raise the system toast
 * **"You don't have an app that can do this"** and finish — no `ActivityNotFoundException` is
 * thrown, so wrapping `ActivityResultLauncher.launch()` in a try/catch can never help. The intent
 * has to be checked *before* it is sent and the caller must offer its own storage browser
 * (`LocalMediaRepository` / `LocalMediaBrowser`) instead.
 *
 * `ACTION_OPEN_DOCUMENT_TREE` is the opposite case: on TV it usually does not resolve at all, so a
 * plain "is there a real handler?" check is enough there.
 *
 * Reference: CommonsWare, "Storage Access Framework, Missing in Action"
 * (https://commonsware.com/blog/2017/12/27/storage-access-framework-missing-action.html)
 */
object DocumentPickerAvailability {

    /** True when a real (non-stub) system document picker can open `mimeType`. */
    fun hasOpenDocumentPicker(context: Context, mimeType: String = "*/*"): Boolean =
        hasRealHandler(
            context,
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mimeType),
        )

    /** True when a real (non-stub) system document picker can create a file. */
    fun hasCreateDocumentPicker(context: Context): Boolean =
        hasRealHandler(
            context,
            Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json"),
        )

    /** True when a real (non-stub) system folder picker exists. */
    fun hasOpenDocumentTreePicker(context: Context): Boolean =
        hasRealHandler(context, Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))

    private fun hasRealHandler(context: Context, intent: Intent): Boolean =
        runCatching {
            context.packageManager
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .any { resolve ->
                    val info = resolve.activityInfo ?: return@any false
                    !isStubHandler(info.packageName.orEmpty(), info.name.orEmpty())
                }
        }.getOrDefault(false)

    /**
     * The TV framework stub advertises `ACTION_OPEN_DOCUMENT` but only shows the
     * "You don't have an app that can do this" toast. Filter it out so callers can fall back to
     * the in-app browser.
     */
    internal fun isStubHandler(packageName: String, className: String): Boolean {
        val pkg = packageName.lowercase()
        val cls = className.lowercase()
        return pkg.contains("frameworkpackagestubs") ||
            pkg.contains("stubs") ||
            pkg.endsWith(".stub") ||
            cls.contains("stub")
    }
}
