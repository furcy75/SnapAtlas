package com.geophotolooker.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.geophotolooker.app.GeoPhotoApp
import com.geophotolooker.app.MainActivity
import com.geophotolooker.app.R
import com.geophotolooker.app.domain.model.AnalysisProgress
import com.geophotolooker.app.ui.util.LocaleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground Service (type dataSync) qui exécute :
 * - l'analyse d'une journée donnée (ACTION_START), OU
 * - l'analyse automatique jour après jour de toutes les journées non traitées (ACTION_START_BATCH),
 * même lorsque l'écran est verrouillé ou que l'application passe en arrière-plan.
 */
class DayAnalysisService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentJob: Job? = null
    private var activeDateIso: String? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceAlive.set(true)
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelActiveJobAndStop()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val dateIso = intent.getStringExtra(EXTRA_DATE_ISO)
                val radiusMeters = intent.getIntExtra(EXTRA_RADIUS_METERS, 50)
                if (dateIso.isNullOrBlank()) {
                    val fallbackNotif = buildProgressNotification(
                        title = getString(R.string.app_name),
                        message = getString(R.string.notif_analysis_running_init),
                        current = 0,
                        total = 0
                    )
                    startForegroundCompat(fallbackNotif)
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                startSingleDayAnalysis(dateIso, radiusMeters)
            }

            ACTION_START_BATCH -> {
                val monthIso = intent.getStringExtra(EXTRA_MONTH_ISO)
                startBatchAnalysis(monthIso)
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Requis sur Android 15 (API 35) pour les services foreground de type dataSync afin
     * d'éviter une RemoteServiceException si la durée système maximale est atteinte.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelActiveJobAndStop()
    }

    private fun cancelActiveJobAndStop() {
        val cancelledDate = activeDateIso
        currentJob?.cancel()
        activeDateIso = null
        (application as GeoPhotoApp).container.analysisSessionManager.markCancelled(cancelledDate)
        releaseWakeLock()
        stopForegroundCompat()
        stopSelf()
    }

    private fun startSingleDayAnalysis(dateIso: String, radiusMeters: Int) {
        val container = (application as GeoPhotoApp).container
        val sessionManager = container.analysisSessionManager

        val initialText = getString(R.string.notif_analysis_running_init)
        val initialNotif = buildProgressNotification(
            title = getString(R.string.notif_analysis_title, dateIso),
            message = initialText,
            current = 0,
            total = 0
        )
        startForegroundCompat(initialNotif)

        if (currentJob?.isActive == true && activeDateIso == dateIso) {
            return
        }
        currentJob?.cancel()
        activeDateIso = dateIso
        sessionManager.markStarted(dateIso, initialText)
        acquireWakeLock(timeoutMs = 15 * 60 * 1000L)

        currentJob = serviceScope.launch {
            try {
                val date = LocalDate.parse(dateIso)
                val outcome = container.dayAnalysisRepository.analyzeDay(
                    date = date,
                    radiusMeters = radiusMeters,
                    onProgress = { progress: AnalysisProgress ->
                        sessionManager.updateProgress(dateIso, progress)
                        updateNotification(
                            buildProgressNotification(
                                title = getString(R.string.notif_analysis_title, dateIso),
                                message = progress.message,
                                current = progress.current,
                                total = progress.total
                            )
                        )
                    }
                )
                sessionManager.markCompleted(dateIso, outcome)
                showCompletionNotification(
                    title = getString(R.string.notif_analysis_done_title, dateIso),
                    body = getString(
                        R.string.notif_analysis_done_body,
                        outcome.placesFound,
                        outcome.matchedClusterCount,
                        outcome.clusterCount
                    )
                )
            } catch (_: CancellationException) {
                sessionManager.markCancelled(dateIso)
            } catch (e: Exception) {
                val msg = e.message ?: getString(R.string.notif_analysis_error)
                sessionManager.markFailed(dateIso, msg)
                showCompletionNotification(
                    title = getString(R.string.notif_analysis_title, dateIso),
                    body = msg
                )
            } finally {
                if (activeDateIso == dateIso) {
                    activeDateIso = null
                }
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    /**
     * Analyse automatique en arrière-plan de toutes les journées non traitées (jour après jour),
     * soit sur un mois donné ([monthIso]), soit sur l'ensemble de la galerie si null.
     */
    private fun startBatchAnalysis(monthIso: String?) {
        val container = (application as GeoPhotoApp).container
        val sessionManager = container.analysisSessionManager

        val initialText = getString(R.string.notif_batch_scanning)
        val initialNotif = buildProgressNotification(
            title = getString(R.string.notif_batch_title),
            message = initialText,
            current = 0,
            total = 0
        )
        startForegroundCompat(initialNotif)

        currentJob?.cancel()
        activeDateIso = null
        sessionManager.markBatchStarted(initialText)
        acquireWakeLock(timeoutMs = 60 * 60 * 1000L)

        currentJob = serviceScope.launch {
            var daysSaved = 0
            var totalPlaces = 0
            try {
                val filterMonth = monthIso?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
                val untreatedDates = container.dayAnalysisRepository.getUntreatedDatesWithPhotos(filterMonth)
                if (untreatedDates.isEmpty()) {
                    sessionManager.markBatchCompleted(0, 0, 0)
                    showCompletionNotification(
                        title = getString(R.string.notif_batch_done_title),
                        body = getString(R.string.notif_batch_none)
                    )
                    return@launch
                }

                val defaultRadius = container.settingsRepository.getSettingsSnapshot().defaultRadiusMeters
                val totalDays = untreatedDates.size

                untreatedDates.forEachIndexed { idx, date ->
                    ensureActive()
                    val dayNum = idx + 1
                    val dateIso = date.toString()
                    activeDateIso = dateIso

                    val dayHeader = getString(R.string.notif_batch_day_progress, dayNum, totalDays, dateIso)
                    sessionManager.updateBatchDay(
                        dateIso = dateIso,
                        dayIndex = dayNum,
                        totalDays = totalDays,
                        daysSaved = daysSaved,
                        totalPlacesFound = totalPlaces,
                        message = dayHeader
                    )
                    updateNotification(
                        buildProgressNotification(
                            title = getString(R.string.notif_batch_title),
                            message = dayHeader,
                            current = dayNum,
                            total = totalDays
                        )
                    )

                    val outcome = container.dayAnalysisRepository.analyzeDay(
                        date = date,
                        radiusMeters = defaultRadius,
                        onProgress = { subProg ->
                            val combinedMsg = "$dayHeader — ${subProg.message}"
                            sessionManager.updateBatchDay(
                                dateIso = dateIso,
                                dayIndex = dayNum,
                                totalDays = totalDays,
                                daysSaved = daysSaved,
                                totalPlacesFound = totalPlaces,
                                message = combinedMsg
                            )
                            updateNotification(
                                buildProgressNotification(
                                    title = getString(R.string.notif_batch_title),
                                    message = combinedMsg,
                                    current = dayNum,
                                    total = totalDays
                                )
                            )
                        }
                    )

                    if (outcome.clusterCount > 0) {
                        daysSaved++
                        totalPlaces += outcome.placesFound
                    }

                    if (dayNum < totalDays) {
                        delay(450L)
                    }
                }

                sessionManager.markBatchCompleted(
                    totalDaysScanned = totalDays,
                    daysSaved = daysSaved,
                    totalPlacesFound = totalPlaces
                )
                showCompletionNotification(
                    title = getString(R.string.notif_batch_done_title),
                    body = getString(R.string.notif_batch_done_body, daysSaved, totalPlaces)
                )
            } catch (_: CancellationException) {
                sessionManager.markCancelled(activeDateIso)
            } catch (e: Exception) {
                val msg = e.message ?: getString(R.string.notif_analysis_error)
                sessionManager.markFailed(activeDateIso, msg)
                showCompletionNotification(
                    title = getString(R.string.notif_batch_title),
                    body = msg
                )
            } finally {
                activeDateIso = null
                releaseWakeLock()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, PROGRESS_NOTIF_ID, notification, type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnapAtlas:DayAnalysisWakeLock")
            .apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            getString(R.string.notif_channel_progress_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_progress_desc)
            setShowBadge(false)
        }
        val doneChannel = NotificationChannel(
            CHANNEL_DONE,
            getString(R.string.notif_channel_done_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notif_channel_done_desc)
        }
        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(doneChannel)
    }

    private fun buildProgressNotification(
        title: String,
        message: String,
        current: Int,
        total: Int
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, DayAnalysisService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPending = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .setProgress(
                if (total > 0) total else 0,
                if (total > 0) current else 0,
                total <= 0
            )
            .addAction(0, getString(R.string.cancel), cancelPending)
            .build()
    }

    private fun updateNotification(notification: Notification) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(PROGRESS_NOTIF_ID, notification)
    }

    private fun showCompletionNotification(title: String, body: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(DONE_NOTIF_ID, notif)
    }

    override fun onDestroy() {
        isServiceAlive.set(false)
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.snapatlas.action.START_ANALYSIS"
        private const val ACTION_START_BATCH = "com.snapatlas.action.START_BATCH_ANALYSIS"
        private const val ACTION_CANCEL = "com.snapatlas.action.CANCEL_ANALYSIS"
        private const val EXTRA_DATE_ISO = "extra_date_iso"
        private const val EXTRA_RADIUS_METERS = "extra_radius_meters"
        private const val EXTRA_MONTH_ISO = "extra_month_iso"
        private const val CHANNEL_PROGRESS = "snapatlas_analysis_progress"
        private const val CHANNEL_DONE = "snapatlas_analysis_done"
        private const val PROGRESS_NOTIF_ID = 1001
        private const val DONE_NOTIF_ID = 1002
        private val isServiceAlive = AtomicBoolean(false)

        fun start(context: Context, dateIso: String, radiusMeters: Int) {
            val intent = Intent(context, DayAnalysisService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DATE_ISO, dateIso)
                putExtra(EXTRA_RADIUS_METERS, radiusMeters)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startBatchUntreated(context: Context, onlyMonth: YearMonth? = null) {
            val intent = Intent(context, DayAnalysisService::class.java).apply {
                action = ACTION_START_BATCH
                if (onlyMonth != null) {
                    putExtra(EXTRA_MONTH_ISO, onlyMonth.toString())
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            if (!isServiceAlive.get()) return
            val intent = Intent(context, DayAnalysisService::class.java).apply {
                action = ACTION_CANCEL
            }
            runCatching { context.startService(intent) }
        }
    }
}
