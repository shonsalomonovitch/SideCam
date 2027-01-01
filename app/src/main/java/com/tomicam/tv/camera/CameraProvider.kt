package com.tomicam.tv.camera

import android.content.Context
import android.net.ConnectivityManager
import android.util.Base64
import android.util.Log
import android.view.KeyEvent
import com.tomicam.tv.BuildConfig
import java.net.Inet4Address
import org.json.JSONObject
import xmbridge.Xmbridge

enum class Quality(val code: String) {
    AUTO("auto"), STANDARD("sd"), HIGH("hd");

    fun next() = entries[(ordinal + 1) % entries.size]
    fun afterDecoderFailure() = if (this == STANDARD) null else STANDARD
}

enum class Problem {
    NO_NETWORK, OFFLINE, SESSION_EXPIRED, UNAVAILABLE, UNSUPPORTED, CODEC, TIMEOUT,
    INTERRUPTED, REGION, LOGIN, STORAGE
}

class CameraFailure(val problem: Problem, val retryable: Boolean = false) : Exception(problem.name)

class Account(val id: String, val token: String, val region: String) {
    val maskedId get() = "••••" + id.takeLast(4)
}

data class Camera(
    val id: String,
    val name: String,
    val model: String,
    val address: String,
    val channel: String = "",
    val synthetic: Boolean = false,
    val cloudOnline: Boolean? = null,
)

enum class Direction(val code: String) {
    LEFT("left"), RIGHT("right"), UP("up"), DOWN("down");

    companion object {
        fun fromDpadKey(keyCode: Int): Direction? = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> UP
            KeyEvent.KEYCODE_DPAD_DOWN -> DOWN
            else -> null
        }
    }
}

data class Capabilities(val audio: Boolean, val movement: Boolean, val quality: Boolean)

sealed interface LoginResult {
    class Connected(val account: Account) : LoginResult
    class Captcha(val image: ByteArray) : LoginResult
    data object Verify : LoginResult
}

enum class VideoCodec(val mime: String) { AVC("video/avc"), HEVC("video/hevc") }

sealed interface Packet {
    class Video(val codec: VideoCodec, val bytes: ByteArray, val ptsUs: Long, val key: Boolean) : Packet
    class Audio(val codec: Int, val bytes: ByteArray, val sampleRate: Int) : Packet
}

interface CameraSession : AutoCloseable {
    val protocol: String
    fun read(): Packet?
    fun move(direction: Direction): Boolean
    override fun close()
}

interface CameraProvider {
    fun login(username: String, password: String, region: String): LoginResult
    fun answer(captcha: Boolean, text: String): LoginResult
    fun cancelLogin()
    fun restore(account: Account): Account
    fun setRegion(account: Account, region: String)
    fun forget(account: Account)
    fun cameras(account: Account): List<Camera>
    fun open(account: Account, camera: Camera, quality: Quality): CameraSession
    fun capabilities(camera: Camera, audioDetected: Boolean, connected: Boolean): Capabilities
}

object CameraSupport {
    private val motorModels = setOf(
        "mxiang.camera.moc001", "mxiang.camera.moc006", "isa.camera.700sa",
        "chuangmi.camera.029a02",
    )

    fun capabilities(camera: Camera, audioDetected: Boolean, connected: Boolean) = Capabilities(
        audio = connected && audioDetected && !camera.synthetic,
        movement = connected && !camera.synthetic &&
            (camera.model in motorModels || camera.model.startsWith("isa.camera.hlc8")),
        quality = connected && !camera.synthetic,
    )
}

class XiaomiProvider(context: Context) : CameraProvider {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    override fun login(username: String, password: String, region: String) = loginReply(
        call("login.begin", json("username" to username, "password" to password, "region" to region), Problem.LOGIN)
    )

    override fun answer(captcha: Boolean, text: String) = loginReply(
        if (captcha) call("login.captcha", json("code" to text), Problem.LOGIN)
        else call("login.verify", json("ticket" to text), Problem.LOGIN)
    )

    override fun cancelLogin() { call("login.cancel", JSONObject(), Problem.LOGIN, checkNetwork = false) }

    override fun restore(account: Account): Account {
        val refreshed = loginReply(call("login.token",
            json("user_id" to account.id, "token" to account.token, "region" to account.region), Problem.SESSION_EXPIRED))
        return (refreshed as? LoginResult.Connected)?.account ?: throw CameraFailure(Problem.SESSION_EXPIRED)
    }

    override fun setRegion(account: Account, region: String) {
        call("account.region", json("user_id" to account.id, "region" to region), Problem.REGION)
    }

    override fun forget(account: Account) {
        call("account.forget", json("user_id" to account.id), Problem.SESSION_EXPIRED, checkNetwork = false)
    }

    override fun cameras(account: Account): List<Camera> {
        val reply = call("device.list", json("user_id" to account.id), Problem.UNAVAILABLE)
        if (BuildConfig.DEBUG) {
            val counts = reply.optJSONObject("listing")
            val region = account.region.takeIf { it in setOf("cn", "de", "i2", "ru", "sg", "us") } ?: "default"
            Log.i("TomiCam", "region=$region direct=${counts?.optInt("primary")} legacy=${counts?.optInt("legacy")} " +
                "homes=${counts?.optInt("homes")} home_devices=${counts?.optInt("home_devices")} lookup=${counts?.optInt("home_lookup")}")
        }
        val list = reply.getJSONArray("devices")
        return List(list.length()) { index ->
            val entry = list.getJSONObject(index)
            Camera(entry.getString("did"), entry.optString("name"), entry.optString("model"),
                entry.optString("ip"), cloudOnline = if (entry.isNull("online")) null else entry.optBoolean("online"))
        }
    }

    override fun open(account: Account, camera: Camera, quality: Quality): CameraSession {
        val network = manager.activeNetwork ?: throw CameraFailure(Problem.NO_NETWORK, true)
        val links = manager.getLinkProperties(network)?.linkAddresses.orEmpty()
        val cidrs = links.filter {
            it.address is Inet4Address && !it.address.isLoopbackAddress && it.prefixLength in 8..30
        }.joinToString(",") { "${it.address.hostAddress}/${it.prefixLength}" }
        Xmbridge.setLocalNetworks(cidrs)
        val stream = Xmbridge.openStream(json(
            "user_id" to account.id, "did" to camera.id, "ip" to camera.address,
            "model" to camera.model, "channel" to camera.channel, "quality" to quality.code, "audio" to true,
        ).toString())
        try {
            val details = checked(stream.response(), Problem.OFFLINE)
            if (!stream.opened()) throw CameraFailure(Problem.OFFLINE, true)
            val protocol = details.optString("protocol").takeIf { it in setOf("cs2+udp", "cs2+tcp") }
                ?: details.optString("vendor").takeIf { it == "cs2" } ?: "MISS"
            return object : CameraSession {
                override val protocol = protocol
                override fun read(): Packet? {
                    val frame = stream.read()
                    val codec = frame.codec().toInt()
                    return when (frame.kind().toInt()) {
                        1 -> Packet.Video(
                            when (codec) {
                                1 -> VideoCodec.AVC
                                2 -> VideoCodec.HEVC
                                else -> throw CameraFailure(Problem.CODEC)
                            }, frame.data(), frame.ptsMs() * 1000, frame.keyframe(),
                        )
                        2 -> Packet.Audio(codec, frame.data(), frame.sampleRate().toInt())
                        else -> null
                    }
                }
                override fun move(direction: Direction): Boolean = JSONObject(stream.command(
                    json("method" to "ptz.step", "direction" to direction.code).toString()
                )).optBoolean("ok")
                override fun close() = stream.close()
            }
        } catch (error: Exception) {
            stream.close()
            throw error
        }
    }

    override fun capabilities(camera: Camera, audioDetected: Boolean, connected: Boolean) =
        CameraSupport.capabilities(camera, audioDetected, connected)

    private fun loginReply(reply: JSONObject): LoginResult = when (reply.optString("status")) {
        "captcha" -> LoginResult.Captcha(Base64.decode(reply.getString("captcha_png"), Base64.DEFAULT))
        "verify" -> LoginResult.Verify
        "success" -> reply.getJSONObject("account").let {
            LoginResult.Connected(Account(it.getString("user_id"), it.getString("token"), it.optString("region")))
        }
        else -> throw CameraFailure(Problem.LOGIN)
    }

    private fun call(method: String, body: JSONObject, fallback: Problem, checkNetwork: Boolean = true): JSONObject {
        if (checkNetwork && manager.activeNetwork == null) throw CameraFailure(Problem.NO_NETWORK)
        return checked(Xmbridge.call(method, body.toString()), fallback)
    }

    // Native errors may contain service responses or addresses. Only fixed categories cross into UI.
    private fun checked(raw: String, fallback: Problem): JSONObject {
        val reply = JSONObject(raw)
        if (reply.optBoolean("ok")) return reply
        val error = reply.optString("error").lowercase()
        val problem = when {
            reply.optBoolean("permanent") -> Problem.UNSUPPORTED
            "401" in error || "not signed in" in error || "invalid service token" in error -> Problem.SESSION_EXPIRED
            "404" in error && fallback != Problem.LOGIN -> Problem.REGION
            "timeout" in error || "deadline exceeded" in error -> Problem.TIMEOUT
            else -> fallback
        }
        throw CameraFailure(problem, problem in setOf(Problem.NO_NETWORK, Problem.TIMEOUT, Problem.OFFLINE))
    }

    private fun json(vararg values: Pair<String, Any>) = JSONObject().apply {
        values.forEach { (key, value) -> put(key, value) }
    }
}
