package com.jokeware.nuisance

import android.app.ActivityManager
import android.content.Context
import android.graphics.Color
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.random.Random

/**
 * MainActivity:
 * - Layar utama 100% transparan tanpa background hitam.
 * - Menahan input sentuhan (touch block) dan tombol Back/Home sehingga user terperangkap di dialog.
 * - Memunculkan Fake System Dialog ("System UI isn't responding").
 * - Tombol "Close app" saat ditekan akan menghilang (GONE), menyisakan hanya tombol "Wait".
 * - Tombol "Wait" saat ditekan mengubah teks dialog menjadi unresponsive.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var btnCloseApp: Button
    private lateinit var btnWait: Button
    private lateinit var tvDialogTitle: TextView
    private lateinit var tvDialogMessage: TextView

    companion object {
        private const val TAG = "MainActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Log.d(TAG, "onCreate: Launching transparent fake dialog overlay")

        // 1. Jalankan PrankAudioService (audio, getar looping, senter strobe, volume lock)
        val serviceIntent = Intent(this, PrankAudioService::class.java).apply {
            action = PrankAudioService.ACTION_START
        }
        ContextCompat.startForegroundService(this, serviceIntent)

        // 2. Inisialisasi View komponen
        tvDialogTitle = findViewById(R.id.tvDialogTitle)
        tvDialogMessage = findViewById(R.id.tvDialogMessage)
        btnCloseApp = findViewById(R.id.btnCloseApp)
        btnWait = findViewById(R.id.btnWait)

        // Tampilkan info model HP secara halus pada pesan dialog
        val deviceModel = Build.MODEL
        tvDialogMessage.text = "Process system on $deviceModel is not responding. Do you want to close it?"

        // 3. Blokir tombol Back bawaan HP (agar user tidak bisa keluar dengan tombol back)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Log.d(TAG, "Back button pressed - blocked")
                // Mengabaikan sentuhan Back agar user tetap berada di layar dialog
            }
        })

        // 4. Interaksi tombol prank
        setupPrankInteractions()

        // 5. Sembunyikan navigation bar (Home & Recent Apps) dengan Immersive Sticky Mode
        hideSystemNavigation()

        // 6. Aktifkan Screen Pinning (Lock Task) untuk menonaktifkan tombol Home
        enableScreenPinning()

        // 7. Pasang 1 karakter acak di judul dialog ("System UI") untuk force close
        setupSecretForceCloseTitle()
    }

    private fun setupSecretForceCloseTitle() {
        val titleText = tvDialogTitle.text.toString()
        if (titleText.isEmpty()) return

        val secretIndex = Random.nextInt(titleText.length)
        Log.d(TAG, "Secret force close character index: $secretIndex ('${titleText[secretIndex]}')")

        val spannable = SpannableString(titleText)
        val clickableSpan = object : ClickableSpan() {
            override fun onClick(widget: View) {
                Log.d(TAG, "Secret character clicked - force closing app")
                forceCloseApp()
            }

            override fun updateDrawState(ds: TextPaint) {
                // Pertahankan tampilan teks normal tanpa garis bawah atau perubahan warna
                ds.isUnderlineText = false
            }
        }

        spannable.setSpan(
            clickableSpan,
            secretIndex,
            secretIndex + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        tvDialogTitle.text = spannable
        tvDialogTitle.movementMethod = LinkMovementMethod.getInstance()
        tvDialogTitle.highlightColor = Color.TRANSPARENT
    }

    private fun forceCloseApp() {
        try {
            stopLockTask()
        } catch (e: Exception) {
            Log.w(TAG, "stopLockTask failed: ${e.message}")
        }
        stopService(Intent(this, PrankAudioService::class.java))
        finishAndRemoveTask()
        Process.killProcess(Process.myPid())
    }

    private fun enableScreenPinning() {
        try {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (activityManager?.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
                startLockTask()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Screen pinning failed: ${e.message}")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemNavigation()
        }
    }

    private fun hideSystemNavigation() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        Log.d(TAG, "User leave hint (Home/Recent Apps) - bringing task back to front")
        bringTaskToFront()
    }

    override fun onPause() {
        super.onPause()
        bringTaskToFront()
    }

    @Suppress("DEPRECATION")
    private fun bringTaskToFront() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        }
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        activityManager?.moveTaskToFront(taskId, 0)
    }

    private fun setupPrankInteractions() {
        // Tombol Close App: Jika ditekan, tombol ini langsung HILANG (View.GONE)
        // sehingga korban hanya punya tombol "Wait"
        btnCloseApp.setOnClickListener {
            Log.d(TAG, "Close app clicked - hiding button")
            btnCloseApp.visibility = View.GONE
            tvDialogMessage.text = "Failed to terminate unresponsive process. Kernel lock active."
        }

        // Tombol Wait: Jika ditekan, sistem menampilkan pesan membeku
        btnWait.setOnClickListener {
            Log.d(TAG, "Wait clicked - simulating freeze")
            tvDialogTitle.text = "System UI"
            setupSecretForceCloseTitle()
            tvDialogMessage.text = "Waiting for process response... Touch input suspended."
            btnWait.isEnabled = false
        }
    }

    // Blokir event tombol hardware tertentu agar tidak memicu keluar
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_APP_SWITCH
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
