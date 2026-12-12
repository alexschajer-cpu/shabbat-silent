package app.shabbatsilent

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.core.content.edit
import app.shabbatsilent.engine.ModeControl
import app.shabbatsilent.engine.ModeLine

/**
 * The app's own "Shabbat" mode: a system Do Not Disturb rule (AutomaticZenRule) that this
 * app owns and switches on and off. On Android 15+ it appears in Settings > Modes with its
 * own icon; on 12 to 14 it appears as a Do Not Disturb schedule. What gets through
 * (contacts, alarms, apps) is customised by the user in system Settings, not in this app.
 */
class ShabbatMode(private val context: Context) : ModeControl {

    private val nm = context.getSystemService(NotificationManager::class.java)
    private val prefs = context.getSharedPreferences("shabbat_mode", Context.MODE_PRIVATE)

    /** The user has granted Do Not Disturb access to this app. */
    val hasAccess: Boolean get() = nm.isNotificationPolicyAccessGranted

    /** The rule id, if the rule exists. Null if never created, or the user deleted the mode. */
    val ruleId: String?
        get() = prefs.getString(KEY_RULE_ID, null)?.takeIf { hasAccess && nm.getAutomaticZenRule(it) != null }

    /**
     * True when the user has switched "Allow Shabbat mode" off in system settings. The rule
     * then ignores everything this app sends.
     */
    val disabledInSettings: Boolean
        get() = ruleId?.let { nm.getAutomaticZenRule(it)?.isEnabled == false } ?: false

    /** The state this app last asked the system for. Only used to log changes. */
    private val lastSetActive: Boolean get() = prefs.getBoolean(KEY_ACTIVE, false)

    /** The mode's real state on Android 15+, including a switch made by hand. */
    override val isOn: Boolean?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) isActive else null

    /** True while the mode is on (before Android 15: what the app last asked for). */
    val isActive: Boolean
        get() {
            val id = ruleId ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                nm.getAutomaticZenRuleState(id) == Condition.STATE_TRUE
            } else {
                prefs.getBoolean(KEY_ACTIVE, false) // No system API to read it back before 15.
            }
        }

    /**
     * The user deleted the mode in Settings. It isn't recreated behind their back: the app
     * says so and offers to restore it ([restore]).
     */
    var deletedByUser: Boolean
        get() = prefs.getBoolean(KEY_DELETED, false)
        set(value) = prefs.edit { putBoolean(KEY_DELETED, value) }

    /** Recreates a mode the user deleted, at their request. */
    fun restore(): String? {
        deletedByUser = false
        return ensureRule()
    }

    /**
     * Creates the mode if it doesn't exist yet. Returns its id, or null without access or
     * when the user deleted it.
     */
    fun ensureRule(): String? {
        if (!hasAccess) return null
        ruleId?.let { return it }
        if (deletedByUser) return null
        val id = nm.addAutomaticZenRule(buildRule())
        // A new rule starts off. Forget what was sent to any old one (deleted by the user, or
        // removed by Android when Modes access was revoked), so the scheduler sends it again.
        prefs.edit {
            putString(KEY_RULE_ID, id)
            putBoolean(KEY_ACTIVE, false)
            remove(KEY_NAME)
        }
        return id
    }

    override fun setOn(on: Boolean) = setActive(on)

    fun setActive(active: Boolean) {
        val id = ensureRule() ?: return
        val changed = active != lastSetActive
        nm.setAutomaticZenRuleState(id, condition(active))
        prefs.edit { putBoolean(KEY_ACTIVE, active) }
        if (changed) EventLog(context).add(if (active) "App turned the mode on" else "App turned the mode off")
    }

    /**
     * Sets the mode's name (e.g. "Shabbat Miketz") and the line shown under it in Quick
     * Settings and Settings > Modes (Android 15+). Reads the rule back first and changes only
     * these two, so the user's own choices (people, apps, alarms) are kept. If the user has
     * renamed the mode, their name is kept.
     *
     * Careful: Android forgets the on/off state the app last sent whenever the app updates
     * its mode, so the mode drops to off (unless the user switched it on by hand). ModeSync
     * sends the state again whenever this returns true.
     *
     * @return true if the rule was updated.
     */
    override fun setLabels(name: String, line: ModeLine): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        val description = ModeText.line(context, line)
        val id = ruleId ?: return false
        val rule = nm.getAutomaticZenRule(id) ?: return false
        // A name that isn't the last one the app set means the user renamed the mode.
        val ourName = prefs.getString(KEY_NAME, null) ?: context.getString(R.string.mode_name)
        val newName = if (rule.name == ourName) name else rule.name
        if (rule.name == newName && rule.triggerDescription == description) return false
        nm.updateAutomaticZenRule(
            id, AutomaticZenRule.Builder(rule).setName(newName).setTriggerDescription(description).build(),
        )
        if (newName == name) prefs.edit { putString(KEY_NAME, name) }
        return true
    }

    /**
     * Opens the system page where the user chooses who and what can get through.
     * Android 15+ has a page for this mode; older versions get the general Do Not Disturb
     * settings, falling back to sound settings if a manufacturer has hidden that page.
     */
    fun openSettings(from: Context) {
        val id = ruleId
        val candidates = buildList {
            if (id != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                add(Intent(Settings.ACTION_AUTOMATIC_ZEN_RULE_SETTINGS).putExtra(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID, id))
            }
            add(Intent("android.settings.ZEN_MODE_SETTINGS"))
            add(Intent(Settings.ACTION_SOUND_SETTINGS))
        }
        from.openFirst(*candidates.toTypedArray())
    }

    private fun buildRule(): AutomaticZenRule {
        val name = context.getString(R.string.mode_name)
        val configActivity = ComponentName(context, MainActivity::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            AutomaticZenRule.Builder(name, CONDITION_ID)
                .setType(AutomaticZenRule.TYPE_SCHEDULE_TIME)
                .setIconResId(MODE_ICON)
                .setTriggerDescription(context.getString(R.string.mode_trigger_description))
                .setConfigurationActivity(configActivity)
                .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                .setZenPolicy(defaultPolicy())
                .setManualInvocationAllowed(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AutomaticZenRule(
                name, null, configActivity, CONDITION_ID, defaultPolicy(),
                NotificationManager.INTERRUPTION_FILTER_PRIORITY, true,
            )
        }
    }

    /**
     * Starting point only; the user can change all of it in Settings > Modes.
     * Starred contacts and repeat callers get through so a real emergency can reach you.
     * Alarms stay on, since people set them before Shabbat.
     */
    private fun defaultPolicy(): ZenPolicy = ZenPolicy.Builder()
        .allowCalls(ZenPolicy.PEOPLE_TYPE_STARRED)
        .allowRepeatCallers(true)
        .allowMessages(ZenPolicy.PEOPLE_TYPE_NONE)
        .allowConversations(ZenPolicy.CONVERSATION_SENDERS_NONE)
        .allowAlarms(true)
        .allowMedia(true)
        .allowSystem(false)
        .allowReminders(false)
        .allowEvents(false)
        .build()

    private fun condition(active: Boolean): Condition {
        val state = if (active) Condition.STATE_TRUE else Condition.STATE_FALSE
        val summary = context.getString(if (active) R.string.mode_on_summary else R.string.mode_off_summary)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Condition(CONDITION_ID, summary, state, Condition.SOURCE_SCHEDULE)
        } else {
            Condition(CONDITION_ID, summary, state)
        }
    }

    companion object {
        private const val KEY_RULE_ID = "rule_id"
        private const val KEY_ACTIVE = "active"
        private const val KEY_DELETED = "deleted_by_user"
        private const val KEY_NAME = "name"
        private val CONDITION_ID: Uri = "condition://app.shabbatsilent/shabbat".toUri()

        /** Shown in the status bar and Quick Settings while the mode is on. */
        val MODE_ICON = R.drawable.ic_mode_candles
    }
}
