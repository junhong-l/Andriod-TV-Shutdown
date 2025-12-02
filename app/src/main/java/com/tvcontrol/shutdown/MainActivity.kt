package com.tvcontrol.shutdown

import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import java.io.DataOutputStream
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var cardShutdown: CardView
    private lateinit var cardRestart: CardView
    private lateinit var tvUsageTime: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var usageTimeRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupListeners()
        // 启动时自动开始显示使用时间
        startUsageTimeUpdater()
    }

    private fun initViews() {
        cardShutdown = findViewById(R.id.cardShutdown)
        cardRestart = findViewById(R.id.cardRestart)
        tvUsageTime = findViewById(R.id.tvUsageTime)

        // 设置初始焦点到第一个卡片（电视遥控器操作需要）
        cardShutdown.requestFocus()
        
        // 设置焦点变化时的视觉反馈
        setupFocusHighlight(cardShutdown)
        setupFocusHighlight(cardRestart)
    }
    
    private fun setupFocusHighlight(card: CardView) {
        card.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) {
                view.scaleX = 1.1f
                view.scaleY = 1.1f
                (view as CardView).cardElevation = 16f
            } else {
                view.scaleX = 1.0f
                view.scaleY = 1.0f
                (view as CardView).cardElevation = 8f
            }
        }
    }

    private fun setupListeners() {
        cardShutdown.setOnClickListener {
            showConfirmDialog(
                getString(R.string.confirm_shutdown),
                { executeShutdown() }
            )
        }

        cardRestart.setOnClickListener {
            showConfirmDialog(
                getString(R.string.confirm_restart),
                { executeRestart() }
            )
        }
    }

    private fun showConfirmDialog(message: String, onConfirm: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(message)
            .setPositiveButton(R.string.confirm) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.cancel, null)
            .create()
            .show()
    }

    /**
     * 执行关机操作
     * 按优先级尝试多种方式
     */
    private fun executeShutdown() {
        Toast.makeText(this, R.string.executing, Toast.LENGTH_SHORT).show()
        
        Thread {
            var success = false
            
            // 方法1: 使用 PowerManager（系统应用可用）
            if (!success) {
                success = shutdownViaPowerManager()
            }
            
            // 方法2: 使用设备管理器 DevicePolicyManager（需要设备管理员权限）
            if (!success) {
                runOnUiThread {
                    success = shutdownViaDeviceAdmin()
                }
            }
            
            // 方法3: 发送关机广播（某些电视系统支持）
            if (!success) {
                success = shutdownViaBroadcast()
            }
            
            // 方法4: 使用 ADB shell 命令（无需 su，某些系统可用）
            if (!success) {
                success = executeShellCommand("reboot -p")
            }
            
            // 方法5: 使用 su 命令 (需要ROOT)
            if (!success) {
                success = executeRootCommand("reboot -p")
            }
            
            // 方法6: 使用 svc power shutdown (需要ROOT)
            if (!success) {
                success = executeRootCommand("svc power shutdown")
            }

            if (!success) {
                runOnUiThread {
                    showPermissionDialog()
                }
            }
        }.start()
    }

    /**
     * 执行重启操作
     * 按优先级尝试多种方式
     */
    private fun executeRestart() {
        Toast.makeText(this, R.string.executing, Toast.LENGTH_SHORT).show()
        
        Thread {
            var success = false
            
            // 方法1: 使用 PowerManager（系统应用可用）
            if (!success) {
                success = rebootViaPowerManager()
            }
            
            // 方法2: 使用 ADB shell 命令（无需 su，某些系统可用）
            if (!success) {
                success = executeShellCommand("reboot")
            }
            
            // 方法3: 使用 su 命令 (需要ROOT)
            if (!success) {
                success = executeRootCommand("reboot")
            }
            
            // 方法4: 使用 svc power reboot (需要ROOT)
            if (!success) {
                success = executeRootCommand("svc power reboot")
            }

            if (!success) {
                runOnUiThread {
                    showPermissionDialog()
                }
            }
        }.start()
    }

    /**
     * 通过 PowerManager 关机（需要系统签名或 REBOOT 权限）
     */
    private fun shutdownViaPowerManager(): Boolean {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            // 使用反射调用 shutdown 方法（隐藏 API）
            val method: Method = pm.javaClass.getMethod(
                "shutdown", 
                Boolean::class.javaPrimitiveType, 
                String::class.java, 
                Boolean::class.javaPrimitiveType
            )
            method.invoke(pm, false, "userrequested", false)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 通过 PowerManager 重启（需要系统签名或 REBOOT 权限）
     */
    private fun rebootViaPowerManager(): Boolean {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.reboot(null)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 通过设备管理员权限关机
     * 需要先在设置中激活设备管理器
     */
    private fun shutdownViaDeviceAdmin(): Boolean {
        return try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val componentName = ComponentName(this, DeviceAdminReceiver::class.java)
            
            if (dpm.isAdminActive(componentName)) {
                // Android 9+ 设备管理员可以锁屏，但关机需要设备所有者
                if (dpm.isDeviceOwnerApp(packageName)) {
                    // 设备所有者模式
                    val method = dpm.javaClass.getMethod("shutdown", ComponentName::class.java)
                    method.invoke(dpm, componentName)
                    true
                } else {
                    false
                }
            } else {
                // 提示用户激活设备管理器
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 通过广播关机（某些定制系统支持）
     */
    private fun shutdownViaBroadcast(): Boolean {
        return try {
            val intent = Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN")
            intent.putExtra("android.intent.extra.KEY_CONFIRM", false)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                // 尝试另一种广播方式
                val intent2 = Intent("com.android.internal.intent.action.REQUEST_SHUTDOWN")
                intent2.putExtra("android.intent.extra.KEY_CONFIRM", false)
                intent2.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                startActivity(intent2)
                true
            } catch (e2: Exception) {
                e2.printStackTrace()
                false
            }
        }
    }

    /**
     * 执行普通 shell 命令（不需要 su）
     */
    private fun executeShellCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(command)
            process.waitFor()
            process.exitValue() == 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 执行需要ROOT权限的命令
     */
    private fun executeRootCommand(command: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("su")
            val os = DataOutputStream(process.outputStream)
            os.writeBytes("$command\n")
            os.writeBytes("exit\n")
            os.flush()
            os.close()
            process.waitFor()
            process.exitValue() == 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 显示权限设置对话框
     */
    private fun showPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.permission_required)
            .setMessage(R.string.permission_options)
            .setPositiveButton(R.string.open_device_admin) { _, _ ->
                openDeviceAdminSettings()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * 打开设备管理器设置
     */
    private fun openDeviceAdminSettings() {
        try {
            val intent = Intent()
            intent.component = ComponentName(
                "com.android.settings",
                "com.android.settings.DeviceAdminSettings"
            )
            startActivity(intent)
        } catch (e: Exception) {
            // 如果直接打开失败，尝试通用方式
            try {
                val intent = Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                startActivity(intent)
            } catch (e2: Exception) {
                Toast.makeText(this, R.string.no_permission, Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * 开始更新使用时间显示
     */
    private fun startUsageTimeUpdater() {
        usageTimeRunnable = object : Runnable {
            override fun run() {
                updateUsageTime()
                handler.postDelayed(this, 1000)
            }
        }
        usageTimeRunnable?.let { handler.post(it) }
    }

    /**
     * 停止更新使用时间显示
     */
    private fun stopUsageTimeUpdater() {
        usageTimeRunnable?.let { handler.removeCallbacks(it) }
        usageTimeRunnable = null
    }

    /**
     * 更新使用时间显示
     * 使用 SystemClock.elapsedRealtime() 获取设备自上次启动以来的时间
     */
    private fun updateUsageTime() {
        val uptimeMillis = SystemClock.elapsedRealtime()
        
        val days = TimeUnit.MILLISECONDS.toDays(uptimeMillis)
        val hours = TimeUnit.MILLISECONDS.toHours(uptimeMillis) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(uptimeMillis) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(uptimeMillis) % 60
        
        tvUsageTime.text = getString(
            R.string.usage_time_format,
            days.toInt(),
            hours.toInt(),
            minutes.toInt(),
            seconds.toInt()
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        stopUsageTimeUpdater()
    }
}
