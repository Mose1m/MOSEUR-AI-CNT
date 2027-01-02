package com.example.model

enum class AppTab(val label: String) {
    CORE("Core"),
    STUDIO("Studio"),
    ROUTINE("Routine"),
    SYSTEM("System")
}

enum class AutonomyMode(val label: String, val description: String) {
    OBSERVER("Observer", "Reads & proposes only. Asks before every device action."),
    BALANCED("Balanced", "Runs safe actions instantly. Confirms calls, drafts & calendar."),
    AUTONOMOUS("Autonomous", "Executes authorized workflows fast. Still protects external sends.")
}

enum class DisciplineMode(val label: String, val description: String) {
    DISABLED("Disabled", "No focus reminders or routine interruptions."),
    GENTLE("Gentle", "Quiet visual notices during focus windows."),
    CONTEXTUAL("Contextual", "Explains deadline risk and proposes the next action."),
    ENFORCEMENT("Enforcement", "Starts focus timer and silences cues when overdue.")
}

enum class OpticalStyle(val label: String) {
    MUSI_CORE("Moseur Core"),
    SHARINGAN("Sharingan")
}

enum class OpticalCoreState(val label: String) {
    AMBIENT("Ambient"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    EXECUTING("Executing"),
    VERIFIED("Verified"),
    ADVANCED("Advanced"),
    PAUSED("Paused"),
    QUIET("Quiet")
}

enum class TaskExecutionState(val label: String) {
    QUEUED("QUEUED"),
    PLANNED("PLANNED"),
    WAITING_FOR_APPROVAL("WAITING_FOR_APPROVAL"),
    RUNNING("RUNNING"),
    VERIFYING("VERIFYING"),
    SUCCEEDED("SUCCEEDED"),
    BLOCKED("BLOCKED"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED")
}

enum class VideoStage(val label: String) {
    IDEA("Idea"),
    RESEARCH("Research"),
    SCRIPT("Script"),
    RECORDING("Recording"),
    EDITING("Editing"),
    THUMBNAIL("Thumbnail"),
    SEO("SEO"),
    APPROVAL("Approval"),
    SCHEDULED("Scheduled"),
    PUBLISHED("Published"),
    ANALYSIS("Analysis");

    fun next(): VideoStage {
        val values = entries
        return if (ordinal < values.lastIndex) values[ordinal + 1] else this
    }
}

enum class PaymentStatus(val label: String) {
    UNPAID("Unpaid"),
    INVOICED("Invoiced"),
    CONFIRMED("Confirmed")
}

enum class MemoryConfirmation(val label: String) {
    CONFIRMED("Confirmed"),
    ESTIMATE("Estimate"),
    HYPOTHESIS("Hypothesis")
}

enum class VoiceLocaleOption(val label: String, val languageTag: String) {
    HINGLISH("Hinglish", "en-IN"),
    ENGLISH("English (IN)", "en-IN"),
    HINDI("Hindi", "hi-IN"),
    BENGALI("Bengali", "bn-IN")
}

enum class ConnectorState(val label: String) {
    ACTIVE("Active"),
    READY_VIA_INTENT("Intent Ready"),
    NEEDS_PERMISSION("Needs Permission"),
    REQUIRES_FIREBASE("Requires Firebase"),
    NOT_CONFIGURED("Not Configured")
}

data class MusiSettings(
    val timezone: String = "Asia/Kolkata",
    val personalTimeRange: String = "13:00-15:00",
    val workPrepTime: String = "14:50",
    val workStartTime: String = "15:00",
    val focusReviewTime: String = "15:10",
    val uploadCadenceDays: Int = 3,
    val spendingLimitInr: Int = 0,
    val autonomyMode: AutonomyMode = AutonomyMode.BALANCED,
    val disciplineMode: DisciplineMode = DisciplineMode.CONTEXTUAL,
    val opticalStyle: OpticalStyle = OpticalStyle.MUSI_CORE,
    val voiceLocale: VoiceLocaleOption = VoiceLocaleOption.HINGLISH,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val quietMode: Boolean = false,
    val recordingMode: Boolean = false,
    val dndMode: Boolean = false,
    val privacyPaused: Boolean = false,
    val reducedMotion: Boolean = false,
    val audioTactility: Boolean = true,
    val wakePhraseEnabled: Boolean = false,
    val advancedVisualRequested: Boolean = false,
    val assistantName: String = "Moseur",
    val creatorName: String = "Moseur Rahaman Mondal",
    val customWakeWords: String = "hey moseur, he moseur, moseur, hey muchi, হে মোসৌর, মোসৌর, হে মোসিউর, হে মুচি, हे मोसौर, हे मोसियर",
    val customPersona: String = "Calm, sharp, loyal mobile assistant speaking naturally in English, Bengali, Hindi, and Hinglish.",
    val voiceProvider: String = "PHONE_TTS", // PHONE_TTS | ELEVENLABS | OPENAI_COMPAT
    val selectedTtsVoiceName: String = "",
    val customVoiceApiKey: String = "",
    val customVoiceId: String = "",
    val customVoiceEndpoint: String = "",
    val aiProvider: String = "FIREBASE_GEMINI", // FIREBASE_GEMINI | OPENAI_COMPAT
    val customAiEndpoint: String = "https://openrouter.ai/api/v1",
    val customAiModel: String = "openai/gpt-4o-mini",
    val customAiApiKey: String = ""
) {
    val isSpeechSuppressed: Boolean
        get() = quietMode || recordingMode || dndMode
}

data class DeviceTelemetry(
    val deviceModel: String = "",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val freeStorageGb: Double = 0.0,
    val totalStorageGb: Double = 0.0,
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val networkLabel: String = "Unknown",
    val refreshRateHz: Int = 60,
    val hasTorch: Boolean = false,
    val torchOn: Boolean = false,
    val currentTimeLabel: String = "",
    val currentTimezone: String = ""
)

data class ConnectorHealth(
    val name: String,
    val category: String,
    val status: ConnectorState,
    val detail: String
)

data class RiskAlert(
    val id: String,
    val title: String,
    val evidence: String,
    val proposedAction: String,
    val severityHigh: Boolean
)

data class PendingApprovalAction(
    val id: Long = System.currentTimeMillis(),
    val triggerText: String,
    val summary: String,
    val targetDescription: String,
    val command: ParsedCommand
)

sealed interface ParsedCommand {
    data class SetTorch(val enable: Boolean) : ParsedCommand
    data class ToggleTorch(val ignored: Boolean = true) : ParsedCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : ParsedCommand
    data class SetTimer(val seconds: Int, val label: String) : ParsedCommand
    data class OpenApp(val appName: String, val packageCandidates: List<String>) : ParsedCommand
    data class DialNumber(val target: String) : ParsedCommand
    data class SendSmsDraft(val recipient: String, val message: String) : ParsedCommand
    data class SendEmailDraft(val recipient: String, val subject: String, val body: String) : ParsedCommand
    data class SearchYouTube(val query: String) : ParsedCommand
    data class SearchWeb(val query: String) : ParsedCommand
    data class OpenMaps(val query: String) : ParsedCommand
    data class OpenSettings(val section: String) : ParsedCommand
    data class AdjustVolume(val direction: Int) : ParsedCommand
    data class MediaControl(val action: String) : ParsedCommand
    data object OpenCamera : ParsedCommand
    data class AddCalendarEvent(val title: String, val notes: String) : ParsedCommand
    data object CheckBattery : ParsedCommand
    data object CheckStorage : ParsedCommand
    data object CheckTime : ParsedCommand
    data class AddTask(val title: String) : ParsedCommand
    data class SaveMemory(val note: String) : ParsedCommand
    data object MorningBriefing : ParsedCommand
    data object ToggleSharingan : ParsedCommand
    data object OpenMasterSpec : ParsedCommand
    data class LocalIdentity(val kind: String = "about") : ParsedCommand
    data class AccessibilityAction(val action: String) : ParsedCommand
    data class TapOnScreen(val query: String) : ParsedCommand
    data class PlayYouTubeMusic(val query: String) : ParsedCommand
    data class OpenWhatsAppChat(
        val contactOrPhone: String,
        val message: String,
        val preferBusiness: Boolean,
        val sendNow: Boolean = false
    ) : ParsedCommand
    data class OpenChatInCurrentApp(
        val contactOrPhone: String,
        val message: String = "",
        val sendNow: Boolean = false
    ) : ParsedCommand
    data class TypeMessageAndSend(
        val text: String,
        val sendNow: Boolean = true
    ) : ParsedCommand
    data object TapSendButton : ParsedCommand
    data object ReadScreen : ParsedCommand
    data object StopSession : ParsedCommand
    data class DeepAiQuery(val prompt: String) : ParsedCommand
}
