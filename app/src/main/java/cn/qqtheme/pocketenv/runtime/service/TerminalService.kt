/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */
package cn.qqtheme.pocketenv.runtime.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import cn.qqtheme.pocketenv.R
import cn.qqtheme.pocketenv.api.SshApi
import cn.qqtheme.pocketenv.api.TerminalSessionApi
import cn.qqtheme.pocketenv.runtime.container.Proot
import cn.qqtheme.pocketenv.runtime.container.Rootfs
import cn.qqtheme.pocketenv.shared.util.AndroidCompat
import cn.qqtheme.pocketenv.shared.util.Prefs
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.ArrayList

/** 持有所有终端会话；前台服务保证切到后台后 Agent 仍在运行。SSH 进程管理委托给 SshManager。 */
class TerminalService :
    Service(),
    SshApi,
    TerminalSessionApi {
    inner class LocalBinder : Binder() {
        fun service(): TerminalService = this@TerminalService
    }

    private val binder: IBinder = LocalBinder()
    private val sessions: MutableList<TerminalSession> = ArrayList()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    /** 「保持唤醒」设置缓存：onCreate 异步从 Prefs 读回，切换时由 setKeepAwake 同步。 */
    @Volatile
    private var keepAwakeEnabled = false

    /** 设置读取与持久化用作用域（随服务生命周期）。 */
    private val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var onExit: Runnable? = null
    private var sshManager: SshManager? = null

    @SuppressLint("NewApi, InlinedApi")
    override fun onCreate() {
        super.onCreate()
        instance = this
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.terminal_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notification = buildNotification()
        if (AndroidCompat.supportsSpecialForegroundService(Build.VERSION.SDK_INT)) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification, 0)
        }
        sshManager = SshManager(this) { updateKeepAliveLocks() }
        sshManager!!.autostartIfNeeded()
        prefsScope.launch {
            val prefs = Prefs(this@TerminalService)
            applyKeepAwakeSetting(prefs.booleanOrNull(prefs.keepAwake) ?: true)
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent != null && ACTION_EXIT == intent.action) {
            exit()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        instance = null
        sshManager?.stopQuietly()
        for (session in sessions) session.finishIfRunning()
        sessions.clear()
        releaseKeepAliveLocks()
        super.onDestroy()
    }

    override fun sessions(): List<TerminalSession> = sessions

    @Throws(IOException::class)
    override fun createSession(client: TerminalSessionClient): TerminalSession = createSession(client, null, null)

    /** guestCommand 为 null 时启动登录 shell，否则执行这条命令（用于设置页的安装任务）。 */
    @Throws(IOException::class)
    override fun createSession(
        client: TerminalSessionClient,
        name: String?,
        guestCommand: String?,
    ): TerminalSession {
        val rootfs = Rootfs(this)
        rootfs.refreshGuestFiles(this)
        val proot = Proot(this, rootfs)
        proot.prepare()
        val argv: Array<String> =
            if (guestCommand == null) {
                proot.argv()
            } else {
                proot.argv("/bin/bash", "-lc", guestCommand)
            }
        val session =
            TerminalSession(
                argv[0],
                rootfs.base.absolutePath,
                argv,
                proot.environment(),
                5000,
                client,
            )
        // 默认会话不设名称，展示时由终端页按列表序号补「会话N / N. 标题」
        session.mSessionName = name
        sessions.add(session)
        updateNotification()
        return session
    }

    override fun removeSession(session: TerminalSession) {
        session.finishIfRunning()
        sessions.remove(session)
        updateNotification()
    }

    /** Activity 不在前台时，会话回调交给这个空实现。 */
    override fun detachClient(fallback: TerminalSessionClient) {
        for (session in sessions) session.updateTerminalSessionClient(fallback)
    }

    // ---------------------------------------------------------------- SSH（委托 SshManager）

    override fun sshLog(): File = sshManager!!.logFile()

    override fun isSshRunning(): Boolean = sshManager != null && sshManager!!.isRunning()

    /** 在后台（不占终端会话）运行 sshd，输出写到 sshd.log。 */
    @Synchronized
    @Throws(IOException::class)
    override fun startSsh() {
        sshManager!!.start()
    }

    /** 停止 sshd；返回 8022 是否已释放，false 表示端口仍被其他程序占用。 */
    @Synchronized
    override fun stopSsh(): Boolean = sshManager!!.stop()

    override fun setOnExit(onExit: Runnable?) {
        this.onExit = onExit
    }

    /** 同进程内的服务实例；未绑定服务的页面据此复用同一套退出流程。 */
    override fun exit() {
        sshManager?.stopQuietly()
        for (session in ArrayList(sessions)) session.finishIfRunning()
        sessions.clear()
        releaseKeepAliveLocks()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        onExit?.run()
    }

    /** 通知服务「保持唤醒」设置变化：更新缓存、持久化、立即重算锁。
     *  SSH 启停在 IO 线程回调、本方法常在主线程调用，缓存写入与锁重算必须同步。 */
    @Synchronized
    override fun setKeepAwake(enabled: Boolean) {
        keepAwakeEnabled = enabled
        prefsScope.launch { Prefs(this@TerminalService).putBoolean(Prefs(this@TerminalService).keepAwake, enabled) }
        updateKeepAliveLocks()
    }

    /** onCreate 读回：写入缓存并重算（与 setKeepAwake 同一把对象锁，防读回快照覆盖并发切换）。 */
    @Synchronized
    private fun applyKeepAwakeSetting(enabled: Boolean) {
        keepAwakeEnabled = enabled
        updateKeepAliveLocks()
    }

    /** 统一保活锁：「保持唤醒」设置或 SSH 运行任一成立即持锁，二者皆无才释放。不设超时是有意为之。
     *  可能从 IO 线程（SSH 启停回调）与主线程（设置切换/读回）并发进入，锁对象创建与持有必须同步。 */
    @SuppressLint("WakelockTimeout")
    @Synchronized
    private fun updateKeepAliveLocks() {
        val shouldHold = keepAwakeEnabled || sshManager?.isRunning() == true
        if (shouldHold) {
            if (wakeLock == null) {
                wakeLock =
                    getSystemService(PowerManager::class.java)
                        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ubox:keepalive")
                        .also { it.setReferenceCounted(false) }
            }
            if (wifiLock == null) {
                wifiLock =
                    getSystemService(WifiManager::class.java)
                        ?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "ubox:keepalive")
            }
            if (wakeLock?.isHeld != true) wakeLock?.acquire()
            if (wifiLock?.isHeld != true) wifiLock?.acquire()
        } else {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        updateNotification()
    }

    private fun isKeepAliveHeld(): Boolean = wakeLock?.isHeld == true || wifiLock?.isHeld == true

    @Synchronized
    private fun releaseKeepAliveLocks() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
        if (wifiLock?.isHeld == true) wifiLock?.release()
        wifiLock = null
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        // runtime 层不依赖宿主 Activity 类：经包管理器解析 launcher 入口（单 Activity 应用即 MainActivity）
        val open =
            PendingIntent.getActivity(
                this,
                0,
                (
                    packageManager.getLaunchIntentForPackage(packageName)
                        ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName)
                ).putExtra(EXTRA_TERMINAL, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val exit =
            PendingIntent.getService(
                this,
                1,
                Intent(this, TerminalService::class.java).setAction(ACTION_EXIT),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val text =
            getString(R.string.terminal_notification_running, sessions.size) +
                (if (isSshRunning()) " · SSH :${SshApi.SSH_PORT}" else "") +
                (if (isKeepAliveHeld()) getString(R.string.terminal_notification_wakelock) else "")
        return Notification
            .Builder(this, CHANNEL)
            // 通知栏小图标由系统按通知底色着色，白色剪影即可自动适配深浅，故只留品牌图形、不带应用名
            .setSmallIcon(R.drawable.ic_logo_mark)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.terminal_menu_exit), exit).build())
            .build()
    }

    companion object {
        @JvmField
        val ACTION_EXIT = "cn.qqtheme.pocketenv.EXIT"

        /** 会话通知点击进入终端页的标记；消费方为宿主 [cn.qqtheme.pocketenv.system.host.MainActivity]。 */
        const val EXTRA_TERMINAL = "extra_terminal"

        private const val CHANNEL = "sessions"
        private const val NOTIFICATION_ID = 1

        @Volatile
        private var instance: TerminalService? = null

        /** 同进程内的服务实例；未绑定服务的页面据此复用同一套退出流程。 */
        @JvmStatic
        fun instance(): TerminalService? = instance
    }
}
