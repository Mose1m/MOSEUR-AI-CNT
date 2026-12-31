package com.example.core

import com.example.data.local.SponsorEntity
import com.example.data.local.TaskEntity
import com.example.data.local.VideoProjectEntity
import com.example.model.DeviceTelemetry
import com.example.model.PaymentStatus
import com.example.model.RiskAlert
import com.example.model.VideoStage

object PredictEngine {

    fun analyze(
        tasks: List<TaskEntity>,
        videos: List<VideoProjectEntity>,
        sponsors: List<SponsorEntity>,
        telemetry: DeviceTelemetry
    ): List<RiskAlert> {
        val alerts = mutableListOf<RiskAlert>()

        // Real hardware telemetry alerts
        if (telemetry.batteryPercent in 1..20 && !telemetry.isCharging) {
            alerts.add(
                RiskAlert(
                    id = "bat_low",
                    title = "Battery low (${telemetry.batteryPercent}%)",
                    evidence = "Unplugged on ${telemetry.deviceModel}",
                    proposedAction = "Switch to Battery Saver or pause continuous wake-word listening.",
                    severityHigh = telemetry.batteryPercent <= 12
                )
            )
        }
        if (telemetry.totalStorageGb > 0 && telemetry.freeStorageGb < 3.0) {
            alerts.add(
                RiskAlert(
                    id = "storage_low",
                    title = "Low phone storage (${String.format("%.1f", telemetry.freeStorageGb)} GB free)",
                    evidence = "Total ${String.format("%.0f", telemetry.totalStorageGb)} GB",
                    proposedAction = "Offload finished 4K B-roll clips before next recording.",
                    severityHigh = telemetry.freeStorageGb < 1.5
                )
            )
        }

        // Open high-priority tasks
        val highTasks = tasks.filter { !it.isDone && it.priority.equals("HIGH", ignoreCase = true) }
        if (highTasks.isNotEmpty()) {
            alerts.add(
                RiskAlert(
                    id = "tasks_high",
                    title = "${highTasks.size} high-priority task(s) open",
                    evidence = highTasks.take(2).joinToString(" • ") { it.title },
                    proposedAction = "Start a 25-min focus timer in Routine to knock out the top blocker.",
                    severityHigh = highTasks.size >= 3
                )
            )
        }

        // Video pipeline missing thumbnail/SEO before schedule
        val bottleneckVideos = videos.filter {
            val stage = runCatching { VideoStage.valueOf(it.stageName) }.getOrDefault(VideoStage.IDEA)
            stage == VideoStage.EDITING || stage == VideoStage.THUMBNAIL
        }
        if (bottleneckVideos.isNotEmpty()) {
            alerts.add(
                RiskAlert(
                    id = "video_bottleneck",
                    title = "${bottleneckVideos.size} video(s) near upload bottleneck",
                    evidence = bottleneckVideos.joinToString(", ") { "${it.title} (${it.stageName})" },
                    proposedAction = "Finalize thumbnail & SEO pack early to protect your upload cadence.",
                    severityHigh = false
                )
            )
        }

        // Unpaid or invoiced sponsors
        val pendingSponsors = sponsors.filter { it.paymentStatus != PaymentStatus.CONFIRMED.name }
        if (pendingSponsors.isNotEmpty()) {
            val totalPending = pendingSponsors.sumOf { it.feeInr }
            alerts.add(
                RiskAlert(
                    id = "sponsors_pending",
                    title = "${pendingSponsors.size} sponsor payment(s) unconfirmed",
                    evidence = if (totalPending > 0) "INR $totalPending pending / invoiced" else "Check invoice & approval status",
                    proposedAction = "Open Sponsor tab and prepare a polite follow-up email draft.",
                    severityHigh = pendingSponsors.any { it.paymentStatus == PaymentStatus.INVOICED.name }
                )
            )
        }

        return alerts
    }
}
