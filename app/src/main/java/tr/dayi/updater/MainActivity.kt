package tr.dayi.updater

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import tr.dayi.updater.databinding.ActivityMainBinding
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private var radyoRelease: ReleaseHelper.ReleaseInfo? = null
    private var playerRelease: ReleaseHelper.ReleaseInfo? = null
    private var checking = false

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* ignore */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        binding.checkButton.setOnClickListener { checkUpdates() }
        binding.updateBothButton.setOnClickListener { updateBoth() }
        binding.radyoButton.setOnClickListener {
            radyoRelease?.let {
                downloadAndInstall(
                    ReleaseHelper.apps[0], it,
                    binding.radyoProgress, binding.radyoStatus, binding.radyoButton
                )
            }
        }
        binding.playerButton.setOnClickListener {
            playerRelease?.let {
                downloadAndInstall(
                    ReleaseHelper.apps[1], it,
                    binding.playerProgress, binding.playerStatus, binding.playerButton
                )
            }
        }

        binding.bgCheckSwitch.isChecked = UpdateWorker.isEnabled(this)
        binding.bgCheckSwitch.setOnCheckedChangeListener { _, isChecked ->
            UpdateWorker.setEnabled(this, isChecked)
            if (isChecked) requestNotificationPermission()
            Toast.makeText(
                this,
                if (isChecked) R.string.bg_check_on else R.string.bg_check_off,
                Toast.LENGTH_SHORT
            ).show()
        }

        requestNotificationPermission()
        refreshInstalledAndButtons()
        checkUpdates()
    }

    override fun onResume() {
        super.onResume()
        refreshInstalledAndButtons()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun refreshInstalledAndButtons() {
        val radyoInstalled = ReleaseHelper.getInstalledVersion(this, ReleaseHelper.apps[0].packageName)
        binding.radyoInstalled.text =
            if (radyoInstalled != null) getString(R.string.installed, radyoInstalled)
            else getString(R.string.not_installed)

        val playerInstalled = ReleaseHelper.getInstalledVersion(this, ReleaseHelper.apps[1].packageName)
        binding.playerInstalled.text =
            if (playerInstalled != null) getString(R.string.installed, playerInstalled)
            else getString(R.string.not_installed)

        radyoRelease?.let { release ->
            applyCardState(
                ReleaseHelper.apps[0], release, radyoInstalled,
                binding.radyoLatest, binding.radyoStatus, binding.radyoButton,
                binding.radyoProgress, binding.radyoNotes
            )
        }
        playerRelease?.let { release ->
            applyCardState(
                ReleaseHelper.apps[1], release, playerInstalled,
                binding.playerLatest, binding.playerStatus, binding.playerButton,
                binding.playerProgress, binding.playerNotes
            )
        }

        val anyNeeds = listOfNotNull(radyoRelease, playerRelease).any { rel ->
            val app = if (rel == radyoRelease) ReleaseHelper.apps[0] else ReleaseHelper.apps[1]
            ReleaseHelper.needsUpdate(this, app, rel)
        }
        binding.updateBothButton.isEnabled = anyNeeds && !checking
    }

    private fun checkUpdates() {
        if (checking) return
        checking = true
        binding.checkButton.isEnabled = false
        binding.globalStatus.text = getString(R.string.checking)
        binding.radyoStatus.text = ""
        binding.playerStatus.text = ""

        lifecycleScope.launch {
            try {
                val results = withContext(Dispatchers.IO) {
                    listOf(
                        ReleaseHelper.apps[0] to ReleaseHelper.fetchLatestRelease(ReleaseHelper.apps[0]),
                        ReleaseHelper.apps[1] to ReleaseHelper.fetchLatestRelease(ReleaseHelper.apps[1])
                    )
                }
                results.forEach { (app, release) ->
                    when (app.packageName) {
                        "tr.radyo.player" -> {
                            radyoRelease = release
                            val installed = ReleaseHelper.getInstalledVersion(this@MainActivity, app.packageName)
                            binding.radyoInstalled.text =
                                if (installed != null) getString(R.string.installed, installed)
                                else getString(R.string.not_installed)
                            applyCardState(
                                app, release, installed,
                                binding.radyoLatest, binding.radyoStatus, binding.radyoButton,
                                binding.radyoProgress, binding.radyoNotes
                            )
                        }
                        "app.dayiplayer" -> {
                            playerRelease = release
                            val installed = ReleaseHelper.getInstalledVersion(this@MainActivity, app.packageName)
                            binding.playerInstalled.text =
                                if (installed != null) getString(R.string.installed, installed)
                                else getString(R.string.not_installed)
                            applyCardState(
                                app, release, installed,
                                binding.playerLatest, binding.playerStatus, binding.playerButton,
                                binding.playerProgress, binding.playerNotes
                            )
                        }
                    }
                }
                val anyNeeds = results.any { (app, rel) ->
                    ReleaseHelper.needsUpdate(this@MainActivity, app, rel)
                }
                binding.updateBothButton.isEnabled = anyNeeds
                binding.globalStatus.text = ""
            } catch (e: Exception) {
                binding.globalStatus.text = getString(R.string.error, e.message ?: "?")
            } finally {
                checking = false
                binding.checkButton.isEnabled = true
            }
        }
    }

    private fun applyCardState(
        app: ReleaseHelper.AppInfo,
        release: ReleaseHelper.ReleaseInfo,
        installed: String?,
        latestView: TextView,
        statusView: TextView,
        button: MaterialButton,
        progress: LinearProgressIndicator,
        notesView: TextView
    ) {
        latestView.text = getString(R.string.latest, release.versionName)
        progress.visibility = View.GONE

        if (release.notes.isNotBlank()) {
            notesView.text = release.notes
            notesView.visibility = View.VISIBLE
        } else {
            notesView.visibility = View.GONE
        }

        if (ReleaseHelper.needsUpdate(this, app, release)) {
            statusView.text = ""
            button.isEnabled = true
            button.text =
                if (installed == null) getString(R.string.download_install)
                else getString(R.string.update)
        } else {
            statusView.text = getString(R.string.up_to_date)
            button.isEnabled = false
            button.text = getString(R.string.download_install)
        }
    }

    private fun updateBoth() {
        val queue = mutableListOf<Pair<ReleaseHelper.AppInfo, ReleaseHelper.ReleaseInfo>>()
        radyoRelease?.let { r ->
            if (ReleaseHelper.needsUpdate(this, ReleaseHelper.apps[0], r))
                queue.add(ReleaseHelper.apps[0] to r)
        }
        playerRelease?.let { r ->
            if (ReleaseHelper.needsUpdate(this, ReleaseHelper.apps[1], r))
                queue.add(ReleaseHelper.apps[1] to r)
        }
        if (queue.isEmpty()) return

        binding.updateBothButton.isEnabled = false
        binding.globalStatus.text = getString(R.string.updating_both)

        lifecycleScope.launch {
            for ((app, release) in queue) {
                val (progress, status, button) = when (app.packageName) {
                    "tr.radyo.player" ->
                        Triple(binding.radyoProgress, binding.radyoStatus, binding.radyoButton)
                    else ->
                        Triple(binding.playerProgress, binding.playerStatus, binding.playerButton)
                }
                downloadAndInstall(app, release, progress, status, button)
                delay(2500)
            }
            binding.globalStatus.text = ""
            binding.updateBothButton.isEnabled = true
            checkUpdates()
        }
    }

    private fun downloadAndInstall(
        app: ReleaseHelper.AppInfo,
        release: ReleaseHelper.ReleaseInfo,
        progress: LinearProgressIndicator,
        status: TextView,
        button: MaterialButton
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
            return
        }

        button.isEnabled = false
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = false
        progress.progress = 0
        status.text = getString(R.string.downloading, 0)

        lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadApk(release, progress, status)
                }
                status.text = getString(R.string.installing)
                progress.visibility = View.GONE
                installApk(file)
            } catch (e: Exception) {
                status.text = getString(R.string.error, e.message ?: "?")
                progress.visibility = View.GONE
                button.isEnabled = true
            }
        }
    }

    private fun downloadApk(
        release: ReleaseHelper.ReleaseInfo,
        progress: LinearProgressIndicator,
        status: TextView
    ): File {
        val file = File(cacheDir, release.apkName)
        val request = Request.Builder()
            .url(release.downloadUrl)
            .header("User-Agent", "DayiUpdater/1.0")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("İndirme hatası ${response.code}")
            val body = response.body ?: throw Exception("Boş gövde")
            val total = body.contentLength().takeIf { it > 0 } ?: release.size

            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = ((downloaded * 100) / total).toInt()
                            runOnUiThread {
                                progress.progress = pct
                                status.text = getString(R.string.downloading, pct)
                            }
                        }
                    }
                }
            }
        }
        return file
    }

    private fun installApk(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
