/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.ascii2741.xpods.R

/**
 * Every contact address and outside link the app shows. The values live in
 * res/values/xpods_brand.xml so they are filled in once, before release.
 */
object XpodsLinks {
    /** Support email, or "" while none is set. */
    fun contactEmail(c: Context): String = c.getString(R.string.xpods_contact_email)

    fun issuesUrl(c: Context): String = c.getString(R.string.xpods_issues_url)

    /** Buy Me a Coffee page, or "" where donation links are not allowed (the play flavor). */
    fun donateUrl(c: Context): String = c.getString(R.string.xpods_donate_url)

    fun projectUrl(c: Context): String = c.getString(R.string.xpods_project_url)

    fun licenseUrl(c: Context): String = c.getString(R.string.xpods_license_url)

    fun privacyUrl(c: Context): String = c.getString(R.string.xpods_privacy_url)

    /** Email when set, otherwise the issues URL. */
    fun contact(c: Context): String = contactEmail(c).ifBlank { issuesUrl(c) }

    /** The "new issue" form, pre-filled with [query] (for example "template" to a file name). */
    fun newIssueUrl(c: Context, vararg query: Pair<String, String>): String {
        val builder = Uri.parse(issuesUrl(c)).buildUpon().appendPath("new")
        query.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
        return builder.build().toString()
    }

    /** A draft email to the developer, or null while no contact email is set. */
    fun emailIntent(c: Context, subject: String, body: String): Intent? {
        val email = contactEmail(c)
        if (email.isBlank()) return null
        return Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }
}
