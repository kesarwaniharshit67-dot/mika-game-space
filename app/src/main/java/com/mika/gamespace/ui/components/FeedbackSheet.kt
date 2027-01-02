package com.mika.gamespace.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.CrashRecord
import com.mika.gamespace.data.CrashReportStore
import com.mika.gamespace.data.LocalAppStrings
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.liquidGlassSurface

@Composable
fun FeedbackSheetContent(
    accent: Color,
    initialCategoryIndex: Int = 0,
    prefillCrash: CrashRecord? = null,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val tp = LocalThemePalette.current
    val s = LocalAppStrings.current
    val categories = remember(s) {
        listOf(
            s.catBug to "bug_report.yml",
            s.catGraphics to "bug_report.yml",
            s.catVoice to "bug_report.yml",
            s.catSuggestion to "feature_request.yml"
        )
    }

    var selectedCatIdx by remember { mutableIntStateOf(initialCategoryIndex.coerceIn(0, categories.lastIndex)) }
    var description by remember { mutableStateOf("") }
    var includeDevice by remember { mutableStateOf(true) }
    val latestCrash = remember(prefillCrash) {
        prefillCrash ?: CrashReportStore.loadAll(context).firstOrNull()
    }
    var includeCrash by remember { mutableStateOf(prefillCrash != null) }

    val deviceSummary = remember(context) { CrashReportStore.buildDeviceSummary(context) }
    val selectedCategory = categories[selectedCatIdx]

    val reportBody = remember(selectedCategory, description, includeDevice, includeCrash, latestCrash, deviceSummary) {
        buildString {
            appendLine("### Category: ${selectedCategory.first}")
            appendLine()
            if (description.isNotBlank()) {
                appendLine(description.trim())
                appendLine()
            }
            if (includeDevice) {
                appendLine("### Device Info (Non-personal)")
                appendLine("```")
                appendLine(deviceSummary)
                appendLine("```")
                appendLine()
            }
            if (includeCrash && latestCrash != null) {
                appendLine("### Last Crash Log (Redacted)")
                appendLine("```")
                appendLine(latestCrash.log.take(2800))
                appendLine("```")
            }
        }.trim()
    }

    val issueTitle = remember(selectedCategory, description) {
        val snippet = description.trim().lineSequence().firstOrNull()?.take(60).orEmpty()
        if (snippet.isNotBlank()) "[${selectedCategory.first}] $snippet"
        else "[${selectedCategory.first}] Mika Game Space report"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, tint = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(s.feedbackTitle, style = MaterialTheme.typography.titleLarge)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        Text(s.feedbackSubtitle, style = MaterialTheme.typography.bodySmall, color = MikaColors.TextSecondary)

        Text(s.feedbackCategoryLabel, style = MaterialTheme.typography.labelMedium, color = MikaColors.TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEachIndexed { idx, (label, _) ->
                val selected = idx == selectedCatIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent.copy(alpha = 0.2f) else tp.tileSurface)
                        .border(1.dp, if (selected) accent else tp.cardBorder, RoundedCornerShape(10.dp))
                        .clickable { selectedCatIdx = idx }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) accent else MikaColors.TextPrimary
                    )
                }
            }
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it.take(1500) },
            placeholder = { Text(s.feedbackHint, style = MaterialTheme.typography.bodySmall) },
            minLines = 3,
            maxLines = 5,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = tp.cardBorder,
                focusedTextColor = MikaColors.TextPrimary,
                unfocusedTextColor = MikaColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { includeDevice = !includeDevice },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = includeDevice,
                onCheckedChange = { includeDevice = it },
                colors = CheckboxDefaults.colors(checkedColor = accent)
            )
            Text(s.feedbackIncludeDevice, style = MaterialTheme.typography.bodySmall, color = MikaColors.TextPrimary)
        }

        if (latestCrash != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { includeCrash = !includeCrash },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = includeCrash,
                    onCheckedChange = { includeCrash = it },
                    colors = CheckboxDefaults.colors(checkedColor = accent)
                )
                Text(
                    text = "${s.feedbackIncludeCrash} (${latestCrash.summary.take(36)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MikaColors.TextPrimary
                )
            }
        }

        Text(s.feedbackPreviewLabel, style = MaterialTheme.typography.labelSmall, color = MikaColors.TextSecondary)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp, max = 140.dp)
                .liquidGlassSurface(
                    shape = tp.shape(12),
                    baseColor = Color(0xFF14181E),
                    accent = accent,
                    alpha = 0.62f
                )
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Text(
                text = CrashReportStore.redactSecrets(reportBody),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFFD5DCE6)
                )
            )
        }

        Text(
            text = s.feedbackPrivacyNote,
            style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary)
        )

        Button(
            onClick = {
                val opened = CrashReportStore.openGitHubIssue(
                    context = context,
                    title = issueTitle,
                    body = reportBody,
                    template = selectedCategory.second
                )
                if (!opened) {
                    CrashReportStore.copyToClipboard(context, "Mika Feedback Report", "$issueTitle\n\n$reportBody")
                    onShowMessage(s.feedbackNoBrowser)
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = com.mika.gamespace.ui.theme.LocalThemePalette.current.onPrimary
            ),
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(s.feedbackOpenGithub, fontWeight = FontWeight.Bold)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    CrashReportStore.shareTextReport(context, issueTitle, reportBody)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = MikaColors.TextPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(s.feedbackShare, color = MikaColors.TextPrimary)
            }
            OutlinedButton(
                onClick = {
                    CrashReportStore.copyToClipboard(context, "Mika Feedback Report", "$issueTitle\n\n$reportBody")
                    onShowMessage(s.feedbackCopied)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = MikaColors.TextPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text(s.feedbackCopy, color = MikaColors.TextPrimary)
            }
        }
    }
}

@Composable
fun CrashRecoveryDialog(
    record: CrashRecord,
    accent: Color,
    onReport: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val tp = com.mika.gamespace.ui.theme.LocalThemePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tp.cardSolid,
        title = { Text(s.crashDialogTitle, color = MikaColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.crashDialogBody, style = MaterialTheme.typography.bodySmall, color = MikaColors.TextSecondary)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tp.shape(10))
                        .background(tp.bgBottom)
                        .border(1.dp, tp.cardBorder, tp.shape(10))
                        .padding(10.dp)
                ) {
                    Text(
                        text = record.summary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFFF8F8F)
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onReport,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
            ) {
                Text(s.crashDialogReport, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCopy) {
                    Text(s.crashDialogCopy, color = MikaColors.TextPrimary)
                }
                TextButton(onClick = onDismiss) {
                    Text(s.crashDialogDismiss, color = MikaColors.TextSecondary)
                }
            }
        }
    )
}
