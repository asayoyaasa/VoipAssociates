package com.voipassociates.sip.sip

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.voipassociates.sip.data.model.CallState
import com.voipassociates.sip.data.model.SipAccount
import org.linphone.core.Account
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.MediaEncryption
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType

class PjSipWrapper(private val context: Context) {

    var onRegistrationChanged: ((accountId: Long, registered: Boolean) -> Unit)? = null
    var onRegistrationError: ((accountId: Long, message: String) -> Unit)? = null
    var onCallState: ((CallState) -> Unit)? = null
    var onCallError: ((reason: String) -> Unit)? = null
    var onIncomingCall: ((callerNumber: String, accountId: Long) -> Unit)? = null

    private var core: Core? = null
    private val accounts = mutableMapOf<Long, Account>()  // accountId → Linphone Account

    // [C1] Iterate loop — drives the Linphone event machine; must run on main thread every 20ms.
    // [C2] All Core access is confined to the main thread via this Handler.
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iterateRunnable = object : Runnable {
        override fun run() {
            val c = core  // single read — avoids TOCTOU if destroy() races on another thread
            c?.iterate()
            if (c != null) mainHandler.postDelayed(this, 20)
        }
    }

    private val coreListener = object : CoreListenerStub() {
        override fun onAccountRegistrationStateChanged(
            core: Core,
            account: Account,
            state: RegistrationState,
            message: String
        ) {
            val id = accounts.entries.find { it.value == account }?.key ?: return
            Log.d(TAG, "Account $id registration: $state — $message")
            when (state) {
                RegistrationState.Ok -> onRegistrationChanged?.invoke(id, true)
                RegistrationState.Failed -> {
                    onRegistrationChanged?.invoke(id, false)
                    onRegistrationError?.invoke(id, message)
                }
                RegistrationState.Cleared -> onRegistrationChanged?.invoke(id, false)
                else -> Unit
            }
        }

        override fun onCallStateChanged(
            core: Core,
            call: Call,
            state: Call.State,
            message: String
        ) {
            Log.d(TAG, "Call state: $state — $message")
            val mapped = when (state) {
                Call.State.OutgoingInit,
                Call.State.OutgoingProgress -> CallState.CALLING
                Call.State.OutgoingRinging -> CallState.RINGING
                Call.State.IncomingReceived -> {
                    val caller = call.remoteAddress.username ?: "Unknown"
                    val toUsername = call.toAddress.username
                    val accountId = accounts.entries
                        .find { (_, acc) -> acc.params.identityAddress?.username == toUsername }
                        ?.key ?: -1L
                    onIncomingCall?.invoke(caller, accountId)
                    CallState.RINGING
                }
                Call.State.Connected,
                Call.State.StreamsRunning -> CallState.CONNECTED
                Call.State.End,
                Call.State.Released -> CallState.ENDED
                Call.State.Error -> {
                    val info = call.errorInfo
                    val code = info.protocolCode
                    val phrase = info.phrase?.takeIf { it.isNotBlank() } ?: message
                    val reason = if (code > 0) "$code $phrase" else phrase
                    onCallError?.invoke(reason)
                    CallState.ERROR
                }
                else -> null
            }
            mapped?.let { onCallState?.invoke(it) }
        }
    }

    fun initialize() {
        if (core != null) return
        val c = Factory.instance().createCore(null, null, context)
        core = c

        val transportConfig = c.transports
        transportConfig.udpPort = 5060
        transportConfig.tcpPort = -1
        transportConfig.tlsPort = -1
        c.transports = transportConfig

        c.stunServer = "stun.l.google.com:19302"
        val natPolicy = c.createNatPolicy()
        natPolicy.isStunEnabled = true
        // [M4] Enable ICE so the client gathers STUN-derived candidates and negotiates
        // the best reachable path. This handles most NAT scenarios without a TURN server.
        // For symmetric NAT / CGNAT: configure a TURN server via natPolicy.stunServer
        // with "turn:host:port" and set isTurnEnabled = true once credentials are available.
        natPolicy.isIceEnabled = true
        c.natPolicy = natPolicy

        configureCodecs(c)

        c.isKeepAliveEnabled = true
        c.isVideoCaptureEnabled = false
        c.isVideoDisplayEnabled = false
        c.setUserAgent("VoIP Associates Official App", "1.0")

        c.addListener(coreListener)
        c.start()

        // [C1] Start the iterate loop on the main thread after Core is running.
        mainHandler.post(iterateRunnable)
        Log.d(TAG, "Linphone Core started, iterate loop running")
    }

    fun createAccount(id: Long, sipAccount: SipAccount): Boolean {
        val c = core ?: return false

        val identity = Factory.instance()
            .createAddress("sip:${sipAccount.username}@${sipAccount.domain}")
            ?: return false
        identity.displayName = sipAccount.displayName

        val authInfo = Factory.instance().createAuthInfo(
            sipAccount.username, null, sipAccount.password, null, null, sipAccount.domain
        )
        c.addAuthInfo(authInfo)

        val accountParams = c.createAccountParams()
        accountParams.identityAddress = identity
        accountParams.serverAddress = Factory.instance()
            .createAddress("sip:${sipAccount.domain}:${sipAccount.port};transport=udp")
        accountParams.isRegisterEnabled = true
        accountParams.expires = 1800  // [H4] 30 minutes — reduced battery drain

        val acc = c.createAccount(accountParams)
        c.addAccount(acc)
        accounts[id] = acc
        Log.d(TAG, "Account $id created for ${sipAccount.username}@${sipAccount.domain}")
        return true
    }

    fun setDefaultAccount(id: Long) {
        accounts[id]?.let { core?.defaultAccount = it }
    }

    fun unregisterAccount(id: Long) {
        val acc = accounts.remove(id) ?: return
        val params = acc.params.clone()
        params.isRegisterEnabled = false
        acc.params = params
        core?.removeAccount(acc)
        Log.d(TAG, "Account $id unregistered")
    }

    fun unregisterAll() {
        accounts.keys.toList().forEach { unregisterAccount(it) }
        core?.clearAllAuthInfo()
    }

    fun makeCall(destination: String): Boolean {
        val c = core ?: return false
        val addr = Factory.instance().createAddress(destination) ?: return false
        val params = c.createCallParams(null) ?: return false
        params.mediaEncryption = MediaEncryption.None
        c.inviteAddressWithParams(addr, params)
        return true
    }

    fun answerCall() {
        val call = core?.currentCall ?: return
        val params = core?.createCallParams(call) ?: return
        call.acceptWithParams(params)
    }

    fun hangupCall() {
        core?.currentCall?.terminate()
    }

    fun holdCall() = core?.currentCall?.pause()

    fun resumeCall() = core?.currentCall?.resume()

    fun transferCall(dest: String, domain: String) {
        core?.currentCall?.transfer("sip:$dest@$domain")
    }

    fun sendDtmf(digit: Char) = core?.currentCall?.sendDtmf(digit)

    fun setMute(muted: Boolean) {
        core?.currentCall?.microphoneMuted = muted
    }

    // [C4] Properly manage AudioManager mode alongside Linphone device routing.
    fun setSpeaker(on: Boolean) {
        val am = context.getSystemService(AudioManager::class.java)
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        am.isSpeakerphoneOn = on
        val targetType = if (on) AudioDevice.Type.Speaker else AudioDevice.Type.Earpiece
        core?.audioDevices
            ?.firstOrNull { it.type == targetType }
            ?.let { core?.currentCall?.outputAudioDevice = it }
    }

    // [C4] Restore audio state to normal after call ends.
    fun restoreAudio() {
        val am = context.getSystemService(AudioManager::class.java)
        am.isSpeakerphoneOn = false
        am.mode = AudioManager.MODE_NORMAL
        Log.d(TAG, "Audio mode restored to normal")
    }

    fun setEnabledCodecs(enabledMimeTypes: Set<String>) {
        val c = core ?: return
        c.audioPayloadTypes.forEach { codec ->
            codec.enable(codec.mimeType.uppercase() in enabledMimeTypes)
        }
    }

    fun getAudioCodecs(): List<Pair<String, Boolean>> =
        core?.audioPayloadTypes?.map { it.mimeType to it.enabled() } ?: emptyList()

    fun setCodecOrder(orderedMimeTypes: List<String>) {
        val c = core ?: return
        val current = c.audioPayloadTypes.toMutableList()
        val reordered = mutableListOf<org.linphone.core.PayloadType>()
        orderedMimeTypes.forEach { mime ->
            current.filter { it.mimeType.uppercase() == mime.uppercase() }.forEach { reordered.add(it) }
        }
        current.filter { pt -> orderedMimeTypes.none { it.uppercase() == pt.mimeType.uppercase() } }
            .forEach { reordered.add(it) }
        c.setAudioPayloadTypes(reordered.toTypedArray())
    }

    fun destroy() {
        // [C1] Stop the iterate loop before tearing down Core.
        mainHandler.removeCallbacks(iterateRunnable)
        core?.removeListener(coreListener)
        core?.stop()
        core = null
        accounts.clear()
        Log.d(TAG, "Linphone Core destroyed")
    }

    // [C3] Allow G.711 + Opus + G.729 + Speex so calls succeed even when remote
    // doesn't support G.711. Video stays disabled.
    private fun configureCodecs(c: Core) {
        c.videoPayloadTypes.forEach { it.enable(false) }
        val allowed = setOf("PCMU", "PCMA", "OPUS", "G729", "SPEEX")
        c.audioPayloadTypes.forEach { codec ->
            codec.enable(codec.mimeType.uppercase() in allowed)
        }
    }

    private companion object {
        const val TAG = "PjSipWrapper"
    }
}
