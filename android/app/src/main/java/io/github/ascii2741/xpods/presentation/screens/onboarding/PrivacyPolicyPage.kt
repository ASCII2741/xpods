package io.github.ascii2741.xpods.presentation.screens.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.utils.XpodsLinks

@Composable
fun PrivacyPolicyPage(
    onForward: () -> Unit
) {
    OnboardingPageLayout(
        title = stringResource(R.string.privacy_policy),
        actions = {
            StyledButton(
                onClick = onForward,
                modifier = Modifier.fillMaxWidth(),
                materialButtonStyle = MaterialButtonStyle.Filled
            ) {
                Text(stringResource(R.string.i_agree))
            }
        }
    ) {
        PrivacyPolicyContent()
    }
}

/**
 * The Xpods privacy policy (res/values/privacy_policy.xml, kept in step with PRIVACY.md).
 * Sections for features a flavor leaves out are not shown. Does not scroll by itself.
 */
@Composable
fun PrivacyPolicyContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val playBuild = BuildConfig.PLAY_BUILD

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left out when xpods_privacy_effective_date is blank or still a {placeholder}.
        val effectiveDate = stringResource(R.string.xpods_privacy_effective_date)
        if (effectiveDate.isNotBlank() && !effectiveDate.startsWith("{")) {
            Text(
                text = stringResource(R.string.policy_effective, effectiveDate),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary
            )
        }

        PolicySection(R.string.policy_short_version_title, stringResource(R.string.policy_short_version_body))
        PolicySection(R.string.policy_stored_title, stringResource(R.string.policy_stored_body))
        PolicySection(
            R.string.policy_internet_title,
            stringResource(R.string.policy_internet_body) + "\n\n" +
                stringResource(if (playBuild) R.string.policy_internet_play else R.string.policy_internet_foss)
        )
        PolicySection(R.string.policy_bluetooth_title, stringResource(R.string.policy_bluetooth_body))
        PolicySection(R.string.policy_calls_title, stringResource(R.string.policy_calls_body))
        if (BuildConfig.FEATURE_HEART_RATE) {
            PolicySection(R.string.policy_heart_rate_title, stringResource(R.string.policy_heart_rate_body))
        }
        if (BuildConfig.FEATURE_HEALTH_CONNECT) {
            PolicySection(R.string.policy_health_connect_title, stringResource(R.string.policy_health_connect_body))
        }
        PolicySection(R.string.policy_recordings_title, stringResource(R.string.policy_recordings_body))
        PolicySection(R.string.policy_camera_title, stringResource(R.string.policy_camera_body))
        if (BuildConfig.FEATURE_NOTIFICATION_ACCESS) {
            PolicySection(R.string.policy_announce_title, stringResource(R.string.policy_announce_body))
        }
        PolicySection(R.string.policy_translation_title, stringResource(R.string.policy_translation_body))
        PolicySection(R.string.policy_find_title, stringResource(R.string.policy_find_body))
        PolicySection(R.string.policy_hearing_check_title, stringResource(R.string.policy_hearing_check_body))
        PolicySection(R.string.policy_logs_title, stringResource(R.string.policy_logs_body))
        PolicySection(
            R.string.policy_payments_title,
            stringResource(R.string.policy_payments_body) +
                // The Buy me a coffee row exists only while a donate URL is set (not in the Play build).
                if (XpodsLinks.donateUrl(context).isNotBlank()) {
                    " " + stringResource(R.string.policy_payments_donate)
                } else ""
        )
        PolicySection(
            R.string.policy_contact_dev_title,
            stringResource(R.string.policy_contact_dev_body) +
                // The contact form exists only while a support email is set.
                if (XpodsLinks.contactEmail(context).isNotBlank()) {
                    " " + stringResource(R.string.policy_contact_dev_email)
                } else ""
        )
        PolicySection(R.string.policy_permissions_title, stringResource(R.string.policy_permissions_body))
        PolicySection(R.string.policy_children_title, stringResource(R.string.policy_children_body))
        PolicySection(R.string.policy_changes_title, stringResource(R.string.policy_changes_body))
        PolicySection(R.string.policy_about_title, stringResource(R.string.policy_about_body))
        PolicySection(
            R.string.policy_contact_title,
            stringResource(R.string.policy_contact_body, XpodsLinks.contact(context))
        )
    }
}

@Composable
private fun PolicySection(@StringRes title: Int, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(title),
            style = Xpods.type.cardTitle,
            color = Xpods.colors.text,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = body,
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary
        )
    }
}
