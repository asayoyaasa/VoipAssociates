package com.voipassociates.sip.sip

import android.app.Notification
import android.app.NotificationChannel
import android.util.Log
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.voipassociates.sip.MainActivity
import com.voipassociates.sip.data.model.CallLog
import com.voipassociates.sip.data.model.CallState
import com.voipassociates.sip.data.model.CallStatus
import com.voipassociates.sip.data.model.CallType
import com.voipassociates.sip.data.repository.AccountRepository
import com.voipassociates.sip.data.repository.CallLogRepository
import com.voipassociates.sip.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class SipService : Service() {

    @Inject lateinit var sipManager: SipManager
    @Inject lateinit var accountRepository: AccountRepository
    @Inject lateinit var callLogRepository: CallLogRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val binder = LocalBinder()
    private var ringtone: android.media.Ringtone? = null
    private lateinit var networkMonitor: NetworkMonitor
    private var audioFocusRequest: AudioFocusRequest? = null  // [C6]

    // Call log tracking
    private var pendingLog: CallLog? = null
    private var callAnswered = false
    private var pendingLogId: Long = -1

    inner class LocalBinder : Binder() {
        fun getService(): SipService = this@SipService
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        startForeground(NOTIF_SIP, buildSipNotification(getString(R.string.notif_sip_connecting)))

        sipManager.initialize()

        networkMonitor = NetworkMonitor(this) { sipManager.reRegisterAll() }
        networkMonitor.start()

        // [H3] Wrap account load in try/catch — an unhandled DB exception here would leave
        // zero accounts registered with no visible feedback to the user.
        serviceScope.launch(Dispatchers.IO) {
            try {
                val accounts = accountRepository.getEnabledAccounts()
                withContext(Dispatchers.Main) { sipManager.registerAll(accounts) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load accounts for registration", e)
                withContext(Dispatchers.Main) { updateSipNotification(getString(R.string.notif_sip_reg_failed)) }
            }
        }

        observeRegistrationState()
        observeIncomingCalls()
        observeCallState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ANSWER -> {
                sipManager.answer()
                stopRinging()
                cancelIncomingCallNotification()
            }
            ACTION_DECLINE -> {
                sipManager.hangup()
                stopRinging()
                cancelIncomingCallNotification()
            }
            ACTION_CLEAR_MISSED -> {
                getSystemService(NotificationManager::class.java).cancel(NOTIF_MISSED)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        stopRinging()
        networkMonitor.stop()
        serviceScope.cancel()
        sipManager.destroy()
    }

    private fun observeRegistrationState() {
        serviceScope.launch {
            sipManager.registrationState.collect { registered ->
                updateSipNotification(
                    getString(if (registered) R.string.notif_sip_registered else R.string.notif_sip_not_registered)
                )
            }
        }
    }

    private fun observeIncomingCalls() {
        serviceScope.launch {
            sipManager.incomingCaller.collect { caller ->
                if (caller != null) {
                    val accountId = sipManager.incomingAccountId.value
                        ?: sipManager.defaultAccountId.value
                        ?: 0L
                    val accountLabel = sipManager.getAccountLabel(accountId) ?: ""
                    showIncomingCallNotification(caller, accountLabel)
                    startRinging()
                    pendingLog = CallLog(
                        number = caller,
                        type = CallType.INCOMING,
                        status = CallStatus.MISSED,
                        startTime = System.currentTimeMillis(),
                        accountId = accountId
                    )
                    callAnswered = false
                } else {
                    cancelIncomingCallNotification()
                    stopRinging()
                }
            }
        }
    }

    private fun observeCallState() {
        serviceScope.launch {
            sipManager.callState.collect { state ->
                when (state) {
                    CallState.CALLING -> {
                        val defaultId = sipManager.defaultAccountId.value ?: 0L
                        val number = sipManager.remoteParty.value ?: ""
                        pendingLog = CallLog(
                            number = number,
                            type = CallType.OUTGOING,
                            status = CallStatus.MISSED,
                            startTime = System.currentTimeMillis(),
                            accountId = defaultId
                        )
                        callAnswered = false
                    }
                    CallState.CONNECTED -> {
                        callAnswered = true
                        pendingLog = pendingLog?.copy(startTime = System.currentTimeMillis())
                    }
                    CallState.ENDED -> finalizeCallLog(CallStatus.ANSWERED.takeIf { callAnswered } ?: CallStatus.MISSED)
                    CallState.ERROR -> finalizeCallLog(CallStatus.FAILED)
                    else -> Unit
                }
            }
        }
    }

    private fun finalizeCallLog(status: CallStatus) {
        val log = pendingLog ?: return
        val now = System.currentTimeMillis()
        val finalLog = log.copy(
            status = status,
            endTime = now,
            duration = if (callAnswered) (now - log.startTime) / 1000 else 0
        )
        serviceScope.launch(Dispatchers.IO) {
            callLogRepository.insert(finalLog)
            if (status == CallStatus.MISSED && finalLog.type == CallType.INCOMING) {
                val count = callLogRepository.countMissed()
                withContext(Dispatchers.Main) { showMissedCallNotification(finalLog.number, count) }
            }
        }
        pendingLog = null
        callAnswered = false
    }

    // [C6] Request audio focus before ringing so we silence other audio apps.
    private fun startRinging() {
        stopRinging()
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        val focusResult = am.requestAudioFocus(req)
        audioFocusRequest = req

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        // Only play ringtone if we actually obtained audio focus.
        if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            ringtone = RingtoneManager.getRingtone(this, uri)?.also { it.play() }
        }
        vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0))
    }

    private fun stopRinging() {
        ringtone?.stop()
        ringtone = null
        vibrator().cancel()
        audioFocusRequest?.let {
            getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it)
            audioFocusRequest = null
        }
    }

    private fun vibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }

    private fun buildSipNotification(status: String): Notification {
        val tapIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_SIP)
            .setContentTitle(getString(R.string.notif_sip_title))
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentIntent(tapIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateSipNotification(status: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_SIP, buildSipNotification(status))
    }

    private fun showIncomingCallNotification(caller: String, accountLabel: String) {
        val fullScreenIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val answerIntent = PendingIntent.getService(
            this, 1,
            Intent(this, SipService::class.java).apply { action = ACTION_ANSWER },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val declineIntent = PendingIntent.getService(
            this, 2,
            Intent(this, SipService::class.java).apply { action = ACTION_DECLINE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (accountLabel.isNotBlank())
            "$accountLabel — ${getString(R.string.notif_incoming_title)}"
        else
            getString(R.string.notif_incoming_title)

        val builder = NotificationCompat.Builder(this, CHANNEL_INCOMING)
            .setContentTitle(title)
            .setContentText(getString(R.string.notif_incoming_text, caller))
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .addAction(android.R.drawable.ic_menu_call, getString(R.string.notif_answer), answerIntent)
            .addAction(android.R.drawable.ic_delete, getString(R.string.notif_decline), declineIntent)
            .setOngoing(true)
            .setAutoCancel(false)

        // [C7] USE_FULL_SCREEN_INTENT requires runtime permission check on Android 14+.
        val nm = getSystemService(NotificationManager::class.java)
        val canUseFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }
        if (canUseFullScreen) {
            builder.setFullScreenIntent(fullScreenIntent, true)
        }

        nm.notify(NOTIF_INCOMING, builder.build())
    }

    private fun cancelIncomingCallNotification() {
        getSystemService(NotificationManager::class.java).cancel(NOTIF_INCOMING)
    }

    private fun showMissedCallNotification(caller: String, count: Int) {
        val title = if (count == 1)
            getString(R.string.notif_missed_title_one)
        else
            getString(R.string.notif_missed_title_many, count)

        val tapIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NAVIGATE_TO, "history")
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_MISSED)
            .setContentTitle(title)
            .setContentText(getString(R.string.notif_missed_text, caller))
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setNumber(count)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .build()

        getSystemService(NotificationManager::class.java).notify(NOTIF_MISSED, notification)
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SIP,
                getString(R.string.notif_channel_sip_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.notif_channel_sip_desc) }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MISSED,
                getString(R.string.notif_channel_missed_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = getString(R.string.notif_channel_missed_desc) }
        )
        // [C5] Re-enable sound and vibration — previously they were explicitly disabled,
        // making it impossible for users to hear/feel incoming calls.
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_INCOMING,
                getString(R.string.notif_channel_incoming_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                    description = getString(R.string.notif_channel_incoming_desc)
                    val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    setSound(ringtoneUri, audioAttrs)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                }
        )
    }

    companion object {
        private const val TAG = "SipService"
        private const val NOTIF_SIP = 1001
        private const val NOTIF_INCOMING = 1002
        const val NOTIF_MISSED = 1003
        private const val CHANNEL_SIP = "sip_connection"
        private const val CHANNEL_INCOMING = "sip_incoming_v2"
        private const val CHANNEL_MISSED = "sip_missed"
        const val ACTION_ANSWER = "com.voipassociates.sip.ACTION_ANSWER"
        const val ACTION_DECLINE = "com.voipassociates.sip.ACTION_DECLINE"
        const val ACTION_CLEAR_MISSED = "com.voipassociates.sip.ACTION_CLEAR_MISSED"
        const val EXTRA_NAVIGATE_TO = "navigate_to"
    }
}
